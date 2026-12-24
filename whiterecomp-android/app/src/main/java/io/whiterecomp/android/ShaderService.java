// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameSource;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.ShaderPack;
import io.whiterecomp.android.core.ShaderPreparation;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Paths;
import java.util.Arrays;

/**
 * Prepares the game's shaders (the core's ShaderPreparation) with the App out of sight and the screen off (WorkService). The Shaders page
 * starts it and reads how far it is from {@link #status}. What ends it keeps what is made: it goes on from there the next time.
 */
public final class ShaderService extends WorkService {
    private static final String STOP = "stop";

    /** @param progress null before there is something to say; {@code problem} why the last run ended too early, else empty */
    record Status(boolean running, ShaderPreparation.Progress progress, String problem) {}

    private static volatile Status status = new Status(false, null, "");
    private static volatile boolean stopAsked;
    private static volatile boolean hurried;

    static Status status() {
        return status;
    }

    /** Whether shaders are being prepared: nothing else that uses the game may run then. In the Launcher's process. */
    static boolean running() {
        return status.running();
    }

    static synchronized void run(Context context) {
        if (status.running()) return;
        stopAsked = false;
        hurried = false;
        status = new Status(true, null, "");
        context.startForegroundService(new Intent(context, ShaderService.class));
    }

    static boolean stopAsked() {
        return stopAsked;
    }

    static void stop(Context context) {
        stopAsked = true;
    }

    /** Waits until it has stopped, at most a few seconds. */
    static void stopAndWait() {
        hurried = true;
        stopAsked = true;
        for (long from = SystemClock.elapsedRealtime(); running() && SystemClock.elapsedRealtime() - from < 10_000;) SystemClock.sleep(50);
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
        show(0);
        perform(startId, () -> {
            String problem = "";
            try {
                problem = prepare().problem();
            } catch (IOException | InterruptedException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "shaders: preparing ended", e);
                problem = "Preparing the shaders ended: " + e.getMessage();
            } finally {
                ShaderProcess.end(this);
                ShaderFiles.restoreLog(this);
                status = new Status(false, null, problem);
            }
        });
        return START_NOT_STICKY;
    }

    private ShaderPreparation.Result prepare() throws IOException, InterruptedException {
        DeviceStorage storage = new DeviceStorage(this);
        GameFiles game = GameFiles.look(storage);
        File shared = ShaderFiles.shared(this);
        if (game.state() != GameFiles.State.THERE || shared == null) {
            return new ShaderPreparation.Result(ShaderPreparation.Kind.PROBLEM, "The game's files can't be reached now.");
        }
        // (a game that ended badly keeps its log for sharing before anything else is logged)
        LogShare.keepBadGame(this, new GameTraces(this, shared), LastGame.look(new GameTraces(this, shared), false));
        OptionsTable.ShaderSettings settings = new OptionsTable(1, 1).shaderSettings(new RuntimeConfigFile(shared, () -> false));
        ShaderPreparation preparation = new ShaderPreparation(new Device(shared), new GameSource(Paths.get(game.folder())),
                new ShaderProcess(this, settings.driver()), ShaderPack.open(ShaderFiles.folder(this).toPath()), ShaderFiles.driver(this, settings.driver()),
                ShaderFiles.needed(this, settings.antiAliasing()), this::at);
        long began = SystemClock.elapsedRealtime();
        ShaderPreparation.Result result = preparation.run();
        Log.i(LauncherActivity.TAG, "shaders: preparing ended: " + result.kind() + " " + result.problem() + ", after " + (SystemClock.elapsedRealtime() - began) + " ms");
        return result;
    }

    private ShaderPreparation.Stage logged;

    private void at(ShaderPreparation.Progress progress) {
        if (progress.stage() != logged) Log.i(LauncherActivity.TAG, "shaders: " + progress.stage() + " " + progress.done() + " of " + progress.total());
        logged = progress.stage();
        status = new Status(true, progress, "");
        keepAwake(progress.stage() != ShaderPreparation.Stage.PAUSED && progress.stage() != ShaderPreparation.Stage.WAITING);
        update(percent(progress.done(), progress.total()));
    }

    /** What the page and the notification say while it runs. */
    static String line(ShaderPreparation.Progress p) {
        if (p == null) return "Getting ready\u2026";
        switch (p.stage()) {
            case READING: return "Reading the game's files\u2026 " + percent(p.done(), p.total()) + " %";
            case STARTING: return "Starting\u2026";
            case WAITING: return "Waiting: open WhiteRecomp to go on.";
            case PAUSED: return "Paused: the battery is low. Plug in a charger.";
            default: return String.format(java.util.Locale.US, "%,d of %,d combinations ready.", p.done(), p.total()) + left(p.secondsLeft());
        }
    }

    private static String left(long seconds) {
        if (seconds < 0) return "";
        if (seconds < 60) return " Less than a minute left.";
        return " About " + (seconds + 30) / 60 + " min left.";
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

    /** The first bytes of the driver's cache, where its version stands; empty when there is none. */
    static byte[] head(File cache) {
        try (RandomAccessFile in = new RandomAccessFile(cache, "r")) {
            byte[] head = new byte[32];
            int n = in.read(head);
            return n == head.length ? head : Arrays.copyOf(head, Math.max(0, n));
        } catch (IOException e) {
            return new byte[0];
        }
    }

    private final class Device implements ShaderPreparation.Device {
        private final File cache;

        Device(File shared) {
            cache = new File(shared, ShaderFiles.CACHE);
        }

        @Override
        public String busy() {
            Context c = ShaderService.this;
            if (GameProcess.runsOrStarts(c)) return "Shaders are prepared while no game runs. Quit the game first.";
            if (BuildService.running(c) || PrepareService.status().running()) return "The Build is running. Prepare the shaders after it.";
            if (Updates.status().stage() == Updates.Stage.INSTALLING) return "An update of WhiteRecomp is being installed. Prepare the shaders after it.";
            if (MoveService.status().running() || DownloadService.status().running()) return "The game's files are being moved or downloaded. Prepare the shaders after that.";
            return null;
        }

        @Override
        public boolean batteryLow() {
            return BuildService.batteryLow(ShaderService.this);
        }

        @Override
        public long freeBytes() {
            return new DeviceStorage(ShaderService.this).freeBytes(cache.getPath());
        }

        @Override
        public long cacheSize() {
            return cache.length();
        }

        @Override
        public byte[] cacheHead() {
            return head(cache);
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
