// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import io.whiterecomp.android.core.GameRun;
import io.whiterecomp.android.core.Home;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.OptionsTable;
import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * The Launcher: the App's icon opens this, in the main process. It shows one page at a time: Home (HomePage), Settings
 * and Builds (TabbedPage), or a page saying that an action comes later (LaterPage). Home's state is the core's
 * decision (Home.java), looked up again whenever the Launcher comes forward.
 *
 * Play starts the game (GameActivity, in the ":game" process) on top of the Launcher, which stays underneath, so a
 * game that ends comes back to Home, also after a crash (UnderGameActivity sees to that). Before that it writes the options' defaults
 * that the game doesn't have by itself into ff13.cfg (the core's OptionsTable, which Settings' Options tab shows).
 * Back on Home, the core tells how that game ended (LastGame.java). The Launcher can be in front before the game's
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
public final class LauncherActivity extends Activity implements HomePage.Actions {
    static final String TAG = "WhiteRecomp";

    private enum Screen { HOME, SETTINGS, BUILDS, LATER }

    private static final List<TabbedPage.Tab> BUILDS = List.of(
            TabbedPage.Tab.later("Now", "No Build is running. Building the game on this device comes in a later version."),
            TabbedPage.Tab.later("History", "Past Builds are listed here in a later version."));

    private Screen screen = Screen.HOME;
    private int tab; // (the picked tab of Settings or Builds)
    private Home home; // (what Home shows, or showed last)
    private Page page;

    /** How often to look again for how the game ended, 500 ms apart: a crash report takes Android a few seconds. */
    private static final int LOOKS = 20;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int looksLeft;
    private LastGame lastGame;
    private int waitsLeft; // (for a game that is still leaving, before the next may start)

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved == null) {
            goBackToRunningGame();
            if (isTaskRoot()) forgetSeenEnding(); // (opened afresh, not over a Launcher that is still there)
        } else { // (made again after a rotation, or after Android ended the process)
            Screen was = Screen.valueOf(saved.getString("screen"));
            // (LATER belongs to the action Home showed then, which may be another by now)
            screen = was == Screen.LATER ? Screen.HOME : was;
            tab = saved.getInt("tab");
        }
        looksLeft = LOOKS;
        home = lookAtDevice();
        show(screen);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        goBackToRunningGame();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("screen", screen.name());
        out.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        looksLeft = LOOKS;
        lookAgain();
        logNextAction(); // (each time, changed or not: the device checks wait for it)
    }

    private void logNextAction() {
        Log.i(TAG, "Home's next action: " + home.next().label + ": " + home.line());
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacksAndMessages(null);
    }

    private void lookAgain() {
        if (!GameProcess.running(this)) looksLeft--; // (Android's record can only come once the game is gone)
        Home now = lookAtDevice();
        if (!now.equals(home)) {
            home = now;
            logNextAction();
            if (screen == Screen.HOME || screen == Screen.LATER) {
                show(Screen.HOME);
            }
        }
        if (screen == Screen.HOME && lastGame.ending().bad()) {
            GameRunFile marks = new GameRunFile(getFilesDir());
            if (!GameRun.parse(marks.read()).seen()) marks.add(GameRun.SEEN);
        }
        boolean endingKnown = lastGame.ending() != LastGame.Ending.NOT_KNOWN_YET;
        if (!endingKnown && looksLeft > 0) handler.postDelayed(this::lookAgain, 500);
    }

    private Home lookAtDevice() {
        File shared = getExternalFilesDir(null); // (makes the folder on the first ask)
        if (shared == null) Log.w(TAG, "the App's folder on shared storage can't be reached now");
        AppFolder folder = new AppFolder(getFilesDir());
        lastGame = LastGame.look(new GameTraces(this, shared), looksLeft > 0);
        return Home.look(new SharedFolder(shared), folder, folder.lastBuild(), lastGame);
    }

    // ---- pages

    private void show(Screen next) {
        Screen from = screen;
        screen = next;
        switch (next) {
            case HOME: {
                HomePage homePage = new HomePage(this, home, this);
                if (page instanceof HomePage) homePage.startAsOn((HomePage) page);
                if (from == Screen.BUILDS) homePage.startOnBuilds();
                if (from == Screen.SETTINGS) homePage.startOnSettings();
                page = homePage;
                break;
            }
            case SETTINGS: {
                boolean wide = getResources().getConfiguration().screenWidthDp >= TabbedPage.SIDEBAR_FROM_DP;
                page = new TabbedPage(this, "Settings", settings(), wide, tab, t -> tab = t, this::goHome);
                break;
            }
            case BUILDS: page = new TabbedPage(this, "Builds", BUILDS, false, tab, t -> tab = t, this::goHome); break;
            case LATER: page = new LaterPage(this, home.next(), this::goHome); break;
        }
        View start = page.firstFocus();
        start.setFocusedByDefault(true); // (where the first press of the D-pad goes after a touch)
        setContentView(page.view());
        start.requestFocus(); // (takes nothing in touch mode, where Android shows no focus)
    }

    private List<TabbedPage.Tab> settings() {
        return List.of(
                new TabbedPage.Tab("Options", new OptionsPane(this, optionsTable(), runtimeConfig())),
                TabbedPage.Tab.later("Storage", "Choosing where the game goes comes in a later version."),
                TabbedPage.Tab.later("Steam", "Signing in to Steam comes in a later version."),
                TabbedPage.Tab.later("Saves", "Syncing your saves with Steam Cloud comes in a later version."),
                TabbedPage.Tab.later("Updates", "Updating WhiteRecomp from here comes in a later version."),
                TabbedPage.Tab.later("Help", "Checking your device and sharing logs come in a later version."));
    }

    private void goHome() {
        show(Screen.HOME);
    }

    @Override
    public void openSettings() {
        tab = 0;
        show(Screen.SETTINGS);
    }

    @Override
    public void openBuilds() {
        tab = 0;
        show(Screen.BUILDS);
    }

    @Override
    public void next(Home.Action action) {
        if (action == Home.Action.PLAY) {
            waitsLeft = 50; // (5 s: a process that hangs as it ends doesn't make the button do nothing for good)
            play();
        } else {
            show(Screen.LATER);
        }
    }

    // ---- the game

    private void play() {
        GameRunFile marks = new GameRunFile(getFilesDir());
        boolean running = GameProcess.running(this);
        boolean leaving = running && GameRun.parse(marks.read()).leaving();
        if (leaving && waitsLeft-- > 0) { // (a game started into a process that is ending would end with it)
            handler.postDelayed(this::play, 100);
            return;
        }
        if (!running || leaving) { // (never under a running game, whose own menu writes ff13.cfg too)
            prepareOptions();
            marks.delete();
        }
        // (a game already in the task is brought forward by this too, and what was above it goes: singleTask)
        startActivities(new Intent[] {new Intent(this, UnderGameActivity.class), new Intent(this, GameActivity.class)});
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
            startActivity(new Intent(this, GameActivity.class));
        }
    }

    /** A failure is logged and the game starts anyway, with the Runtime's own defaults (the phone's driver). */
    private void prepareOptions() {
        RuntimeConfigFile config = runtimeConfig();
        if (config == null) {
            Log.w(TAG, "ff13.cfg not checked: the App's folder on shared storage isn't there now");
            return;
        }
        try {
            optionsTable().prepareForPlay(config);
        } catch (IOException e) {
            Log.w(TAG, "the options' defaults can't be written into ff13.cfg", e);
        }
    }

    /** The options for this device's screen, the one the game runs on. */
    private OptionsTable optionsTable() {
        Display.Mode screen = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getMode();
        return new OptionsTable(screen.getPhysicalWidth(), screen.getPhysicalHeight());
    }

    /** ff13.cfg; null while the App's folder on shared storage can't be reached. */
    private RuntimeConfigFile runtimeConfig() {
        File folder = getExternalFilesDir(null);
        return folder == null ? null : new RuntimeConfigFile(folder, this::gameRuns);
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
        if (screen == Screen.HOME) {
            super.onBackPressed();
        } else {
            goHome();
        }
    }
}
