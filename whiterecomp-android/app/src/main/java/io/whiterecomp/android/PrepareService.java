// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.Prepare;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.fetch.UrlHttp;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Setup's Prepare step (the core's Prepare) with the App out of sight and the screen off (WorkService). The setup page starts it
 * by itself when that step is due, and reads how far it is from {@link #status}. What ended it early leaves the step due, so
 * the page starts it again; after a problem that it showed, the Player does, or an App started afresh.
 */
public final class PrepareService extends WorkService {
    /**
     * @param stage null until there is something to say about how far it is
     * @param problem why the last run ended too early; empty when nothing is wrong
     */
    record Status(boolean running, Prepare.Stage stage, long done, long total, String problem) {
        int percent() {
            return WorkService.percent(done, total);
        }
    }

    private static final Status IDLE = new Status(false, null, 0, 0, "");
    private static volatile Status status = IDLE;

    static Status status() {
        return status;
    }

    /** The step, on the App's private folder: what a Build needs stays there for good. */
    static Prepare step(Context context) {
        return Prepare.pinned(new File(context.getFilesDir(), Prepare.FOLDER).toPath());
    }

    /** Does the step, unless that is happening already. */
    static void run(Context context) {
        if (status.running()) return;
        status = new Status(true, null, 0, 0, "");
        context.startForegroundService(new Intent(context, PrepareService.class));
    }

    /** The same, unless something is wrong that the Player was told about. */
    static void runUnlessToldWhyNot(Context context) {
        if (status.problem().isEmpty()) run(context);
    }

    public PrepareService() {
        super("prepare", "Preparing the Build", 3, "Getting what the Build needs");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        perform(startId, () -> status = prepare());
        return START_NOT_STICKY;
    }

    private Status prepare() {
        long began = SystemClock.elapsedRealtime();
        try {
            step(this).run(new UrlHttp("WhiteRecomp-Android"), new Device(), this::at);
            Log.i(LauncherActivity.TAG, "Prepare is done, after " + (SystemClock.elapsedRealtime() - began) + " ms");
            return IDLE;
        } catch (StoppedException e) {
            Log.i(LauncherActivity.TAG, "Prepare was stopped");
            return IDLE;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "Prepare ended", e);
            return new Status(false, null, 0, 0, Prepare.problem(e));
        }
    }

    private void at(Prepare.Stage stage, long done, long total) throws StoppedException {
        if (stop) throw new StoppedException();
        if (stage != status.stage()) Log.i(LauncherActivity.TAG, "Prepare: " + stage);
        Status now = new Status(true, stage, done, total, "");
        status = now;
        update(stage == Prepare.Stage.UNPACKING ? 100 : now.percent());
    }

    private final class Device implements Prepare.Device {
        private final DeviceStorage storage = new DeviceStorage(PrepareService.this);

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
