// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.MeteredQuestion;
import io.whiterecomp.android.core.Prepare;
import io.whiterecomp.android.core.build.GameBuild;
import io.whiterecomp.android.core.fetch.StoppedException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Setup's Prepare step (the core's Prepare) with the App out of sight and the screen off (WorkService). The setup page starts it
 * by itself when that step is due, or the game's download does once it fetches (DownloadService), together with the Build that follows it (BuildService), and reads how far it is from {@link #status}. What ended it early leaves the step due, so
 * the page starts it again; after a problem that it showed, the Player does, or an App started afresh. A rebuild for which something is
 * missing, as for a newer pinned release, begins with it too (BuildService).
 */
public final class PrepareService extends WorkService {
    /**
     * @param stage null until there is something to say about how far it is
     * @param problem why the last run ended too early; empty when nothing is wrong
     * @param declined that was the Player's no to a metered connection
     */
    record Status(boolean running, Prepare.Stage stage, long done, long total, String problem, boolean declined) {
        int percent() {
            return WorkService.percent(done, total);
        }
    }

    private static final Status IDLE = new Status(false, null, 0, 0, "", false);
    private static final Status DECLINED = new Status(false, null, 0, 0,
            "Nothing is downloaded over this metered connection, as you wished. Try again once there is another one, or to say yes after all.", true);
    private static volatile Status status = IDLE;

    static Status status() {
        return status;
    }

    /** The step, on the App's private folder: what a Build needs stays there for good. */
    static Prepare step(Context context) {
        return Prepare.pinned(new File(context.getFilesDir(), Prepare.FOLDER).toPath());
    }

    /** Does the step, unless that is happening already. */
    static synchronized void run(Context context) {
        if (status.running() || BuildService.running(context) || ImportService.holds(ModTurn.Work.BUILD)) return; // (never under a Build: it reads what this would write over)
        status = new Status(true, null, 0, 0, "", false);
        try {
            context.startForegroundService(new Intent(context, PrepareService.class));
        } catch (IllegalStateException e) { // (begun by the game's download as the Player left the App: Android may start nothing then)
            Log.w(LauncherActivity.TAG, "Prepare begins when the App is in front again", e);
            status = IDLE;
        }
    }

    /** How much of what the game's question about a metered connection is for is this step's: on the way to the first game library the two run side by side. */
    static long bytesBesideTheDownload(Context context) {
        return GameLibrary.find(new AppFolder(context.getFilesDir())).isPresent() ? 0 : step(context).bytesToCome();
    }

    /** The Player's no to that question is for this step too, whether it runs or waited for the answer. */
    static void declineWithTheGame(Context context) {
        if (bytesBesideTheDownload(context) == 0) return;
        if (Metered.decline(Metered.What.PREPARE) || status.running()) return;
        takeTheBuildBack(context);
        status = DECLINED;
    }

    /** The same, unless something is wrong that the Player was told about. */
    static void runUnlessToldWhyNot(Context context) {
        if (!toldWhyNot(context)) run(context);
    }

    /** After a no to a metered connection, another one is all that it takes, or a yes to the game's next question. */
    static boolean toldWhyNot(Context context) {
        Status now = status;
        return !now.problem().isEmpty() && !(now.declined() && (!Metered.now(context) || step(context).meteredYes().yes()));
    }

    public PrepareService() {
        super("prepare", "Preparing the Build", 3, "Getting what the Build needs");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        perform(startId, () -> {
            status = prepare();
            if (status.problem().isEmpty()) goOnToTheBuild();
        });
        return START_NOT_STICKY;
    }

    /** A Build that waited for this begins, also with the App out of sight where Android allows that; elsewhere once the App is in front. */
    private void goOnToTheBuild() {
        try {
            if (step(this).done()) BuildService.continueUnfinished(this);
        } catch (IllegalStateException e) { // (Android 12 and newer: a service may not start from the background)
            Log.i(LauncherActivity.TAG, "the Build begins when the App is opened");
        }
    }

    private Status prepare() {
        long began = SystemClock.elapsedRealtime();
        MeteredQuestion metered = Metered.begin(this, Metered.What.PREPARE, step(this).meteredYes());
        try {
            step(this).run(Updates.source(this), new Device(metered), (stage, done, total) -> {
                if (metered.declined()) throw new StoppedException();
                at(stage, done, total);
            });
            Log.i(LauncherActivity.TAG, "Prepare is done, after " + (SystemClock.elapsedRealtime() - began) + " ms");
            return IDLE;
        } catch (StoppedException e) {
            Log.i(LauncherActivity.TAG, "Prepare was stopped");
            if (!metered.declined()) return IDLE;
            takeTheBuildBack(this);
            return DECLINED;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "Prepare ended", e);
            return new Status(false, null, 0, 0, Prepare.problem(e), false);
        } finally {
            Metered.end(Metered.What.PREPARE, metered);
        }
    }

    /** The one that waited for this: otherwise it would begin by itself on some other day. */
    private static void takeTheBuildBack(Context context) {
        try {
            GameBuild.unwant(BuildService.files(context));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "that no Build is wanted can't be kept", e);
        }
    }

    private void at(Prepare.Stage stage, long done, long total) throws StoppedException {
        if (stop) throw new StoppedException();
        if (stage != status.stage()) Log.i(LauncherActivity.TAG, "Prepare: " + stage);
        Status now = new Status(true, stage, done, total, "", false);
        status = now;
        keepAwake(!asksAboutConnection()); // (a question can be left lying for hours)
        update(stage == Prepare.Stage.UNPACKING ? 100 : now.percent());
    }

    @Override
    boolean asksAboutConnection() {
        return Metered.asks(Metered.What.PREPARE);
    }

    private final class Device implements Prepare.Device {
        private final DeviceStorage storage = new DeviceStorage(PrepareService.this);
        private final MeteredQuestion metered;

        Device(MeteredQuestion metered) {
            this.metered = metered;
        }

        @Override
        public boolean mayDownload(long left) {
            return metered.mayDownload(left);
        }

        @Override
        public long freeBytes(Path folder) {
            return storage.freeBytes(folder.toString());
        }

        @Override
        public void pause(long millis) {
            SystemClock.sleep(millis);
        }

        @Override
        public void flush() throws IOException {
            DeviceStorage.flush();
        }
    }
}
