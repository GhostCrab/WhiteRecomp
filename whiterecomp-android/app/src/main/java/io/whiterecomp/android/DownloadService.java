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
import io.whiterecomp.android.core.CutsceneChoice;
import io.whiterecomp.android.core.CutsceneConversion;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.MeteredQuestion;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.SavesInSetup;
import io.whiterecomp.android.core.StorageChoice;
import io.whiterecomp.android.core.build.BuildHistory;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.steam.SteamException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.io.File;
import java.nio.file.Paths;
import java.util.Optional;

/**
 * Downloads the game from Steam, repairs it, or goes over to another choice of cutscenes (the core's GameDownload), with the App out of sight and the screen off
 * (WorkService). The pages read how far it is from {@link #status}. Whatever ends it, the download's record stays, and the
 * Launcher goes on with it the next time it is in front, unless the Player paused it or was told of a problem. While a game runs, it
 * waits with everything that would change files under it (GameProcess), and before a metered connection it waits for the Player (Metered).
 *
 * <p>In setup it has Prepare and the Build begin beside it as soon as it fetches (BuildService.besideTheDownload). Neither ends the other. Once only cutscenes are left, shaders are prepared and Mods are added beside it ({@link #changesTheGame}). It and a move of the game's files
 * (MoveService) never run at the same time.
 */
public final class DownloadService extends WorkService {
    private static final String PAUSE = "pause";
    private static final int PAUSED_BY_ANDROID = 5;

    /**
     * @param stage null until there is something to say
     * @param problem why the last run ended too early; empty when nothing is wrong
     */
    record Status(boolean running, Stage stage, long done, long total, String problem, boolean signedOut) {
        static Status ended(String problem, boolean signedOut) {
            return new Status(false, null, 0, 0, problem, signedOut);
        }
    }

    private static final Status IDLE = Status.ended("", false);
    private static volatile Status status = IDLE;

    static Status status() {
        return status;
    }

    static GameDownload.Records records(Context context) {
        return new Records(context.getFilesDir());
    }

    /** Whether it runs and more than cutscenes is still to come: what reads the game's other files waits for that, and for no cutscene. */
    static boolean changesTheGame(Context context) {
        return status.running() && !GameDownload.onlyCutscenesLeft(records(context));
    }

    /** A Mod that is being added holds up all but the cutscenes; cutscenes that a PC sends hold up those too. */
    private static boolean waitsForImport(Context context) {
        return ImportService.holds(ModTurn.Work.GAME_FILES) && (ImportService.takesCutscenes() || !GameDownload.onlyCutscenesLeft(records(context)));
    }

    /** The Player wants the game with those cutscenes, or wants it repaired. */
    static void begin(Context context, CutsceneChoice cutscenes) {
        act(context, () -> GameDownload.begin(records(context), cutscenes));
    }

    /** The Player wants other cutscenes, and has said yes to what that deletes and downloads (DeviceCutscenes.ask). */
    static void change(Context context, CutscenesPage.Change change) {
        act(context, () -> GameDownload.change(records(context), change.choice(), change.delete(), change.thenAsk()));
    }

    /**
     * The Player goes on from setup's Download step, over whatever is there of the game. Smaller cutscenes come after setup's shaders
     * (ConversionService), and a question about a metered connection counts them too.
     */
    static void beginInSetup(Context context, CutscenesPage.Change change) {
        act(context, () -> {
            GameDownload.Records records = records(context);
            Optional<GameDownload> unfinished = GameDownload.unfinished(records);
            CutsceneConversion.beginInSetup(ConversionService.records(context), change.choice(), true);
            // (originals that are there and aren't wanted go, also those that no download of the App's brought)
            if (change.delete().isEmpty() && !unfinished.isPresent()) GameDownload.begin(records, change.choice());
            else if (change.delete().isEmpty() && change.choice().equals(unfinished.get().cutscenes())) GameDownload.pause(records, false);
            else GameDownload.change(records, change.choice(), change.delete(), change.thenAsk());
            CutsceneConversion.forgetUnwanted(ConversionService.records(context), records);
        });
    }

    /** The Player goes on with it, or tries again. */
    static void goOn(Context context) {
        act(context, () -> GameDownload.pause(records(context), false));
    }

    private interface Change {
        void make() throws IOException;
    }

    private static void act(Context context, Change change) {
        if (status.running()) return;
        if (waitsForImport(context)) {
            status = Status.ended("A mod is being added. Try again when that is over.", false);
            return;
        }
        try {
            if (MoveService.status().running() || GameMove.unfinished(new MoveRecord(context)).isPresent()) {
                status = Status.ended("The game's files are being moved to another place. Try again when that is over.", false);
                return;
            }
            change.make();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the download can't be begun", e);
            status = Status.ended("The download can't be begun: this device's own storage may be full.", false);
            return;
        }
        run(context);
    }

    static void pause(Context context) {
        if (status.running()) context.startService(new Intent(context, DownloadService.class).setAction(PAUSE));
    }

    private static void run(Context context) {
        status = new Status(true, null, 0, 0, "", false);
        context.getSystemService(NotificationManager.class).cancel(PAUSED_BY_ANDROID);
        try {
            context.startForegroundService(new Intent(context, DownloadService.class));
        } catch (IllegalStateException e) { // (the Player left the App in this very moment: Android starts nothing then)
            Log.w(LauncherActivity.TAG, "the download begins when the App is in front again", e);
            status = IDLE;
        }
    }

    /** Goes on with a download that was cut short. Not with one that the Player paused, or was told of a problem with. */
    static void continueUnfinished(Context context) {
        if (status.running() || waitsForImport(context)) return;
        // (what the Player had deleted goes without Steam too. Not again and again, where that has said already that it needs a sign-in)
        if (!Steam.account(context).signedIn() && (GameDownload.deleting(records(context)).isEmpty() || !status.problem().isEmpty())) return;
        if (!status.problem().isEmpty() && !status.signedOut()) return; // (whoever is signed in again wants it to go on)
        try {
            if (MoveService.status().running() || GameMove.unfinished(new MoveRecord(context)).isPresent()) return;
        } catch (IOException e) {
            return;
        }
        if (GameDownload.unfinished(records(context)).filter(d -> d.state() == GameDownload.State.RUNNING).isPresent()) run(context);
    }

    private volatile boolean paused;
    private boolean fetched; // (something, since it last began to)

    public DownloadService() {
        super("download", "Downloading the game", 4, "Downloading FINAL FANTASY XIII");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && PAUSE.equals(intent.getAction())) {
            paused = true;
            stop = true;
            perform(startId, () -> {}); // (the run before it in the queue ends first)
            return START_NOT_STICKY;
        }
        paused = false; // (gone on with right after a pause, before this service was gone)
        stop = false;
        show(0);
        perform(startId, () -> {
            Status ended = download();
            Log.i(LauncherActivity.TAG, "the game's download ended: " + (ended.problem().isEmpty() ? "nothing is wrong" : ended.problem()));
            status = ended;
        });
        return START_NOT_STICKY;
    }

    @Override
    Notification.Action action() {
        PendingIntent pause = PendingIntent.getService(this, 0, new Intent(this, DownloadService.class).setAction(PAUSE), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "Pause", pause).build();
    }

    /** Android 15 and newer: the owner's decision (ticket 07) is that the Player is told, and that opening the App goes on. */
    @Override
    void timedOut() {
        getSystemService(NotificationManager.class).notify(PAUSED_BY_ANDROID, plain()
                .setContentTitle("Download paused by Android")
                .setContentText("Open WhiteRecomp to continue.")
                .setAutoCancel(true)
                .build());
    }

    private Status download() {
        long began = SystemClock.elapsedRealtime();
        MeteredQuestion.Kept yes = CutsceneConversion.meteredYes(ConversionService.records(this), records(this));
        if (PrepareService.bytesBesideTheDownload(this) > 0) yes = MeteredQuestion.yesToBoth(yes, PrepareService.step(this).meteredYes());
        MeteredQuestion metered = Metered.begin(this, Metered.What.GAME, yes);
        Device device = new Device(metered);
        try {
            if (paused) throw new StoppedException(); // (before it had even begun)
            GameDownload.run(device, Steam.port(this), Steam.account(this), this::at);
            Log.i(LauncherActivity.TAG, "the game is whole, after " + (SystemClock.elapsedRealtime() - began) / 1000 + " s");
            return IDLE;
        } catch (StoppedException e) {
            if (!paused && !metered.declined()) return IDLE; // (Android's doing: it goes on by itself)
            try {
                if (metered.declined()) {
                    GameDownload.decline(device);
                    CutsceneConversion.forgetUnwanted(ConversionService.records(this), device);
                } else {
                    GameDownload.pause(device, true);
                }
            } catch (IOException wrong) {
                Log.w(LauncherActivity.TAG, "the pause can't be kept", wrong);
            }
            return IDLE;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's download ended", e);
            boolean signedOut = e instanceof SteamException && ((SteamException) e).kind() == SteamException.Kind.SIGNED_OUT;
            return Status.ended(GameDownload.problem(e), signedOut);
        } catch (RuntimeException e) { // (a defect must not leave the page saying that it runs)
            Log.e(LauncherActivity.TAG, "the game's download failed", e);
            return Status.ended("Something went wrong in the download. Try again.", false);
        } finally {
            Metered.end(Metered.What.GAME, metered);
        }
    }

    private synchronized void at(Stage stage, long done, long total) {
        boolean another = stage != status.stage();
        if (another) Log.i(LauncherActivity.TAG, "the game's download: " + stage + ", " + done + " of " + total);
        status = new Status(true, stage, done, total, "", false);
        if (another) keepAwake(stage != Stage.GAME_RUNS && stage != Stage.METERED); // (a game can be left lying for hours, and so can a question)
        if (another) fetched = false;
        else if (stage == Stage.DOWNLOADING && !fetched) { // (a piece has come: the first word of it is said before the connection is looked at)
            fetched = true;
            askAboutSaves(); // (before the Build, whose end is a sign of a setup that was finished)
            BuildService.besideTheDownload(this);
        }
        if (!stop && (another || stage == Stage.DOWNLOADING)) update(stage == Stage.DOWNLOADING ? percent(done, total) : 0);
    }

    /** Setup's question about the Saves is due (the core's SavesInSetup): also with the App out of sight, for when it comes back. */
    private void askAboutSaves() {
        try {
            boolean builtBefore = BuildService.history(this).entries().stream().anyMatch(b -> b.result() == BuildHistory.Result.DONE);
            new SavesInSetup(SaveSync.of(this)).downloadFetches(LauncherActivity.setupResults(this, false), builtBefore);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "setup's question about the saves can't be kept", e);
        }
    }

    @Override
    boolean asksAboutConnection() {
        return Metered.asks(Metered.What.GAME);
    }

    @Override
    String text(int percent) {
        return status.stage() == Stage.GAME_RUNS ? "Waits until the game has ended" : status.stage() == Stage.DELETING ? "Deleting cutscenes" : super.text(percent);
    }

    /** {@code files/game-download.txt} and, while one isn't over, the list of files found whole. */
    private static class Records implements GameDownload.Records {
        private final File record;
        private final File checked;

        Records(File folder) {
            record = new File(folder, "game-download.txt");
            checked = new File(folder, "game-download-checked.txt");
        }

        @Override
        public String download() {
            return DeviceStorage.text(record);
        }

        @Override
        public void download(String text) throws IOException {
            DeviceStorage.write(record, text);
        }

        @Override
        public String checked() {
            return DeviceStorage.text(checked);
        }

        @Override
        public void addChecked(String line) throws IOException {
            Files.write(checked.toPath(), (line + "\n").getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }

        @Override
        public void clearChecked() throws IOException {
            Files.deleteIfExists(checked.toPath());
        }
    }

    private final class Device extends Records implements GameDownload.Device {
        private final DeviceStorage storage = new DeviceStorage(DownloadService.this);
        private final MeteredQuestion metered;
        private final long after; // (what comes from Steam once this is over: originals of smaller cutscenes)

        Device(MeteredQuestion metered) {
            super(getFilesDir());
            this.metered = metered;
            after = CutsceneConversion.toCome(ConversionService.records(DownloadService.this), this, Paths.get(GameFiles.look(storage).folder()));
        }

        @Override
        public GameFiles.Storage storage() {
            return storage;
        }

        @Override
        public long freeBytes(Path folder) {
            return storage.freeBytes(folder.toString());
        }

        @Override
        public long bytesForTheBuild() {
            return GameLibrary.find(new AppFolder(getFilesDir())).isPresent() ? 0 : StorageChoice.buildBytesIn(storage, GameFiles.look(storage).folder());
        }

        @Override
        public boolean gameRuns() {
            return GameProcess.runsOrStarts(DownloadService.this) || shadersNeedTheGame();
        }

        /** Its process reads every file of the game but the cutscenes, each of which takes its stand-in's place in one step. */
        private boolean shadersNeedTheGame() {
            return ShaderService.running() && !GameDownload.onlyCutscenesLeft(this);
        }

        @Override
        public boolean unlessGameRuns(GameDownload.Change change) throws IOException {
            return !shadersNeedTheGame() && GameProcess.unlessRuns(DownloadService.this, change);
        }

        @Override
        public boolean stopped() {
            return stop || metered.declined();
        }

        @Override
        public boolean mayDownload(long left) {
            // (asked for every piece: what is there of the Build's files is only looked at where it can matter)
            return metered.mayDownload(left + after + (Metered.now(DownloadService.this) ? PrepareService.bytesBesideTheDownload(DownloadService.this) : 0));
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
        public void cutscenesAreThere(boolean smaller) throws IOException {
            OptionsTable.playCutscenes(new RuntimeConfigFile(getExternalFilesDir(null), () -> false), smaller);
        }

        @Override
        public void smallerIsDamaged(Language language) throws IOException {
            CutsceneConversion.repair(ConversionService.records(DownloadService.this), this, language);
        }
    }
}
