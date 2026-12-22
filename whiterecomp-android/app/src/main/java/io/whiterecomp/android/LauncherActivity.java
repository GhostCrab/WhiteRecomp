// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import io.whiterecomp.android.core.Home;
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
 * game that ends comes back to Home. Before that it fills in the options ff13.cfg lacks (the core's OptionsTable).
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
 * page's tabs.
 */
public final class LauncherActivity extends Activity implements HomePage.Actions {
    static final String TAG = "WhiteRecomp";

    private enum Screen { HOME, SETTINGS, BUILDS, LATER }

    private static final List<TabbedPage.Tab> SETTINGS = List.of(
            new TabbedPage.Tab("Options", "Boosters and graphics options come in a later version."),
            new TabbedPage.Tab("Storage", "Choosing where the game goes comes in a later version."),
            new TabbedPage.Tab("Steam", "Signing in to Steam comes in a later version."),
            new TabbedPage.Tab("Saves", "Syncing your saves with Steam Cloud comes in a later version."),
            new TabbedPage.Tab("Updates", "Updating WhiteRecomp from here comes in a later version."),
            new TabbedPage.Tab("Help", "Checking your device and sharing logs come in a later version."));
    private static final List<TabbedPage.Tab> BUILDS = List.of(
            new TabbedPage.Tab("Now", "No Build is running. Building the game on this device comes in a later version."),
            new TabbedPage.Tab("History", "Past Builds are listed here in a later version."));

    private Screen screen = Screen.HOME;
    private int tab; // (the picked tab of Settings or Builds)
    private Home home; // (what Home shows, or showed last)
    private Page page;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved == null) {
            goBackToRunningGame();
        } else { // (made again after a rotation, or after Android ended the process)
            Screen was = Screen.valueOf(saved.getString("screen"));
            // (LATER belongs to the action Home showed then, which may be another by now)
            screen = was == Screen.LATER ? Screen.HOME : was;
            tab = saved.getInt("tab");
        }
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
        Home now = lookAtDevice();
        if (!now.equals(home)) {
            home = now;
            if (screen == Screen.HOME || screen == Screen.LATER) {
                show(Screen.HOME);
            }
        }
        Log.i(TAG, "Home's next action: " + home.next().label);
    }

    private Home lookAtDevice() {
        File shared = getExternalFilesDir(null); // (makes the folder on the first ask)
        if (shared == null) Log.w(TAG, "the App's folder on shared storage can't be reached now");
        AppFolder folder = new AppFolder(getFilesDir());
        return Home.look(new SharedFolder(shared), folder, folder.lastBuild());
    }

    // ---- pages

    private void show(Screen next) {
        Screen from = screen;
        screen = next;
        switch (next) {
            case HOME: {
                HomePage homePage = new HomePage(this, home, this);
                if (from == Screen.BUILDS) homePage.startOnBuilds();
                if (from == Screen.SETTINGS) homePage.startOnSettings();
                page = homePage;
                break;
            }
            case SETTINGS: {
                boolean wide = getResources().getConfiguration().screenWidthDp >= TabbedPage.SIDEBAR_FROM_DP;
                page = new TabbedPage(this, "Settings", SETTINGS, wide, tab, t -> tab = t, this::goHome);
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
            play();
        } else {
            show(Screen.LATER);
        }
    }

    // ---- the game

    private void play() {
        // (never under a running game, whose own menu writes ff13.cfg too)
        if (!GameProcess.running(this)) writeMissingOptions();
        startActivity(new Intent(this, GameActivity.class));
    }

    private void goBackToRunningGame() {
        if (GameProcess.running(this)) startActivity(new Intent(this, GameActivity.class));
    }

    /** A failure is logged and the game starts anyway, with the Runtime's own defaults (the phone's driver). */
    private void writeMissingOptions() {
        File folder = getExternalFilesDir(null);
        if (folder == null) {
            Log.w(TAG, "ff13.cfg not checked: the App's folder on shared storage isn't there now");
            return;
        }
        try {
            OptionsTable.writeMissingDefaults(new RuntimeConfigFile(folder));
        } catch (IOException e) {
            Log.w(TAG, "the options missing from ff13.cfg can't be written", e);
        }
    }

    // ---- controllers

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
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
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) onBackPressed();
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

    /** B, and Android's own Back: to Home, and from Home out of the App. */
    @Override
    public void onBackPressed() {
        if (screen == Screen.HOME) {
            super.onBackPressed();
        } else {
            goHome();
        }
    }
}
