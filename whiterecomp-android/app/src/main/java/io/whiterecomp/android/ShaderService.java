// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.GameCombinations;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameShaders;
import io.whiterecomp.android.core.GameSource;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.ShaderList;
import io.whiterecomp.android.core.ShaderNeeds;
import io.whiterecomp.android.core.ShaderPack;
import io.whiterecomp.android.core.ShaderPreparation;
import io.whiterecomp.android.core.build.ShaderNotice;
import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Prepares the game's shaders (the core's ShaderPreparation), going on with the App out of sight and the screen off (WorkService), though the
 * compiling process is only started while the Player is in the Launcher. The Shaders page
 * starts it, as Play, setup and a Build do (ShaderStepPart), and each reads how far it is from {@link #status}. What ends it keeps what is
 * made: it goes on from there the next time. With the App out of sight, a notification says how it ended (the core's ShaderNotice).
 */
public final class ShaderService extends WorkService {
    static final String NOT_NOW = "Not while the game runs or shaders are being prepared.";
    /** The notification that a preparing is over, and its kind (Notifications.tell). */
    private static final int NOTICE = 10;
    private static final String NOTICE_CHANNEL = "shaders-over";
    private static final String STOP = "stop";
    private static final String DRIVER = "driver"; // (in the intent; without it, the one the game is set to)

    /**
     * @param progress null before there is something to say; {@code problem} why the last run ended too early, else empty
     * @param driver whose pack the last run was for; null before one has ended
     * @param done it ran to its end, with nothing left missing
     */
    record Status(boolean running, ShaderPreparation.Progress progress, String problem, String driver, boolean done) {
        /** The last run stopped, or a fault ended it: it doesn't begin again by itself. */
        boolean endedShort() {
            return !running && driver != null && !done;
        }
    }

    private static volatile Status status = new Status(false, null, "", null, false);
    private static volatile boolean stopAsked;
    private static volatile boolean hurried;

    static Status status() {
        return status;
    }

    /** Whether shaders are being prepared: nothing else that uses the game may run then. In the Launcher's process. */
    static boolean running() {
        return status.running();
    }

    static void run(Context context) {
        run(context, null);
    }

    /** @param driver whose pack to prepare, "turnip" or "system"; null: the one the game is set to */
    static synchronized void run(Context context, String driver) {
        if (status.running() || ImportService.holds(ModTurn.Work.SHADERS)) return;
        stopAsked = false;
        hurried = false;
        status = new Status(true, null, "", null, false);
        context.startForegroundService(new Intent(context, ShaderService.class).putExtra(DRIVER, driver));
    }

    /**
     * Deletes a driver's pack and makes it again. Cut off, it leaves a pack that the next preparing goes on with. Nothing is deleted while
     * something is in the way of making it.
     *
     * @return what is in the way, in a sentence for the Player; empty when it was begun
     */
    static String rebuild(Context context, String driver) throws IOException {
        String why = busy(context);
        if (why != null) return why;
        if (!ShaderFiles.purge(context, driver)) return NOT_NOW;
        run(context, driver);
        return "";
    }

    /** Why nothing may be prepared now (ShaderPreparation.Device). */
    static String busy(Context c) {
        if (GameProcess.runsOrStarts(c)) return "Shaders are prepared while no game runs. Quit the game first.";
        if (BuildService.running(c) || PrepareService.status().running()) return "The Build is running. Prepare the shaders after it.";
        if (Updates.status().stage() == Updates.Stage.INSTALLING) return "An update of WhiteRecomp is being installed. Prepare the shaders after it.";
        if (MoveService.status().running() || DownloadService.status().running()) return "The game's files are being moved or downloaded. Prepare the shaders after that.";
        if (ImportService.holds(ModTurn.Work.SHADERS)) return "A mod is being added. Prepare the shaders after it.";
        return null;
    }

    static boolean stopAsked() {
        return stopAsked;
    }

    static void stop(Context context) {
        stopAsked = true;
    }

    /** The Player is in the App again, and sees how the preparing went. */
    static void takeNoticeAway(Context context) {
        context.getSystemService(NotificationManager.class).cancel(NOTICE);
    }

    /** Ends it and waits for that: a compiling process that doesn't stop by itself in a few seconds is ended. */
    static void stopAndWait(Context context) {
        hurried = true;
        stopAsked = true;
        long from = SystemClock.elapsedRealtime();
        while (running() && SystemClock.elapsedRealtime() - from < 3000) SystemClock.sleep(50);
        if (running()) ShaderProcess.end(context);
        while (running() && SystemClock.elapsedRealtime() - from < 8000) SystemClock.sleep(50);
    }

    public ShaderService() {
        super("shaders", "Preparing shaders", 9, "Preparing shaders");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            stopAsked = true;
            perform(startId, () -> {});
            return START_NOT_STICKY;
        }
        takeNoticeAway(this); // (the last one's)
        show(0);
        String asked = intent == null ? null : intent.getStringExtra(DRIVER);
        perform(startId, () -> {
            String driver = asked;
            ShaderPreparation.Result result = new ShaderPreparation.Result(ShaderPreparation.Kind.STOPPED, "");
            try {
                if (driver == null) driver = ShaderFiles.settings(this).driver();
                result = prepare(driver);
            } catch (IOException | InterruptedException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "shaders: preparing ended", e);
                result = new ShaderPreparation.Result(ShaderPreparation.Kind.PROBLEM, "Preparing the shaders ended: " + e.getMessage());
            } finally {
                boolean done = result.kind() == ShaderPreparation.Kind.DONE;
                ShaderProcess.end(this);
                ShaderFiles.restoreLog(this);
                if (done) ShaderFiles.prepared(this, driver);
                status = new Status(false, null, result.problem(), driver == null ? "" : driver, done);
                ShaderNotice.of(result, stopAsked, GameProcess.appInFront(this)).ifPresent(
                        notice -> Notifications.tell(this, NOTICE, NOTICE_CHANNEL, "Preparing shaders is over", notice.title(), notice.text(), notice.page()));
            }
        });
        return START_NOT_STICKY;
    }

    private ShaderPreparation.Result prepare(String driver) throws IOException, InterruptedException {
        DeviceStorage storage = new DeviceStorage(this);
        GameFiles game = GameFiles.look(storage);
        File shared = ShaderFiles.shared(this);
        if (game.state() != GameFiles.State.THERE || shared == null) {
            return new ShaderPreparation.Result(ShaderPreparation.Kind.PROBLEM, "The game's files can't be reached now.");
        }
        // (a game that ended badly keeps its log for sharing before anything else is logged)
        LogShare.keepBadGame(this, new GameTraces(this, shared), LastGame.look(new GameTraces(this, shared), false));
        ShaderFiles.takeOver(this);
        OptionsTable.ShaderSettings settings = ShaderFiles.settings(this);
        ShaderPack pack = ShaderFiles.pack(this, driver);
        ShaderPreparation preparation = new ShaderPreparation(new Device(), new GameSource(Paths.get(game.folder()), DeviceMods.models(this).files()), new ShaderProcess(this, driver, pack),
                pack, needed(driver, settings.antiAliasing()), settings.antiAliasing(), this::at);
        long began = SystemClock.elapsedRealtime();
        ShaderPreparation.Result result = preparation.run();
        Log.i(LauncherActivity.TAG, "shaders: preparing ended: " + result.kind() + " " + result.problem() + ", after " + (SystemClock.elapsedRealtime() - began) + " ms");
        return result;
    }

    /** What is to be made for that driver, the list from the game's files made first where it is wanted. */
    private ShaderPreparation.Needed needed(String driver, String antiAliasing) {
        return new ShaderPreparation.Needed() {
            @Override
            public boolean unread() throws IOException {
                return ShaderFiles.listWanted(ShaderService.this);
            }

            @Override
            public boolean read(Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) throws IOException {
                long began = SystemClock.elapsedRealtime();
                boolean whole = ShaderFiles.combinations(ShaderService.this).orElseThrow(() -> new IOException("the game's files are gone")).make(sink, progress);
                Log.i(LauncherActivity.TAG, "shaders: the list from the game's files took " + (SystemClock.elapsedRealtime() - began) + " ms");
                return whole;
            }

            @Override
            public String files() throws IOException {
                Optional<GameCombinations> game = ShaderFiles.combinations(ShaderService.this);
                return game.isPresent() ? game.get().files() : "";
            }

            @Override
            public List<ShaderList.Combination> combinations() throws IOException {
                List<ShaderList.Combination> needed = ShaderNeeds.forDriver(driver, ShaderFiles.needed(ShaderService.this, antiAliasing));
                Log.i(LauncherActivity.TAG, "shaders: " + needed.size() + " combinations needed");
                return needed;
            }
        };
    }

    private ShaderPreparation.Stage logged;
    private long told;

    private void at(ShaderPreparation.Progress progress) {
        if (progress.stage() != logged) Log.i(LauncherActivity.TAG, "shaders: " + progress.stage() + " " + progress.done() + " of " + progress.total());
        logged = progress.stage();
        boolean changed = status.progress() == null || status.progress().stage() != progress.stage();
        status = new Status(true, progress, "", null, false);
        keepAwake(progress.stage() != ShaderPreparation.Stage.PAUSED && progress.stage() != ShaderPreparation.Stage.WAITING);
        // (Android drops an App's notifications that come many times a second, as the reading of the files would send them)
        if (changed || SystemClock.elapsedRealtime() - told >= 1000) {
            told = SystemClock.elapsedRealtime();
            update(progress.percent());
        }
    }

    /** What the page and the notification say while it runs. */
    static String line(ShaderPreparation.Progress p) {
        if (stopAsked) return "Stopping\u2026 What is done is being saved.";
        return p == null ? "Getting ready\u2026" : p.line();
    }

    @Override
    String text(int percent) {
        return line(status.progress());
    }

    @Override
    Notification.Action action() {
        PendingIntent stopping = PendingIntent.getService(this, 0, new Intent(this, ShaderService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "Stop", stopping).build();
    }

    @Override
    void timedOut() {
        stopAsked = true;
    }

    @Override
    public void onDestroy() {
        stopAsked = true;
        super.onDestroy();
    }

    private final class Device implements ShaderPreparation.Device {
        @Override
        public String busy() {
            return ShaderService.busy(ShaderService.this);
        }

        @Override
        public boolean batteryLow() {
            return BuildService.batteryLow(ShaderService.this);
        }

        @Override
        public long freeBytes() {
            return new DeviceStorage(ShaderService.this).freeBytes(getFilesDir().getPath());
        }

        @Override
        public long now() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public long wallClock() {
            return System.currentTimeMillis();
        }

        @Override
        public void pause(long millis) throws InterruptedException {
            Thread.sleep(millis);
        }

        @Override
        public boolean stopped() {
            return stopAsked || stop;
        }

        @Override
        public boolean hurried() {
            return hurried || stop;
        }
    }
}
