// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.NativeActivity;
import android.os.Bundle;
import android.os.FileObserver;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.util.Log;
import io.whiterecomp.android.core.BattlePage;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.GameState;
import io.whiterecomp.android.core.DeviceMetrics;
import io.whiterecomp.android.core.Dock;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameRun;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.MetricsFeed;
import io.whiterecomp.android.core.MetricsPage;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.PlayingOptions;
import io.whiterecomp.android.core.QuickActions;
import java.io.IOException;
import java.util.Set;

/**
 * The game, in the ":game" process (AndroidManifest.xml). NativeActivity loads the APK's stub loader
 * (src/main/jni/game_loader.c) and calls its ANativeActivity_onCreate; the stub asks this Activity for the game
 * library's path through {@link #gameLibraryPath()}, loads it and hands it the same startup call, so the game runs
 * through its own NativeActivity glue as in Upstream's APK.
 *
 * The Dock (DockDrawer) opens over it when the Build's own hook asks (game-hooks/dock.c), and does its work through the native
 * methods here, which that hook and those it starts (options.c, frames.c) register as the game starts. A game library Built
 * without the hook never asks, and one without those two lacks their methods alone.
 *
 * <p>The Metrics display (MetricsOverlay) is over it too, while the option is on, with the frames' numbers frames.c gives and
 * what this process reads of the device (DeviceReadings). A button given to it steps through its levels: the buttons' hook tells
 * {@link #stepMetrics}. While the Companion's metrics page is up, the display is hidden (the core's MetricsPage).
 *
 * <p>On a device with a second screen the Companion is there (CompanionScreen), while the option is on: what it shows and does is
 * the core's Companion, and its switches end in the Build's own hook (game-hooks/companion.c), by the native methods here.
 *
 * While it runs, the Launcher's process is told of every save it writes, for Steam Cloud (SaveSyncService).
 *
 * It leaves marks of the run (the core's GameRun), from which Home tells afterwards how the game ended. It starts a game
 * only when Play asked for one: when Android makes this Activity again by itself, after it ended the process of a game
 * left in the background, it closes at once, and the Player reads on Home what happened.
 */
public final class GameActivity extends NativeActivity implements Dock.Game, PlayingOptions.Game, Companion.Game {
    private GameRunFile marks;
    private boolean asked;
    private boolean finished;
    private DockDrawer dock; // (null: not opened yet)
    private PlayingOptions playing; // (null: not asked for yet)
    private FileObserver saves; // (only held: SaveSyncService.watch. Null with the saves' sync off)
    private boolean countsFrames = true; // (until the game library says otherwise, as the next)
    private boolean keepsFrames = true;
    private MetricsOverlay metrics; // (null: not started)
    // (between the choice and the display: hidden while the Companion's metrics page is up)
    private final MetricsPage metricsPage = new MetricsPage(this::showOnTheGame);
    private boolean inFront;
    private boolean hasSwitches = true; // (until the game library says otherwise)
    private Companion companion; // (null: nobody asked for a game, as the next)
    private CompanionScreen secondScreen;
    private boolean held; // (the game, by the Dock's Pause or the Companion's)
    private boolean optionsAsked; // (the Companion's "Options", while the Dock it asked for isn't open yet)

    @Override
    protected void onCreate(Bundle saved) {
        marks = new GameRunFile(getFilesDir());
        asked = GameRun.parse(marks.read()).mayStart();
        ShaderFiles.request(this).delete(); // (a request left over would make this game one that only compiles: game-hooks/prepare.c)
        marks.add(asked ? GameRun.started(Process.myPid(), System.currentTimeMillis()) : GameRun.BROUGHT_BACK);
        if (asked) saves = SaveSyncService.watch(this);
        ShaderFiles.givePack(this); // (before the library's startup, which reads the environment once)
        withoutWhatIsNotOffered();
        super.onCreate(saved); // (runs the stub loader, and through it the game's own startup)
        if (asked) startCompanion();
    }

    /**
     * What the Runtime does by itself since v0.0.44 and the App doesn't offer (ticket 93 asks whether to). In the environment and not in
     * ff13.cfg, where the lines would stay as if the Player had chosen them.
     * Quick Save is only in the Runtime's own menu, which the Dock stands in for: left on, it makes a file of 15 MB beside the Saves at the
     * first start, and a Save's image as each battle loads, for nothing.
     * The warm-up holds the game under "PREPARING GRAPHICS" in its first two minutes, whenever it finds no cache file of the Runtime's own.
     * With Turnip there never is one, for the Shader pack is the driver's (ShaderPack), so it would come at every start.
     */
    private static void withoutWhatIsNotOffered() {
        try {
            Os.setenv("XRC_QSAVE", "0", true);
            Os.setenv("XRC_VK_WARMUP", "0", true);
        } catch (ErrnoException e) {
            Log.w(LauncherActivity.TAG, "Quick Save and the warm-up can't be switched off", e);
        }
    }

    // ---- the Companion on a second screen

    private void startCompanion() {
        boolean on = true;
        try {
            on = OptionsTable.secondScreenOn(config());
        } catch (IOException e) { // (the default then)
            Log.w(LauncherActivity.TAG, "the second screen's option can't be read", e);
        }
        companion = new Companion(this, on);
        secondScreen = new CompanionScreen(this, companion, () -> !isFinishing() && (frames() != null || !countsFrames), CompanionPages.of(this), this::refreshDock, false);
    }

    /** Something was tapped on the second screen that shows there or in the Dock. */
    void companionChanged() {
        if (secondScreen != null) secondScreen.sync();
        refreshDock();
    }

    /** The Companion's page "Actions". */
    QuickActions quickActions() {
        return new QuickActions(companion, playing());
    }

    private void refreshDock() {
        if (dock != null) dock.refresh();
    }

    @Override
    public Integer speed() {
        if (!hasSwitches) return null;
        try {
            needLaterHooks();
            return companionSpeed();
        } catch (UnsatisfiedLinkError e) { // (a game library Built without game-hooks/companion.c)
            hasSwitches = false;
            return null;
        }
    }

    /**
     * Throws where the library lacks the methods that came after the first two switches: it counts as one without any, so that
     * the Player is asked for a new Build once and not page by page. The film's sign is the one asked: it changes nothing.
     */
    private void needLaterHooks() {
        companionFilm();
    }

    @Override
    public void turbo(boolean on) {
        if (hasSwitches) companionTurbo(on); // (the core asks for it only where speed() answered)
    }

    @Override
    public void switchSpeed() {
        if (hasSwitches) companionSwitchSpeed();
    }

    /** For a page of the Companion that shows what the game is at: asked only while that page is up, so only then is it read. */
    GameState readGame() {
        try {
            return GameState.of(companionGame());
        } catch (UnsatisfiedLinkError e) { // (a game library Built without game-hooks/game_state.c)
            return GameState.OLD_BUILD;
        }
    }

    /** As {@link #readGame}, for the battle's page. */
    GameState readBattle() {
        try {
            return GameState.of(companionFight());
        } catch (UnsatisfiedLinkError e) { // (a game library Built without the battle's lines)
            return GameState.OLD_BUILD;
        }
    }

    /** A paradigm shift tapped on the battle's page, for the game's own thread to carry out or drop. */
    void shiftParadigm(BattlePage.Shift shift) {
        try {
            companionShift(shift.index(), shift.deck(), shift.battle(), shift.at());
        } catch (UnsatisfiedLinkError e) { // (a game library Built without the shift, which gives no deck to tap)
            Log.w(LauncherActivity.TAG, "this Build can't shift paradigms", e);
        }
    }

    @Override
    public boolean battle() {
        try {
            return companionBattle();
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    @Override
    public String keptPin() {
        try {
            return OptionsTable.companionPin(config());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Companion's pin can't be read", e);
            return "";
        }
    }

    @Override
    public void keepPin(String page) {
        try {
            OptionsTable.keepCompanionPin(config(), page);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Companion's pin can't be kept", e);
        }
    }

    @Override
    public void useSpeed(int hundredths) {
        if (hasSwitches) companionUseSpeed(hundredths);
    }

    @Override
    public boolean film() {
        return hasSwitches && companionFilm();
    }

    @Override
    public boolean held() {
        return held;
    }

    @Override
    public void holdGame(boolean on) {
        hold(on);
        held = on;
    }

    @Override
    public void openOptions() {
        if (dock != null && dock.isUp()) {
            dock.showOptions();
            return;
        }
        optionsAsked = true;
        askForDock(); // (the hook calls openDock back)
    }

    @Override
    public Companion.DockEntry companionEntry() {
        return companion == null ? Companion.DockEntry.NONE : companion.dockEntry();
    }

    @Override
    public void showCompanion(boolean show) {
        if (companion == null) return;
        if (show) companion.show();
        else companion.hide();
        secondScreen.sync();
    }

    @Override
    public void companionOption(boolean on) {
        if (companion == null) return;
        companion.option(on);
        secondScreen.sync();
    }

    private void dockOpen(boolean open) {
        if (companion == null) return;
        companion.dock(open);
        secondScreen.sync();
    }

    /**
     * The game library to start, or null when there is none to: none Built yet, or nobody asked for a game. Called from
     * native code by the stub loader, by name and signature: keep both in step with game_loader.c.
     */
    String gameLibraryPath() {
        if (!asked) {
            Log.i(LauncherActivity.TAG, "Android brought back a game that had ended: back to Home instead");
            return null;
        }
        return GameLibrary.find(new AppFolder(getFilesDir())).orElse(null);
    }

    /** The game library couldn't be loaded, in the loader's words. Called by the stub loader, as above. */
    void gameLibraryFailed(String reason) {
        marks.add(GameRun.cannotLoad(reason));
    }

    /**
     * Start + Select, the on-screen options button, or a finger from the screen's right edge. Called by the hook, by name and
     * signature, on the game's input thread; it keeps the buttons from the game from then on, until takeInput.
     */
    void openDock(boolean byTouch, boolean axesHeld) {
        runOnUiThread(() -> {
            if (dock == null) dock = new DockDrawer(this, this, this::frames, playing(), this::dockOpen);
            if (!dock.open(byTouch, axesHeld)) takeInput(axesHeld);
            else if (optionsAsked) dock.showOptions();
            optionsAsked = false;
        });
    }

    /**
     * The button for the Metrics display was pressed. Called by the hook, by name and signature, on the game's thread; never
     * while the Dock is open.
     */
    void stepMetrics() {
        runOnUiThread(() -> {
            try {
                playing().stepMetrics();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the Metrics display's option can't be changed", e);
            }
        });
    }

    /** One for the Dock and the button, for the whole life of the game. */
    private PlayingOptions playing() {
        if (playing == null) playing = new PlayingOptions(OptionsPane.table(this), config(), this);
        return playing;
    }

    /** This process is the game's: nobody else writes the file while it lives. */
    private RuntimeConfigFile config() {
        return new RuntimeConfigFile(getExternalFilesDir(null), () -> false);
    }

    // ---- the Metrics display

    /** As the file has it, once the game's window is there. */
    private void startMetrics() {
        if (metrics != null || isFinishing()) return;
        try {
            showMetrics(MetricsDisplay.choice(config()));
        } catch (IOException e) { // (an extra: the game goes on without it)
            Log.w(LauncherActivity.TAG, "the Metrics display's option can't be read", e);
        }
    }

    @Override
    public void showMetrics(MetricsDisplay.Choice choice) {
        metricsPage.picked(choice);
    }

    MetricsPage metricsRule() {
        return metricsPage;
    }

    @Override
    public void metricsPage(boolean upAndLit) {
        metricsPage.upAndLit(upAndLit);
    }

    /** The display over the game: what was picked, or nothing while the metrics page is up. */
    private void showOnTheGame(MetricsDisplay.Choice choice) {
        if (metrics == null) {
            metrics = new MetricsOverlay(this, this::metricsFeed);
            metrics.shown(inFront);
        }
        try {
            metrics.show(choice);
        } catch (RuntimeException e) { // (a window Android refuses: the game goes on without it)
            Log.w(LauncherActivity.TAG, "the Metrics display can't be shown", e);
        }
    }

    /** Made and asked on the reading thread of the display, or of the Companion's metrics page. */
    MetricsFeed metricsFeed(MetricsDisplay.Choice choice) {
        DeviceReadings device = new DeviceReadings(this);
        return new MetricsFeed(choice, new MetricsFeed.Source() {
            @Override
            public DeviceMetrics.Readings read(Set<DeviceMetrics.Reading> wanted) {
                return device.now(wanted.contains(DeviceMetrics.Reading.FRAMES) ? frames() : null, wanted);
            }

            @Override
            public long[] intervals() {
                return GameActivity.this.intervals();
            }
        });
    }

    /** Null from a game library Built before frames.c kept each frame's time: the display has no graph then. */
    private long[] intervals() {
        if (!keepsFrames) return null;
        try {
            return frameHistory();
        } catch (UnsatisfiedLinkError e) {
            keepsFrames = false;
            return null;
        }
    }

    /** A game library Built before the Dock had options has no such method: the Dock opens the Runtime's menu there. */
    @Override
    public boolean takesOptions() {
        try {
            canReturnToCradle();
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    /** Null before the game's first, and always from a game library Built without game-hooks/frames.c. */
    private DeviceMetrics.Frames frames() {
        if (!countsFrames) return null;
        try {
            long[] times = frameTimes();
            return times == null ? null : new DeviceMetrics.Frames((int) times[0], times[1], times[2], times[3]);
        } catch (UnsatisfiedLinkError e) {
            countsFrames = false; // (Android logs an error for each try)
            return null;
        }
    }

    // ---- what the Dock asks of the game: game-hooks/dock.c, options.c and frames.c have the other half, by these names and signatures
    private native void hold(boolean on);

    private native void askForDock();

    /** In a game library without options.c alone. */
    @Override
    public native void showMenu(boolean byController);

    @Override
    public native void quit();

    @Override
    public native void takeInput(boolean axesHeld);

    @Override
    public native String option(String key);

    @Override
    public native void setOption(String key, String value);

    @Override
    public native boolean canReturnToCradle();

    @Override
    public native void returnToCradle();

    /** Those of the last second: how many, how long together, the longest, and how long ago the last came, in microseconds. */
    private native long[] frameTimes();

    /** The time of each of the last 512 frames at most, in microseconds, the oldest first; null before the second. */
    private native long[] frameHistory();

    // (game-hooks/companion.c has these, by these names and signatures)
    private native void companionTurbo(boolean on);

    private native int companionSpeed();

    private native void companionSwitchSpeed();

    private native void companionUseSpeed(int hundredths);

    private native boolean companionFilm();

    // (game-hooks/game_state.c has these)
    private native byte[] companionGame();

    private native byte[] companionFight();

    private native boolean companionBattle();

    private native void companionShift(int index, long deck, long battle, long at);

    @Override
    protected void onStart() {
        super.onStart();
        inFront = true;
        if (dock != null) dock.shown(true);
        if (secondScreen != null) secondScreen.shown(true);
        if (metrics != null) metrics.shown(true);
        else if (asked) getWindow().getDecorView().post(this::startMetrics); // (runs once the window is there)
    }

    @Override
    protected void onStop() {
        inFront = false;
        if (dock != null) dock.shown(false);
        if (metrics != null) metrics.shown(false);
        if (secondScreen != null) secondScreen.shown(false);
        super.onStop();
    }

    /** Every orderly end of the game comes through here: the Runtime closes the Activity, then ends the process. */
    @Override
    public void finish() {
        markFinished();
        super.finish();
    }

    private void markFinished() {
        if (asked && !finished) marks.add(GameRun.FINISHED);
        finished = true;
    }

    /**
     * The process ends with the game, so that a ":game" process always means a running game (GameProcess.java) and
     * the next start loads the library afresh, a newly Built one included. The Runtime ends the process itself; this
     * is for a start that never got that far: no library, or one that can't be loaded.
     */
    @Override
    protected void onDestroy() {
        if (isFinishing()) markFinished(); // (swiped away, which doesn't come through finish(); super may not return)
        if (dock != null) dock.destroy();
        if (metrics != null) metrics.destroy();
        if (secondScreen != null) secondScreen.destroy();
        if (saves != null) saves.stopWatching();
        super.onDestroy();
        Process.killProcess(Process.myPid());
    }
}
