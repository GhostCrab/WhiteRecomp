// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.CutsceneChoice;
import io.whiterecomp.android.core.CutsceneConversion;
import io.whiterecomp.android.core.CutsceneConversion.Progress;
import io.whiterecomp.android.core.CutsceneConversion.Stage;
import io.whiterecomp.android.core.Cutscenes;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.CutscenesNotice;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameFilesException;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.MeteredQuestion;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.SetupFlow;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.steam.SteamException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;

/**
 * Makes the game's cutscenes smaller (the core's CutsceneConversion) with the App out of sight and the screen off (WorkService), one after the
 * other in a process of the converter's own (CutsceneConverter). The Cutscenes page begins it and reads how far it is from {@link #status}.
 * Whatever ends it, the Launcher goes on with it the next time it is in front, unless the Player paused it or was told of a problem. While a
 * game, a Build, a preparing of shaders, a download or a move of the files runs, it waits, and its converter is ended.
 *
 * <p>What a new Player chose in setup begins by itself once setup has come through the shaders (SetupFlow.cutscenesBegin). With the App out of
 * sight, a notification says how it ended, or what it needs the Player for (the core's CutscenesNotice).
 *
 * <p>The originals that aren't there it downloads from Steam, one at a time, where the Player said yes to that; it asks before a metered connection
 * as the game's download does (Metered).
 *
 * <p>Another choice of cutscenes while it runs ends it first, and begins then ({@link #instead}).
 *
 * <p>Its notification is SmallerService's too, under one number, so that the Player sees one.
 */
public final class ConversionService extends WorkService {
    static final String CHANNEL = "cutscenes";
    static final int NOTIFICATION = 15;
    static final String TITLE = "Making cutscenes smaller";
    private static final String PAUSE = "pause";
    private static final String END = "end";
    private static final int PAUSED_BY_ANDROID = 16;
    /** The notification that it is over, and its kind (Notifications.tell). */
    private static final int NOTICE = 17;
    private static final String NOTICE_CHANNEL = "cutscenes-over";

    /**
     * @param progress null until there is something to say
     * @param problem why the last run ended too early; empty when nothing is wrong
     * @param signedOut it was that Steam ended the sign-in
     */
    record Status(boolean running, Progress progress, String problem, boolean signedOut) {
        static Status ended(String problem) {
            return new Status(false, null, problem, false);
        }
    }

    private static final Status IDLE = Status.ended("");
    private static volatile Status status = IDLE;
    private static volatile boolean moveBegins;
    private static Runnable after; // (what comes once this has ended: on the screen's thread alone)

    static Status status() {
        return status;
    }

    /** {@code files/cutscene-conversion.txt}. */
    static CutsceneConversion.Records records(Context c) {
        File record = new File(c.getFilesDir(), "cutscene-conversion.txt");
        return new CutsceneConversion.Records() {
            @Override
            public String conversion() {
                return DeviceStorage.text(record);
            }

            @Override
            public void conversion(String text) throws IOException {
                DeviceStorage.write(record, text);
            }
        };
    }

    private interface Change {
        /** Whether there is something to do now. */
        boolean make() throws IOException;
    }

    /**
     * The Player has said yes to it (DeviceCutscenes.ask).
     *
     * @param fromSteam the languages whose originals that aren't there are downloaded
     */
    static void begin(Context c, CutscenesPage.Change change, Set<Language> fromSteam) {
        act(c, () -> {
            if (!GameDownload.unfinished(DownloadService.records(c)).isPresent()) {
                return CutsceneConversion.begin(records(c), DownloadService.records(c), change.choice(), fromSteam, change.thenAsk());
            }
            CutsceneConversion.beginAfterDownload(records(c), DownloadService.records(c), change.choice(), fromSteam);
            DownloadService.change(c, change); // (it runs from here on, and this waits for it)
            return true;
        });
    }

    /** The Player goes on after a pause or a problem. */
    static void goOn(Context c) {
        act(c, () -> {
            CutsceneConversion.pause(records(c), false);
            return true;
        });
    }

    /** The Player wants those tried again that failed. */
    static void again(Context c) {
        act(c, () -> {
            CutsceneConversion.again(records(c));
            return true;
        });
    }

    private static void act(Context c, Change change) {
        if (status.running()) return;
        try {
            if (change.make()) run(c);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "cutscenes: making them smaller can't be begun", e);
            status = Status.ended("It can't be begun: this device's own storage may be full.");
        }
    }

    /** The Player is in the App again, and sees how it went. */
    static void takeNoticeAway(Context c) {
        c.getSystemService(NotificationManager.class).cancel(NOTICE);
    }

    private static void run(Context c) {
        status = new Status(true, null, "", false);
        takeNoticeAway(c); // (the last one's)
        c.getSystemService(NotificationManager.class).cancel(PAUSED_BY_ANDROID);
        try {
            c.startForegroundService(new Intent(c, ConversionService.class));
        } catch (IllegalStateException e) { // (the Player left the App in this very moment: Android starts nothing then)
            Log.w(LauncherActivity.TAG, "cutscenes: making them smaller begins when the App is in front again", e);
            status = IDLE;
        }
    }

    /**
     * Another choice of cutscenes, which {@code begin} begins: at once, or once the work that is under way has ended. Of that nothing half made
     * stays, and what is made and checked does.
     */
    static void instead(Context c, Runnable begin) {
        if (!status.running()) {
            begin.run();
            return;
        }
        after = begin;
        c.startService(new Intent(c, ConversionService.class).setAction(END));
    }

    private static void beginWhatComesAfter() {
        Runnable begin = after;
        after = null;
        if (begin != null) begin.run();
    }

    static void pause(Context c) {
        if (status.running()) c.startService(new Intent(c, ConversionService.class).setAction(PAUSE));
    }

    /** Goes on with what was cut short. Not with what the Player paused, or was told of a problem with. */
    static void continueUnfinished(Context c) {
        if (after != null) return; // (it has ended for another choice, which is about to begin)
        // (a Build made meanwhile is what it needed, and so is a new sign-in)
        boolean mended = status.problem().equals(CutscenesPage.NEEDS_BUILD) && !DeviceCutscenes.needsBuild(c) || status.signedOut() && Steam.account(c).signedIn();
        boolean toldOfProblem = !status.problem().isEmpty() && !mended;
        if (status.running() || toldOfProblem || !CutsceneConversion.goesOn(records(c), DownloadService.records(c))) return;
        if (CutsceneConversion.afterShaders(records(c)) && !SetupFlow.cutscenesBegin(LauncherActivity.setupResults(c, ShaderFiles.due()), ShaderService.running())) return;
        if (GameFiles.look(new DeviceStorage(c)).state() == GameFiles.State.THERE) run(c);
    }

    /**
     * A move of the game's files is begun by {@code begin}, which counts them and notes that it is under way: from then on this waits for it
     * ({@link #busy}). Meanwhile the converter is ended, and nothing beside the files is added, replaced or taken away.
     */
    static void beside(Context c, GameDownload.Change begin) throws IOException {
        moveBegins = true;
        try {
            synchronized (GameProcess.class) { // (GameProcess.unlessRuns, by which every change here is made)
                CutsceneConverter.endAndWait(c);
                begin.make();
            }
        } finally {
            moveBegins = false;
        }
    }

    /** What it waits for, in words that go on "Waits: "; null when nothing is in the way. */
    private static String busy(Context c) {
        if (moveBegins || moves(c)) return "the game's files are being moved";
        return ModTurn.whyNot(new ModTurn.Busy(GameProcess.runsOrStarts(c), BuildService.running(c) || PrepareService.status().running(), ShaderService.running(), false,
                DownloadService.status().running(), ImportService.running()));
    }

    /** Also one that isn't over and stands still: it counts the files when it goes on. */
    private static boolean moves(Context c) {
        try {
            return MoveService.status().running() || GameMove.unfinished(new MoveRecord(c)).isPresent();
        } catch (IOException e) {
            return true;
        }
    }

    // ---- the service

    private volatile boolean paused;

    public ConversionService() {
        super(CHANNEL, TITLE, NOTIFICATION, TITLE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && PAUSE.equals(intent.getAction())) {
            paused = true;
            stop = true;
            perform(startId, () -> {}); // (the run before it in the queue ends first)
            return START_NOT_STICKY;
        }
        if (intent != null && END.equals(intent.getAction())) {
            stop = true;
            perform(startId, () -> new Handler(Looper.getMainLooper()).post(ConversionService::beginWhatComesAfter)); // (the run before it in the queue has ended by then)
            return START_NOT_STICKY;
        }
        paused = false; // (gone on with right after a pause, before this service was gone)
        stop = false;
        show(0);
        perform(startId, () -> {
            Status ended = make();
            Log.i(LauncherActivity.TAG, "cutscenes: making them smaller ended: " + (ended.problem().isEmpty() ? "nothing is wrong" : ended.problem()));
            status = ended;
            tell(ended);
        });
        return START_NOT_STICKY;
    }

    private void tell(Status ended) {
        GameFiles game = GameFiles.look(new DeviceStorage(this));
        Cutscenes there = Cutscenes.look(game.state() == GameFiles.State.THERE ? Paths.get(game.folder()) : null);
        CutscenesNotice.of(records(this), there, GameDownload.last(DownloadService.records(this)).map(GameDownload::cutscenes).orElse(CutsceneChoice.NONE), ended.problem(), ended.signedOut(), GameProcess.appInFront(this)).ifPresent(
                notice -> Notifications.tell(this, NOTICE, NOTICE_CHANNEL, "Making cutscenes is over", notice.title(), notice.text(), notice.page()));
    }

    private Status make() {
        long began = SystemClock.elapsedRealtime();
        MeteredQuestion metered = Metered.begin(this, Metered.What.CUTSCENES, CutsceneConversion.meteredYes(records(this)));
        Device device = new Device(metered);
        try {
            if (paused) throw new StoppedException(); // (before it had even begun)
            new CutsceneConversion(device, new CutsceneConverter(this), Steam.port(this), Steam.account(this), this::at).run();
            Log.i(LauncherActivity.TAG, "cutscenes: all are made that can be, after " + (SystemClock.elapsedRealtime() - began) / 1000 + " s");
            return IDLE;
        } catch (StoppedException e) {
            if (!paused && !metered.declined()) return IDLE; // (Android's doing: it goes on by itself)
            try {
                if (metered.declined()) CutsceneConversion.decline(device, device.downloads());
                else CutsceneConversion.pause(device, true);
            } catch (IOException wrong) {
                Log.w(LauncherActivity.TAG, "cutscenes: the pause can't be kept", wrong);
            }
            return IDLE;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "cutscenes: making them smaller ended", e);
            if (e instanceof SteamException) return new Status(false, null, GameDownload.problem(e), ((SteamException) e).kind() == SteamException.Kind.SIGNED_OUT);
            return Status.ended(e instanceof GameFilesException ? e.getMessage() : "A file in the game's folder couldn't be read or written: " + e.getMessage());
        } catch (RuntimeException e) { // (a defect must not leave the page saying that it runs)
            Log.e(LauncherActivity.TAG, "cutscenes: making them smaller failed", e);
            return Status.ended("Something went wrong. Try again.");
        } finally {
            Metered.end(Metered.What.CUTSCENES, metered);
            CutsceneConverter.end(this);
        }
    }

    private void at(Progress progress) {
        Progress before = status.progress();
        boolean another = before == null || before.stage() != progress.stage() || before.ready() != progress.ready() || downloadStage(before) != downloadStage(progress);
        if (another) Log.i(LauncherActivity.TAG, "cutscenes: " + progress.stage() + ", " + progress.line() + (progress.downloading().isEmpty() ? "" : ". " + progress.downloading()));
        status = new Status(true, progress, "", false);
        // (a game can be left lying for hours, and so can a question)
        if (another) keepAwake(progress.stage() == Stage.MAKING || progress.stage() == Stage.DOWNLOADING && downloadStage(progress) != GameDownload.Stage.METERED);
        if (!stop) update(progress.percent());
    }

    private static GameDownload.Stage downloadStage(Progress progress) {
        return progress.download() == null ? null : progress.download().stage();
    }

    @Override
    boolean asksAboutConnection() {
        return Metered.asks(Metered.What.CUTSCENES);
    }

    /** What the notification says now. */
    static String line() {
        Progress progress = status.progress();
        if (progress == null) return "Getting ready\u2026";
        if (progress.stage() == Stage.DOWNLOADING) return progress.percent() + " %. " + progress.downloading();
        return progress.stage() == Stage.MAKING ? progress.percent() + " %, " + progress.line() : progress.line();
    }

    static int percent() {
        Progress progress = status.progress();
        return progress == null ? 0 : progress.percent();
    }

    @Override
    String text(int percent) {
        return line();
    }

    @Override
    Notification.Action action() {
        return pauseAction(this);
    }

    /** For both services' notification. */
    static Notification.Action pauseAction(Context c) {
        PendingIntent pause = PendingIntent.getService(c, 0, new Intent(c, ConversionService.class).setAction(PAUSE), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "Pause", pause).build();
    }

    /** Android 15 and newer: told as of a download (DownloadService.timedOut). */
    @Override
    void timedOut() {
        getSystemService(NotificationManager.class).notify(PAUSED_BY_ANDROID, plain()
                .setContentTitle(TITLE + ": paused by Android")
                .setContentText("Open WhiteRecomp to continue.")
                .setAutoCancel(true)
                .build());
    }

    private final class Device implements CutsceneConversion.Device {
        private final DeviceStorage storage = new DeviceStorage(ConversionService.this);
        private final CutsceneConversion.Records record = records(ConversionService.this);
        private final GameDownload.Records downloads = DownloadService.records(ConversionService.this);
        private final MeteredQuestion metered;

        Device(MeteredQuestion metered) {
            this.metered = metered;
        }

        @Override
        public Path game() {
            GameFiles game = GameFiles.look(storage);
            return game.state() == GameFiles.State.THERE ? Paths.get(game.folder()) : null;
        }

        @Override
        public GameDownload.Records downloads() {
            return downloads;
        }

        @Override
        public String busy() {
            return ConversionService.busy(ConversionService.this);
        }

        @Override
        public boolean batteryLow() {
            return BuildService.batteryLow(ConversionService.this);
        }

        @Override
        public long freeBytes(Path folder) {
            return storage.freeBytes(folder.toString());
        }

        @Override
        public boolean unlessBusy(GameDownload.Change change) throws IOException {
            boolean[] made = {false};
            GameProcess.unlessRuns(ConversionService.this, () -> {
                if (busy() != null) return;
                change.make();
                made[0] = true;
            });
            return made[0];
        }

        @Override
        public boolean stopped() {
            return stop || metered.declined();
        }

        @Override
        public boolean mayDownload(long left) {
            return metered.mayDownload(left);
        }

        @Override
        public long now() {
            return SystemClock.elapsedRealtime();
        }

        @Override
        public void pause(long millis) {
            SystemClock.sleep(millis);
        }

        @Override
        public void flush() throws IOException {
            DeviceStorage.flush();
        }

        @Override
        public void smallerAreThere() throws IOException {
            OptionsTable.playCutscenes(new RuntimeConfigFile(getExternalFilesDir(null), () -> false), true);
        }

        @Override
        public String conversion() {
            return record.conversion();
        }

        @Override
        public void conversion(String text) throws IOException {
            record.conversion(text);
        }
    }
}
