// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.BuildOptions;
import io.whiterecomp.android.core.BuildRecord;
import io.whiterecomp.android.core.SetupFlow;
import io.whiterecomp.android.core.ShaderTurn;
import io.whiterecomp.android.core.build.BuildHistory;
import io.whiterecomp.android.core.build.BuildNotice;
import io.whiterecomp.android.core.build.BuildProgress;
import io.whiterecomp.android.core.build.GameBuild;
import io.whiterecomp.android.core.build.GameHooks;
import io.whiterecomp.android.core.build.ProcessRunner;
import io.whiterecomp.android.core.fetch.ToolchainKitFetch;
import io.whiterecomp.android.core.files.Streams;
import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the game (the core's GameBuild) with the App out of sight and the screen off (WorkService), in a process of its own,
 * ":build". So the Launcher, in the main process, asks Android whether it runs, and reads how far it is from the files that
 * GameBuild keeps. The kit's programs start through Android's loader, one process for each compiler (ADR 0003).
 *
 * <p>A Build that the Player asked for goes on until it is over: {@link #continueUnfinished} runs setup's Prepare step first when
 * something is missing for it (PrepareService), and takes up one that a crash or a restart cut short. The two never run at the same time.
 * Setup asks for one by itself, with its Prepare step ({@link #beginInSetup}). With the App out of sight, a notification says how it ended (the core's BuildNotice).
 */
public final class BuildService extends WorkService {
    private static final String LOADER = "/system/bin/linker64";
    private static final String CANCEL = "cancel";
    /** Android's own level for its low-battery warning. */
    private static final int LOW_BATTERY = 15;
    /** How often the App takes a Build up again by itself before it leaves that to the Player: one may end the process each time. */
    private static final int TAKEN_UP = 3;
    /** The notification that a Build is over, and its kind: one that makes itself heard, which the progress doesn't. */
    private static final int NOTICE = 8;
    private static final String NOTICE_CHANNEL = "build-over";

    // ---- for the Launcher's process

    private static int takenUp;
    private static volatile long startedAt; // (0: none was started that Android hasn't told of yet)
    private static GameHooks hooks;

    static boolean running(Context context) {
        // (this gives an app its own services only, whatever process they are in: once that process is up, a moment after the start)
        for (ActivityManager.RunningServiceInfo s : context.getSystemService(ActivityManager.class).getRunningServices(Integer.MAX_VALUE)) {
            if (s.service.getClassName().equals(BuildService.class.getName())) {
                startedAt = 0;
                return true;
            }
        }
        return startedAt != 0 && SystemClock.elapsedRealtime() - startedAt < 10_000 && GameBuild.wanted(files(context));
    }

    static Path files(Context context) {
        return context.getFilesDir().toPath();
    }

    static BuildHistory history(Context context) {
        return GameBuild.history(files(context));
    }

    /** What a Build would be made from now. */
    static BuildRecord now(Context context) {
        return new BuildRecord(UpstreamRelease.PINNED.tag(), ToolchainKitFetch.PINNED.tag(),
                BuildOptions.parse(DeviceStorage.text(new File(context.getFilesDir(), BuildOptions.PATH))), hooks(context).id());
    }

    /** The Player asks for a Build. */
    static synchronized void begin(Context context) throws IOException {
        // (never beside the preparing of shaders: the Builds page says so; nor beside a Mod's import: ImportService.toldToWait)
        if (running(context) || ShaderService.running() || ImportService.holds(ModTurn.Work.BUILD)) return;
        takenUp = 0;
        try {
            ShaderTurn.buildBegan(ShaderFiles.folder(context).toPath(), System.currentTimeMillis()); // (its next step is the shaders: the Launcher sees to that)
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "shaders: that they follow this Build can't be noted", e);
        }
        GameBuild.want(files(context));
        if (PrepareService.step(context).done()) start(context);
        else if (!prepareWaits(context)) PrepareService.run(context);
    }

    /** Whether the game's download, whose question about a metered connection is for both, has to fetch something first: it then has this go on ({@link #besideTheDownload}). */
    static boolean prepareWaits(Context context) {
        return SetupFlow.prepareWaits(LauncherActivity.setupResults(context, false));
    }

    /** The game's download has begun to fetch: on the way to the first game library, the Build and what it needs come beside it. From any thread. */
    static void besideTheDownload(Context context) {
        if (SetupFlow.buildsByItself(LauncherActivity.setupResults(context, false))) beginInSetup(context);
    }

    /**
     * Setup's Prepare step is due, also beside the game's download, and the Build follows it as after a press (the core's SetupFlow.buildsByItself): both are begun,
     * unless something is wrong that the Player was told about.
     */
    static synchronized void beginInSetup(Context context) {
        if (PrepareService.status().running() || PrepareService.toldWhyNot(context)) return;
        try {
            begin(context);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "that a Build is wanted can't be kept", e);
            PrepareService.run(context); // (the Build then waits for a press)
        }
    }

    /** By whether a charger is there: a device held at a charge limit says that it discharges while it is plugged in (ticket 04). */
    static boolean batteryLow(Context context) {
        Intent last = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)); // (Android keeps the last one)
        if (last == null || last.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) return false;
        int level = last.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        return level >= 0 && level * 100 <= LOW_BATTERY * last.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
    }

    static void cancel(Context context) {
        if (running(context)) context.startService(new Intent(context, BuildService.class).setAction(CANCEL));
    }

    /** Goes on with a Build that isn't over. True when something began. */
    static synchronized boolean continueUnfinished(Context context) {
        if (!GameBuild.wanted(files(context)) || running(context) || PrepareService.status().running() || ShaderService.running() || ImportService.holds(ModTurn.Work.BUILD)
                || takenUp >= TAKEN_UP) return false;
        if (PrepareService.step(context).done()) {
            takenUp++;
            start(context);
        } else {
            if (prepareWaits(context)) return false;
            PrepareService.runUnlessToldWhyNot(context);
        }
        return true;
    }

    private static void start(Context context) {
        startedAt = SystemClock.elapsedRealtime();
        context.startForegroundService(new Intent(context, BuildService.class));
    }

    /** The App brings them along (app/build.gradle). */
    private static synchronized GameHooks hooks(Context context) {
        if (hooks != null) return hooks;
        Map<String, byte[]> files = new HashMap<>();
        AssetManager assets = context.getAssets();
        try {
            for (String name : assets.list("game-hooks")) {
                try (InputStream in = assets.open("game-hooks/" + name)) {
                    ByteArrayOutputStream all = new ByteArrayOutputStream();
                    Streams.copyAll(in, all);
                    files.put(name, all.toByteArray());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("the App's own files can't be read", e);
        }
        return hooks = new GameHooks(files);
    }

    /** The Player is in the App again, and sees how the Build went. */
    static void takeNoticeAway(Context context) {
        context.getSystemService(NotificationManager.class).cancel(NOTICE);
    }

    // ---- in the ":build" process

    private volatile GameBuild build;
    private volatile boolean cancelled;
    private volatile BuildProgress progress = BuildProgress.BEGINNING;

    public BuildService() {
        super("build", "Building the game", 6, "Building FINAL FANTASY XIII");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && CANCEL.equals(intent.getAction())) {
            cancelled = true;
            GameBuild now = build; // (it ends by itself on the work's thread, also right here)
            if (now != null) now.cancel();
            perform(startId, () -> {}); // (the Build before it in the queue ends first)
            return START_NOT_STICKY;
        }
        cancelled = false;
        takeNoticeAway(this); // (the last one's)
        progress = BuildProgress.BEGINNING;
        show(0);
        perform(startId, this::build);
        return START_NOT_STICKY;
    }

    private void build() {
        Path files = files(this);
        // (asked for twice, and the first is done; or not prepared: the Launcher sees to that first)
        if (!GameBuild.wanted(files) || !PrepareService.step(this).done()) return;
        try {
            GameBuild mine = new GameBuild(files, now(this), hooks(this), Collections.singletonList(LOADER), this::runProgram, new Device(), this::at);
            build = mine;
            if (cancelled) mine.cancel();
            Log.i(LauncherActivity.TAG, "the Build begins");
            BuildHistory.Entry ended = mine.run();
            Log.i(LauncherActivity.TAG, "the Build ended: " + ended.result() + ", " + ended.compiled() + " of " + ended.units() + " files compiled, " + ended.times() + " " + ended.problem());
            boolean inFront = GameProcess.appInFront(this);
            // (looked for only where a notification is to say it: the Launcher in front sees to the shaders itself)
            boolean shadersFollow = !inFront && ended.result() == BuildHistory.Result.DONE && ShaderFiles.follows(this);
            BuildNotice.of(ended, inFront, shadersFollow)
                    .ifPresent(notice -> Notifications.tell(this, NOTICE, NOTICE_CHANNEL, "The Build is over", notice.title(), notice.text(), notice.page()));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Build's history can't be kept", e);
        } finally {
            build = null;
        }
    }

    private void at(BuildProgress now) {
        progress = now;
        keepAwake(!now.paused()); // (while it waits for a charger the device may sleep: plugged in, it wakes up)
        update(now.percent());
    }

    @Override
    String text(int percent) {
        return progress.line();
    }

    @Override
    Notification.Action action() {
        PendingIntent cancel = PendingIntent.getService(this, 0, new Intent(this, BuildService.class).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "Cancel", cancel).build();
    }

    /** It goes on when the App is opened. */
    @Override
    void timedOut() {
        interrupt();
    }

    @Override
    public void onDestroy() {
        interrupt();
        super.onDestroy();
    }

    private void interrupt() {
        GameBuild now = build;
        if (now != null) now.interrupt();
    }

    /** One of the kit's programs, as ProcessRunner has it. */
    private int runProgram(List<String> command, Path output) throws IOException, InterruptedException {
        ProcessBuilder b = new ProcessBuilder(command).directory(getCacheDir()).redirectErrorStream(true).redirectOutput(output.toFile());
        b.environment().put("TMPDIR", getCacheDir().getPath());
        Process program = b.start();
        try {
            return program.waitFor();
        } catch (InterruptedException e) {
            program.destroyForcibly().waitFor(); // (killed: it is gone at once)
            throw e;
        }
    }

    private final class Device implements GameBuild.Device {
        private final DeviceStorage storage = new DeviceStorage(BuildService.this);

        @Override
        public int cores() {
            return Runtime.getRuntime().availableProcessors();
        }

        /** The kernel's own count, which Upstream's rule goes by. */
        @Override
        public long availableMemory() {
            try (BufferedReader in = new BufferedReader(new FileReader("/proc/meminfo"))) {
                for (String line; (line = in.readLine()) != null; ) {
                    if (line.startsWith("MemAvailable:")) return Long.parseLong(line.replaceAll("\\D", "")) * 1024;
                }
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the free memory can't be read", e);
            }
            ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
            getSystemService(ActivityManager.class).getMemoryInfo(memory);
            return memory.availMem;
        }

        @Override
        public long freeBytes(Path folder) {
            return storage.freeBytes(folder.toString());
        }

        @Override
        public boolean batteryLow() {
            return BuildService.batteryLow(BuildService.this);
        }

        @Override
        public long now() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public void pause(long millis) throws InterruptedException {
            Thread.sleep(millis);
        }

        @Override
        public void flush() throws IOException {
            DeviceStorage.flush();
        }

        @Override
        public long wallClock() {
            return System.currentTimeMillis();
        }

        @Override
        public boolean gameRuns() {
            return GameProcess.running(BuildService.this);
        }

        @Override
        public String describe() {
            String version = "?";
            try {
                version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (PackageManager.NameNotFoundException e) {
                Log.w(LauncherActivity.TAG, "the App doesn't know itself", e);
            }
            return "WhiteRecomp " + version + " on " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
        }
    }
}
