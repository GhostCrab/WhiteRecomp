// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.Conflict;
import io.whiterecomp.android.core.ConflictQuestions;
import io.whiterecomp.android.core.DownloadBar;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameRun;
import io.whiterecomp.android.core.Home;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.ScreenOn;
import io.whiterecomp.android.core.SetupFlow;
import io.whiterecomp.android.core.ShaderPreparation;
import io.whiterecomp.android.core.ShaderTurn;
import io.whiterecomp.android.core.build.BuildHistory;
import io.whiterecomp.android.core.build.GameBuild;
import io.whiterecomp.android.core.mods.ModFiles;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The Launcher: the App's icon opens this, in the main process. It shows one page at a time: Home (HomePage), Settings
 * and Builds (TabbedPage), or the guided setup (SetupPage). Which page that is, Home's state and setup's step are the core's
 * decisions (LauncherPage.java, Home.java, SetupFlow.java), looked up again whenever the Launcher comes forward. Files that
 * are being moved to another place, or downloaded, cutscenes that are made smaller, and a Build, go on then too, if something had cut that short
 * (MoveService, DownloadService, ConversionService, BuildService). Setup's Prepare step starts its work when the page shows it, or as soon as the game's download fetches something, and the Build after it (PrepareService, BuildService). A download that
 * isn't over has a bar above Home and setup (DownloadBarView), and one that
 * comes upon a metered connection has its question asked here, whatever the page (Metered). Now and then it asks the fork's releases for a
 * newer App (Updates).
 *
 * Play starts the game (GameActivity, in the ":game" process) on top of the Launcher, which stays underneath, so a
 * game that ends comes back to Home, also after a crash (UnderGameActivity sees to that). Before that it writes the options' defaults
 * that the game doesn't have by itself into ff13.cfg (the core's OptionsTable, which Settings' Options tab shows).
 * With the saves' automatic sync switched on, Play first waits for it and then asks about each Conflict (ConflictQuestion), and the game that has
 * ended is followed by another sync (SaveSync).
 * With a second screen and its option on, the game starts on the first screen also when the Launcher is on the second, where the
 * Companion goes (CompanionScreen).
 * Shaders that are missing come between: after the sync, Play shows their progress (ShaderPlayPage) and the game follows by itself,
 * unless the Player skips or leaves. A Build goes on into them too, on its page or setup's (the core's ShaderTurn).
 * Back on Home, the core tells how that game ended (LastGame.java); the log of one that ended badly is kept for sharing (LogShare).
 * The Launcher can be in front before the game's
 * process is gone, and Android writes its record a moment after that: until then it looks again, twice a second.
 *
 * Opened while the game runs, it goes back to that game. The App's icon does so by itself: Android brings the App's
 * task forward as it was, the game on top. Any other intent (a game frontend's) puts a new Launcher over the game, so
 * a newly opened one looks for a running game first (GameProcess) and brings it forward: GameActivity is singleTask in
 * the manifest, so there is never a second copy.
 *
 * It also makes the App's folder on shared storage (Android/data/io.whiterecomp.android/files), where the Runtime
 * looks for the game files, its ff13.cfg, and writes its log and saves. Android makes it on the first ask, owned by
 * the App, so the game files can be put there before the game first starts.
 *
 * Controllers: the D-pad moves the focus (Android's own focus search), A presses, B goes back, L1/R1 step through a
 * page's tabs. The Buttons page gets every button first while it asks for one.
 */
public final class LauncherActivity extends Activity implements HomePage.Actions, SetupPage.Actions {
    static final String TAG = "WhiteRecomp";

    private LauncherPage shown = LauncherPage.OPENED;
    private DeviceStorage storage;
    private PlacePicker places;
    private SteamPane steam;
    private DownloadPane download;
    private UpdatesPane updates;
    private ModAdding adding;
    private ModsPane mods;
    private CutscenesPane cutscenes;
    private SavesPane saves;
    private BuildPane build;
    private Home home; // (what Home shows, or showed last)
    private Page page;
    private DownloadBarView window; // (the page, and the download's bar above it)
    private SetupFlow.Step setupStep = SetupFlow.Step.WELCOME; // (the one that setup's page shows, or showed last)

    /** How often to look again for how the game ended, 500 ms apart: a crash report takes Android a few seconds. */
    private static final int LOOKS = 20;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable look = this::lookAgain;
    private int looksLeft;
    private LastGame lastGame;
    private boolean building; // (a Build runs)
    private boolean inFront; // (between onResume and onPause)
    private static volatile boolean playerHere; // (the Launcher is what the Player last touched, of all that is on the screens)
    private int waitsLeft; // (for a game that is still leaving, before the next may start)
    private Dialog syncing; // (what is shown while Play waits for the saves; null when it doesn't)
    private Metered.Asking metered;
    private final Runnable lookAtMetered = this::askAboutMetered;
    private final Runnable lookAtWork = this::keepScreenOn;
    private boolean savesLookedAt; // (since the Launcher came forward)
    private boolean modsLookedAt; // (the same, for the changed set)
    private ModsAtPlay modsAtPlay;
    private final Handler turns = new Handler(Looper.getMainLooper()); // (not cleared as the Launcher pauses)
    private Object looking; // (the look at the shaders that Play waits for; null when it waits for none)
    private Dialog lookingShown; // (what says so, once it has taken a moment)
    private Dialog waitingForChange; // (what is shown while Play waits for a change of the Randomizer; null when it doesn't)
    private boolean afterBuild; // (the shaders after a Build are being looked for)
    /** How long Play waits for the saves before the game starts without them. */
    private static final long SYNC_MILLIS = 20_000;
    /** In an intent: the page to open, by its kind's name, and its tab. */
    private static final String PAGE = "page";
    private static final String TAB = "tab";

    /** Opens the Launcher at that page, for a notification. A game that runs is gone back to all the same. */
    static Intent at(Context context, LauncherPage page) {
        return new Intent(context, LauncherActivity.class).putExtra(PAGE, page.kind().name()).putExtra(TAB, page.tab());
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        storage = new DeviceStorage(this);
        Context app = getApplicationContext();
        new Thread(() -> { // (a large cache takes seconds to copy, and a purge that was cut off may have much left to delete)
            ShaderFiles.takeOver(app);
            ShaderFiles.sweep(app);
        }, "shader-packs").start();
        DeviceMods.sweep(app);
        places = new PlacePicker(this, storage, saved, this::lookAnew);
        download = new DownloadPane(this, storage, this::lookAnew);
        steam = new SteamPane(this, storage, download, this::lookAnew);
        cutscenes = new CutscenesPane(this, storage, download, this::lookAnew, this::open);
        updates = new UpdatesPane(this);
        adding = new ModAdding(this, () -> mods.changed());
        saves = new SavesPane(this, saved, this::lookAnew);
        build = new BuildPane(this, () -> home, new PreparePane(this::lookAnew), this::lookAnew);
        metered = new Metered.Asking(this);
        window = new DownloadBarView(this, () -> open(LauncherPage.STEAM));
        setContentView(window.window());
        modsAtPlay = new ModsAtPlay(this);
        if (saved == null) {
            goBackToRunningGame();
            // (not once more when Android brings the App back from its list of recent ones, with the intent that opened it once)
            if ((getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) shown = askedFor(getIntent());
            if (isTaskRoot()) forgetSeenEnding(); // (opened afresh, not over a Launcher that is still there)
        } else { // (made again after a rotation, or after Android ended the process)
            shown = LauncherPage.restored(saved.getString("page"), saved.getInt("tab"));
        }
        looksLeft = LOOKS;
        home = lookAtDevice();
        show(shown);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        goBackToRunningGame();
        if (!intent.hasExtra(PAGE)) return;
        home = lookAtDevice();
        show(askedFor(intent));
    }

    private static LauncherPage askedFor(Intent intent) {
        return LauncherPage.restored(intent.getStringExtra(PAGE), intent.getIntExtra(TAB, 0));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("page", shown.kind().name());
        out.putInt("tab", shown.tab());
        places.save(out);
        saves.save(out);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        places.onActivityResult(request, result, data);
        adding.onActivityResult(request, result, data);
        saves.onActivityResult(request, result, data);
    }

    @Override
    protected void onResume() {
        super.onResume();
        inFront = true;
        looksLeft = LOOKS;
        savesLookedAt = false;
        modsLookedAt = false;
        BuildService.takeNoticeAway(this);
        ShaderService.takeNoticeAway(this);
        ImportService.takeNoticeAway(this);
        ConversionService.takeNoticeAway(this);
        if (!ShaderService.running()) ShaderFiles.restoreLog(this); // (of a preparing that the App didn't see the end of)
        boolean moving = MoveService.continueUnfinished(this);
        DownloadService.continueUnfinished(this);
        ConversionService.continueUnfinished(this);
        DeviceCutscenes.completeIndexes(getApplicationContext());
        Updates.checkNowAndThen(this, this::newerAppFound);
        boolean building = BuildService.continueUnfinished(this);
        lookAgain();
        if (moving || shown.isReadAgainInFront() || building && shown.kind() == LauncherPage.Kind.BUILDS) show(shown);
        logNextAction(); // (each time, changed or not: the device checks wait for it)
        SaveSync.onEnd(() -> handler.post(this::savesSynced));
        askAboutMetered();
        keepScreenOn();
    }

    /** Home's line about the saves may be another now. */
    private void savesSynced() {
        if (inFront) lookAgain();
    }

    /** Twice a second while the Launcher is in front: a download can come upon a metered connection at any time, and leave it. */
    private void askAboutMetered() {
        metered.look();
        lookAtDownload();
        if (page instanceof SetupPage) ((SetupPage) page).lookAtSaves();
        handler.postDelayed(lookAtMetered, 500);
    }

    /** The bar is brought up to date. Once only cutscenes are left the game is there, and setup and Home go on. */
    private void lookAtDownload() {
        boolean cameOrWent = window.look(DownloadBar.isOn(shown.kind(), setupStep), page.firstFocus());
        if (cameOrWent && shown.redrawnWhenTheDeviceChanged() || setupGoesOn()) show(shown);
        if (home.next() == Home.Action.DOWNLOAD && DownloadService.status().running() && GameFiles.look(storage).state() == GameFiles.State.THERE) lookAgain();
    }

    /** Beside a download, setup shows another step: the Build began or ended, or the download was paused with nothing else at work. */
    private boolean setupGoesOn() {
        boolean downloads = DownloadService.status().running() || window.isShown();
        boolean beside = setupStep == SetupFlow.Step.DOWNLOAD || setupStep == SetupFlow.Step.PREPARE || setupStep == SetupFlow.Step.BUILD;
        return shown.kind() == LauncherPage.Kind.SETUP && downloads && beside && SetupFlow.card(setupResults(this, false)) != setupStep;
    }

    /** Every second while the Launcher is in front: the screen stays on while the Build or the shaders are at work (the core's ScreenOn). */
    private void keepScreenOn() {
        // (a Build that has just ended is followed here at once: a moment with nothing at work would let the screen go off)
        if (goOnFromTheBuild()) lookAnew();
        boolean build = BuildService.running(this);
        ShaderService.Status shaders = ShaderService.status();
        boolean on = ScreenOn.stays(PrepareService.status().running() && !Metered.asks(Metered.What.PREPARE) || afterBuild, build,
                build && GameBuild.progress(BuildService.files(this)).paused(), shaders.running(),
                shaders.progress() == null ? null : shaders.progress().stage());
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        handler.removeCallbacks(lookAtWork);
        handler.postDelayed(lookAtWork, 1000);
    }

    private void logNextAction() {
        Log.i(TAG, "Home's next action: " + home.next().label + ": " + home.line());
    }

    @Override
    protected void onPause() {
        super.onPause();
        inFront = false;
        SaveSync.onEnd(null);
        handler.removeCallbacksAndMessages(null);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        metered.leave();
        stopWaitingForSaves(); // (gone to another app: nothing starts by itself later)
        stopLooking();
        if (waitingForChange != null) waitingForChange.dismiss();
        waitingForChange = null;
        modsAtPlay.leave();
    }

    /** Also false with another App beside the Launcher on a second screen, while the Player is in that one. */
    @Override
    public void onTopResumedActivityChanged(boolean top) {
        super.onTopResumedActivityChanged(top);
        playerHere = top;
    }

    static boolean playerIsHere() {
        return playerHere;
    }

    @Override
    protected void onDestroy() {
        places.close();
        updates.close();
        adding.close();
        if (isFinishing()) steam.leave();
        super.onDestroy();
    }

    private void lookAgain() {
        if (!GameProcess.running(this)) {
            looksLeft--; // (Android's record can only come once the game is gone)
            syncAfterGame();
            if (!modsLookedAt) {
                modsLookedAt = true;
                ModWork.look(this);
            }
        }
        Home now = lookAtDevice();
        LogShare.keepBadGame(this, traces(), lastGame);
        if (!now.equals(home)) {
            home = now;
            logNextAction();
            if (shown.redrawnWhenTheDeviceChanged()) show(shown);
        }
        if (shown.kind() == LauncherPage.Kind.HOME && lastGame.ending().bad()) {
            GameRunFile marks = new GameRunFile(getFilesDir());
            if (!GameRun.parse(marks.read()).seen()) marks.add(GameRun.SEEN);
        }
        boolean endingKnown = lastGame.ending() != LastGame.Ending.NOT_KNOWN_YET;
        if (!endingKnown && looksLeft > 0) lookIn(500);
        else followTheBuild();
    }

    private void lookIn(long millis) {
        handler.removeCallbacks(look);
        handler.postDelayed(look, millis);
    }

    /** Home says that a Build runs, that shaders are being prepared, or how many cutscenes are ready, until it doesn't. */
    private void followTheBuild() {
        boolean cutscenes = ConversionService.status().running() || !home.cutscenes().isEmpty() && DownloadService.status().running();
        if ((building || ShaderService.running() || cutscenes) && inFront) lookIn(2000);
    }

    /** The game's place is another, or a move of its files, setup's Prepare step or a Build began or ended: the page is drawn anew, whichever it is. */
    private void lookAnew() {
        if (inFront) {
            DownloadService.continueUnfinished(this); // (signed in again, or the move is over)
            ConversionService.continueUnfinished(this);
            BuildService.continueUnfinished(this); // (what it needs is there now)
        }
        home = lookAtDevice();
        followTheBuild();
        show(shown);
    }

    private Home lookAtDevice() {
        File shared = getExternalFilesDir(null); // (makes the folder on the first ask)
        if (shared == null) Log.w(TAG, "the App's folder on shared storage can't be reached now");
        AppFolder folder = new AppFolder(getFilesDir());
        building = BuildService.running(this);
        lastGame = LastGame.look(traces(), looksLeft > 0);
        goOnFromTheBuild();
        Home found = Home.look(storage, folder, folder.lastBuild(), BuildService.now(this), building, lastGame).with(SaveSync.of(this).need())
                .withCutscenes(DeviceCutscenes.line());
        DeviceCutscenes.lookAside(this, () -> handler.post(() -> {
            if (inFront) lookAgain();
        }));
        if (ShaderService.running()) return found.shadersBeingPrepared();
        // (Play's look is begun here, so that it has seldom anything left to do when Play is pressed)
        boolean waits = ShaderFiles.waiting();
        ShaderFiles.lookAside(this, verdict -> handler.post(() -> {
            if (inFront && ShaderFiles.waiting() != waits) lookAgain();
            if (inFront) ConversionService.continueUnfinished(this); // (it may have waited for this look)
        }));
        return found.next() == Home.Action.PLAY && waits ? found.shadersWait() : found;
    }

    /**
     * A Build that was asked for is done: the shaders are its next step. Only from the screen, where the compiling can be started. One that
     * ended in another way is followed by nothing.
     *
     * @return whether a Build's end was seen to, and the page may show something else now
     */
    private boolean goOnFromTheBuild() {
        Path shaders = ShaderFiles.folder(this).toPath();
        if (!inFront || !ShaderTurn.awaitsBuild(shaders)) return false;
        if (GameBuild.wanted(BuildService.files(this)) || BuildService.running(this) || PrepareService.status().running()) return false;
        try {
            if (ShaderTurn.afterBuild(shaders, false, BuildService.history(this).last()) != ShaderTurn.AfterBuild.SHADERS) return true;
        } catch (IOException e) {
            Log.w(TAG, "shaders: the step after the Build can't be taken", e);
            return false;
        }
        afterBuild = true;
        ShaderFiles.lookAside(this, verdict -> turns.post(() -> {
            afterBuild = false;
            if (verdict != ShaderTurn.Verdict.PREPARE || !inFront || ShaderService.running()) return;
            ShaderService.run(this);
            lookAnew();
        }));
        return true;
    }

    private GameTraces traces() {
        return new GameTraces(this, getExternalFilesDir(null));
    }

    // ---- pages

    private void show(LauncherPage.Kind kind) {
        show(new LauncherPage(kind, 0));
    }

    private void show(LauncherPage next) {
        LauncherPage.Kind from = shown.kind();
        if (next.kind() != from) {
            steam.leave();
            updates.leave();
        }
        shown = next;
        boolean wide = getResources().getConfiguration().screenWidthDp >= TabbedPage.SIDEBAR_FROM_DP;
        switch (next.kind()) {
            case HOME: {
                window.look(true, null); // (Home's picture leaves room for it)
                HomePage homePage = new HomePage(this, home, Updates.status().found() != null, window.isShown() ? DownloadBarView.HEIGHT : 0, this);
                if (page instanceof HomePage) homePage.startAsOn((HomePage) page);
                if (from == LauncherPage.Kind.BUILDS) homePage.startOnBuilds();
                if (from == LauncherPage.Kind.SETTINGS) homePage.startOnSettings();
                page = homePage;
                break;
            }
            case SETUP: page = setupPage(wide); break;
            case SHADERS_AT_PLAY: page = new ShaderPlayPage(this, this::goHome, this::skipAndPlay, this::prepareForPlayAgain, () -> shadersEnded(15)); break;
            case SETTINGS: page = new TabbedPage(this, "Settings", settings(), wide, next.tab(), this::picked, this::goHome); break;
            case BUILDS: page = new TabbedPage(this, "Builds", builds(), false, next.tab(), this::picked, this::goHome); break;
        }
        View start = page.firstFocus();
        start.setFocusedByDefault(true); // (where the first press of the D-pad goes after a touch)
        window.look(DownloadBar.isOn(next.kind(), setupStep), null);
        window.put(page.view(), start);
    }

    private List<TabbedPage.Tab> settings() {
        return List.of(
                new TabbedPage.Tab("Options", new OptionsPane(this, OptionsPane.table(this), runtimeConfig(), this::open)),
                // (its place in the list: LauncherPage.STORAGE)
                new TabbedPage.Tab("Storage", new StoragePane(this, storage, places, this::lookAnew)),
                // (its place in the list: LauncherPage.STEAM)
                new TabbedPage.Tab("Steam", steam),
                // (its place in the list: LauncherPage.CUTSCENES)
                new TabbedPage.Tab("Cutscenes", cutscenes),
                // (its place in the list: LauncherPage.SAVES)
                new TabbedPage.Tab("Saves", saves),
                // (its place in the list: LauncherPage.UPDATES)
                new TabbedPage.Tab("Updates", updates),
                // (its place in the list: LauncherPage.SHADERS)
                new TabbedPage.Tab("Shaders", new ShadersPane(this, this::lookAnew, this::open)),
                // (its place in the list: LauncherPage.MODS)
                new TabbedPage.Tab("Mods", mods = new ModsPane(this, runtimeConfig(), adding)),
                new TabbedPage.Tab("Help", new HelpPane(this, storage)));
    }

    private List<TabbedPage.Tab> builds() {
        return List.of(new TabbedPage.Tab("Now", build::showWithSteps), new TabbedPage.Tab("History", new BuildHistoryPane(this)));
    }

    private void picked(int tab) {
        shown = new LauncherPage(shown.kind(), tab);
    }

    @Override
    public void goHome() {
        ModWork.look(this); // (an option that a Mod goes by may have changed)
        home = lookAtDevice(); // (a card put in or taken out while another page was open)
        followTheBuild();
        show(LauncherPage.Kind.HOME);
    }

    @Override
    public void openSettings() {
        show(LauncherPage.Kind.SETTINGS);
    }

    @Override
    public void openStorage() {
        show(LauncherPage.STORAGE);
    }

    @Override
    public void openUpdates() {
        show(LauncherPage.UPDATES);
    }

    @Override
    public void open(LauncherPage page) {
        show(page);
    }

    private void newerAppFound() {
        if (inFront && shown.kind() == LauncherPage.Kind.HOME) show(shown);
    }

    @Override
    public void openBuilds() {
        show(LauncherPage.Kind.BUILDS);
    }

    // ---- setup

    private SetupPage setupPage(boolean wide) {
        SetupFlow.Results now = setupResults(this, ShaderFiles.look(this) == ShaderTurn.Verdict.PREPARE);
        // (nobody has to know about it: it begins by itself. Only from the screen, which Android lets start such work)
        if (SetupFlow.buildsByItself(now) && inFront) {
            BuildService.beginInSetup(this);
            now = setupResults(this, now.shadersDue());
        }
        SetupFlow.Step step = SetupFlow.card(now);
        setupStep = step;
        if (step == SetupFlow.Step.SHADERS && inFront && !ShaderService.running() && !ShaderService.status().endedShort()) ShaderService.run(this);
        if (inFront) ConversionService.continueUnfinished(this); // (begun beside the shaders, while the App is in front, it goes on after them by itself)
        return new SetupPage(this, now, wide, new StoragePane(this, storage, places, this::lookAnew), steam, download, new PreparePane(this::lookAnew), build,
                then -> DeviceFacts.look(this, storage, then), this, this::lookAnew);
    }

    static SetupFlow.Results setupResults(Context c, boolean shadersDue) {
        boolean library = GameLibrary.find(new AppFolder(c.getFilesDir())).isPresent();
        return new SetupFlow.Results(welcomedMark(c).exists(), GameFiles.look(new DeviceStorage(c)), Steam.account(c).signedIn(), PrepareService.step(c).done(), library,
                library && shadersDue,
                SetupFlow.Download.of(DownloadService.records(c), DownloadService.status().running(), DownloadService.status().stage()),
                PrepareService.status().running() || GameBuild.wanted(BuildService.files(c)));
    }

    private static File welcomedMark(Context c) {
        return new File(c.getFilesDir(), "setup-welcomed.txt");
    }

    @Override
    public void welcomed() {
        Notifications.ask(this); // (setup goes on beside the question, whatever the answer)
        try {
            DeviceStorage.write(welcomedMark(this), "The Player has read what setup needs.\n");
        } catch (IOException e) {
            Log.w(TAG, "setup can't be begun", e);
        }
        show(LauncherPage.Kind.SETUP);
    }

    @Override
    public void next(Home.Action action) {
        Home now = lookAtDevice();
        if (now.next() != action) { // (the card went out, or came in, since Home was drawn)
            home = now;
            logNextAction();
            show(LauncherPage.Kind.HOME);
        } else if (action == Home.Action.PLAY) {
            waitsLeft = 50; // (5 s: a process that hangs as it ends doesn't make the button do nothing for good)
            modsAtPlay.fresh();
            play(false);
        } else {
            show(LauncherPage.Kind.SETUP);
        }
    }

    // ---- the game

    /** @param synced the saves have had their turn */
    private void play(boolean synced) {
        play(synced, false);
    }

    /** @param prepared the shaders have had theirs: prepared or skipped */
    private void play(boolean synced, boolean prepared) {
        play(synced, prepared, null);
    }

    /** @param set the changed set of the game's data that the game is to read, empty for none; null while the Mods haven't had their turn */
    private void play(boolean synced, boolean prepared, Optional<Path> set) {
        GameRunFile marks = new GameRunFile(getFilesDir());
        boolean running = GameProcess.running(this);
        boolean leaving = running && GameRun.parse(marks.read()).leaving();
        // (a game started into a process that is ending would end with it, and one whose folder gets another name now loses it)
        if ((leaving || MoveService.renames(this)) && waitsLeft-- > 0) {
            handler.postDelayed(() -> play(synced, prepared, set), 100);
            return;
        }
        if (!running || leaving) { // (never under a running game, whose Dock writes ff13.cfg too)
            if (ImportService.toldToWait(this, ModTurn.Work.GAME)) return; // (it changes what the game would be given)
            // (the game waits for a change of the Randomizer: its Saves are being backed up, and it isn't made under a game)
            if (randomizerChanges()) {
                waitForRandomizer(() -> play(synced, prepared, set));
                return;
            }
            if (!synced && syncBeforePlay()) return;
            // (the game never starts beside a preparing, also one that was skipped and hasn't ended yet)
            if (ShaderService.running()) {
                show(LauncherPage.SHADERS_AT_PLAY);
                return;
            }
            if (ShaderProcess.running(this)) ShaderProcess.end(this);
            ShaderFiles.restoreLog(this); // (kept for this game, a preparing's log would come back over its own)
            // (the Mods before the shaders: other models need other shaders)
            if (set == null) {
                modsAtPlay.get(made -> play(synced, prepared, made));
                return;
            }
            if (!prepared) {
                lookThenPlay();
                return;
            }
            GameProcess.starts();
            CutsceneConverter.end(this); // (what it was making is made again after the game: ConversionService)
            if (GameFiles.look(storage).state() != GameFiles.State.THERE) { // (a repair put the game aside since Play was pressed: DownloadService)
                GameProcess.startsNot();
                goHome();
                logNextAction();
                return;
            }
            if (!prepareOptions(set)) {
                GameProcess.startsNot();
                if (shown.kind() == LauncherPage.Kind.SHADERS_AT_PLAY) goHome();
                modsAtPlay.unwritten(() -> play(true, false, null));
                return;
            }
            Shaders.prepareForPlay(this);
            // (its ending may have become known only now: pressed right after a crash)
            LogShare.keepBadGame(this, traces(), LastGame.look(traces(), false));
            tellSyncOfPlay();
            marks.delete();
        }
        if (shown.kind() == LauncherPage.Kind.SHADERS_AT_PLAY) show(LauncherPage.Kind.HOME); // (what lies under the game)
        // (a game already in the task is brought forward by this too, and what was above it goes: singleTask)
        UpdateInstaller.takeBack(this); // (Android would end the game for it)
        startActivities(new Intent[] {new Intent(this, UnderGameActivity.class), new Intent(this, GameActivity.class)}, whereTheGameGoes());
    }

    private boolean randomizerChanges() {
        return RandomizerSection.busy() || SaveSync.of(this).changing();
    }

    /** As {@link #lookThenPlay}: the press was taken, and the game follows when the change is made. */
    private void waitForRandomizer(Runnable then) {
        if (waitingForChange != null) return; // (pressed twice)
        Dialog waiting = ConfirmDialog.show(this, "Backing up your saves", "The game starts by itself when this is done.", Collections.emptyList());
        waitingForChange = waiting;
        waiting.setOnCancelListener(d -> waitingForChange = null); // (no game then)
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (waitingForChange != waiting) return;
                if (randomizerChanges()) {
                    handler.postDelayed(this, 100);
                    return;
                }
                waitingForChange = null;
                waiting.dismiss();
                then.run();
            }
        }, 100);
    }

    // ---- the shaders that Play waits for

    /**
     * Play goes on once it is known whether something is missing: at once where nothing has changed, else after the look, which says that
     * the press was taken. With something missing it waits for that to be prepared.
     */
    private void lookThenPlay() {
        if (looking != null) return; // (pressed twice)
        Object ticket = new Object();
        looking = ticket;
        handler.postDelayed(() -> {
            if (looking != ticket) return;
            lookingShown = ConfirmDialog.show(this, "Getting ready to play", "Looking at which shaders the game still needs.", Collections.emptyList());
            lookingShown.setOnCancelListener(d -> stopLooking()); // (no game then)
        }, 300);
        ShaderFiles.lookAside(this, verdict -> turns.post(() -> {
            if (looking != ticket) return;
            stopLooking();
            if (verdict == ShaderTurn.Verdict.PREPARE) {
                ShaderService.run(this);
                show(LauncherPage.SHADERS_AT_PLAY);
            } else {
                play(true, true);
            }
        }));
    }

    private void stopLooking() {
        looking = null;
        if (lookingShown != null) lookingShown.dismiss();
        lookingShown = null;
    }

    private void prepareForPlayAgain() {
        ShaderService.run(this);
        show(LauncherPage.SHADERS_AT_PLAY);
    }

    private void skipAndPlay() {
        ShaderFiles.skip(this);
        waitsLeft = 50;
        playOnceStopped();
    }

    private void playOnceStopped() {
        if (shown.kind() != LauncherPage.Kind.SHADERS_AT_PLAY) return;
        if (ShaderService.running()) {
            turns.postDelayed(this::playOnceStopped, 200);
        } else {
            play(true, true);
        }
    }

    /**
     * The preparing that Play waited for is over. The game follows only while the Player is here; as the compiling process ends, the
     * Launcher can take a moment to be in front again.
     */
    private void shadersEnded(int looks) {
        if (shown.kind() != LauncherPage.Kind.SHADERS_AT_PLAY) return;
        ShaderService.Status ended = ShaderService.status();
        if (!ended.done()) {
            show(shown); // (stopped, or a fault: the page says so)
        } else if (inFront && playerHere) {
            waitsLeft = 50;
            boolean itsDriver = false;
            try {
                itsDriver = ended.driver().equals(ShaderFiles.settings(this).driver());
            } catch (IOException e) {
                Log.w(TAG, "shaders: the options can't be read", e);
            }
            play(true, itsDriver); // (else the one for the driver in use is still to be looked at)
        } else if (looks > 0) {
            turns.postDelayed(() -> shadersEnded(looks - 1), 200);
        } else {
            goHome();
        }
    }

    /** Home, or another App: whoever leaves while Play waits gets no game later. The preparing goes on. */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (shown.kind() == LauncherPage.Kind.SHADERS_AT_PLAY) goHome();
    }

    /**
     * With the Launcher open on the lower screen, the game goes to the upper one while the option "Second screen" is on: Android
     * shows the Companion's window on a second screen alone. Null: where the Launcher is, as ever.
     */
    @SuppressWarnings("deprecation") // (the newer way to ask for this screen is Android 11's)
    private Bundle whereTheGameGoes() {
        if (getWindowManager().getDefaultDisplay().getDisplayId() == Display.DEFAULT_DISPLAY || CompanionScreen.find(this) == null) return null;
        try {
            if (!OptionsTable.secondScreenOn(runtimeConfig())) return null;
        } catch (IOException e) {
            Log.w(TAG, "the second screen's option can't be read", e);
            return null;
        }
        return ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle();
    }

    // ---- the saves (SaveSync), which nothing here asks Steam for until the Player has switched the automatic sync on

    /**
     * Whether the game has to wait. It starts when the sync is over, however that ended, and the Player has answered its Conflicts or put
     * them off; or at once when the Player doesn't want to wait. Without a connection nothing is asked: no answer could be carried out.
     */
    private boolean syncBeforePlay() {
        if (!SaveSync.of(this).on() || SaveSync.of(this).paused() || !SaveSync.online(this)) return false;
        waitForSaves("Syncing your saves", "The game starts by itself once your saves are the same here and on Steam.", done -> SaveSync.run(this, done), SYNC_MILLIS,
                result -> askThenPlay(new ConflictQuestions(result.conflicts()), false));
        return true;
    }

    /**
     * @param work what Play waits for, told whom to tell its end
     * @param most how long at most before the game starts without it; 0 for no such end
     */
    private void waitForSaves(String what, String explanation, Consumer<Consumer<Result>> work, long most, Consumer<Result> then) {
        Runnable start = () -> {
            stopWaitingForSaves();
            play(true);
        };
        Dialog waiting = ConfirmDialog.show(this, what, explanation, "Play now", start);
        waiting.setOnCancelListener(d -> stopWaitingForSaves()); // (no game then; the work goes on)
        syncing = waiting;
        work.accept(result -> handler.post(() -> {
            if (syncing != waiting) return;
            stopWaitingForSaves();
            then.accept(result);
        }));
        if (most == 0) return;
        handler.postDelayed(() -> {
            if (syncing == waiting) start.run();
        }, most);
    }

    /** @param again these were answered, and have changed since */
    private void askThenPlay(ConflictQuestions questions, boolean again) {
        Conflict c = questions.next();
        if (c == null) {
            settleThenPlay(questions.answers());
            return;
        }
        Dialog question = ConflictQuestion.show(this, c, again, questions.more(), "Decide later and play", () -> {
            questions.later();
            askThenPlay(questions, again);
        }, keep -> {
            questions.answer(keep);
            askThenPlay(questions, again);
        });
        question.setOnCancelListener(d -> { // (no game then, but what was decided so far holds)
            if (!questions.answers().isEmpty()) SaveSync.settle(this, questions.answers(), result -> {});
        });
    }

    /** The game doesn't start by itself in the save that the Player has just decided against: when this fails, they are asked. */
    private void settleThenPlay(List<Conflict.Answer> answers) {
        if (answers.isEmpty()) {
            play(true);
            return;
        }
        waitForSaves("Keeping what you chose", "The game starts by itself once it is done. If you play now, what isn't done yet is finished by the next sync, or you are asked again.",
                done -> SaveSync.settle(this, answers, done), 0, result -> {
                    if (result.state() != CloudSync.State.DONE) ConfirmDialog.showUnasked(this, "Your choice wasn't carried out", result.text(), "Play anyway", "Cancel", () -> play(true));
                    else askThenPlay(new ConflictQuestions(result.conflicts()), true);
                });
    }

    private void stopWaitingForSaves() {
        Dialog waiting = syncing;
        syncing = null;
        if (waiting != null) waiting.dismiss();
    }

    /** From here on no save is replaced, also not by a sync that Play didn't wait for. */
    private void tellSyncOfPlay() {
        try {
            SaveSync.of(this).gameStarts();
        } catch (IOException e) {
            Log.w(TAG, "that the saves have to be synced can't be kept", e);
        }
    }

    /** Once each time the Launcher comes forward: after a game, or a sync that found no connection. */
    private void syncAfterGame() {
        if (savesLookedAt) return;
        savesLookedAt = true;
        if (SaveSync.of(this).due()) SaveSyncService.start(this);
    }

    /** The App was closed and is opened again: Home is clean, unless the Player hasn't seen yet how the last game ended. */
    private void forgetSeenEnding() {
        GameRunFile marks = new GameRunFile(getFilesDir());
        if (GameRun.parse(marks.read()).seen()) marks.delete();
    }

    /** Whether a game runs that isn't on its way out. */
    private boolean gameRuns() {
        return GameProcess.running(this) && !GameRun.parse(new GameRunFile(getFilesDir()).read()).leaving();
    }

    private void goBackToRunningGame() {
        if (gameRuns()) {
            startActivity(new Intent(this, GameActivity.class), whereTheGameGoes());
        }
    }

    /**
     * A failure is logged and the game starts anyway, with the Runtime's own defaults (the phone's driver).
     *
     * @return false when the game mustn't start unasked (the core's Mods.writeLinesForPlay)
     */
    private boolean prepareOptions(Optional<Path> set) {
        try {
            OptionsPane.table(this).prepareForPlay(runtimeConfig());
        } catch (IOException e) {
            Log.w(TAG, "the options' defaults can't be written into ff13.cfg", e);
        }
        if (!DeviceMods.mods(this, runtimeConfig()).writeLinesForPlay(runtimeConfig(), set, modsAtPlay.leftOut(),
                e -> Log.w(TAG, "the Mods' lines can't be written into ff13.cfg", e))) {
            return false;
        }
        try { // (whether the game takes the set is read from its log once it has ended)
            ModFiles files = ModWork.files(this);
            ModWork.taken(this).started(files == null || !set.isPresent() ? Collections.emptyList() : files.archives());
        } catch (IOException e) {
            Log.w(TAG, "mods: that the game starts with them can't be noted", e);
        }
        try {
            List<String> on = new ArrayList<>();
            for (Mod mod : DeviceMods.mods(this, runtimeConfig()).all()) if (mod.on()) on.add(mod.name());
            ModWork.folderTaken(this).started(on, runtimeConfig().read());
        } catch (IOException e) {
            Log.w(TAG, "mods: that the game starts with them can't be noted", e);
        }
        return true;
    }

    private RuntimeConfigFile runtimeConfig() {
        return new RuntimeConfigFile(getExternalFilesDir(null), this::gameRuns);
    }

    // ---- controllers

    private boolean backPressed; // (B went down here, and isn't let go yet)

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        return page.takesMotion(e) || super.dispatchGenericMotionEvent(e);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (page.takesKey(e)) return true;
        boolean pressed = e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_BUTTON_A:
                // (after a touch nothing has the focus: the first press only shows it, so A never presses the unseen)
                if (pressed && getCurrentFocus() == null) {
                    page.firstFocus().requestFocusFromTouch();
                    return true;
                }
                return super.dispatchKeyEvent(new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(),
                        KeyEvent.KEYCODE_DPAD_CENTER, e.getRepeatCount(), e.getMetaState(), e.getDeviceId(), e.getScanCode(),
                        e.getFlags(), e.getSource()));
            case KeyEvent.KEYCODE_BUTTON_B:
                if (pressed) backPressed = true;
                // (a release alone is of a B that was held under a question over the page: ConfirmDialog)
                if (e.getAction() == KeyEvent.ACTION_UP && backPressed) {
                    backPressed = false;
                    if (!e.isCanceled()) onBackPressed();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_Y:
                return true; // (no meaning on this page: Android would make a press of it, of whatever has the focus)
            case KeyEvent.KEYCODE_BUTTON_L1:
                if (pressed) page.stepTab(-1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (pressed) page.stepTab(1);
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    /** B, and Android's own Back: out of a part of the page, else to Home, and from Home out of the App. */
    @Override
    public void onBackPressed() {
        if (page.back()) {
            return;
        }
        if (shown.kind() == LauncherPage.Kind.HOME) {
            super.onBackPressed();
        } else {
            goHome();
        }
    }
}
