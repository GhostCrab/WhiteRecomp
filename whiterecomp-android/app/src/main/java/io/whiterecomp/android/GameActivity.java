// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.NativeActivity;
import android.os.Bundle;
import android.os.Process;
import android.util.Log;
import io.whiterecomp.android.core.Dock;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameRun;
import io.whiterecomp.android.core.PlayingOptions;

/**
 * The game, in the ":game" process (AndroidManifest.xml). NativeActivity loads the APK's stub loader
 * (src/main/jni/game_loader.c) and calls its ANativeActivity_onCreate; the stub asks this Activity for the game
 * library's path through {@link #gameLibraryPath()}, loads it and hands it the same startup call, so the game runs
 * through its own NativeActivity glue as in Upstream's APK.
 *
 * The Dock (DockDrawer) opens over it when the Build's own hook asks (game-hooks/dock.c), and does its work through the native
 * methods here, which that hook registers as the game starts. A game library Built without the hook never asks.
 *
 * It leaves marks of the run (the core's GameRun), from which Home tells afterwards how the game ended. It starts a game
 * only when Play asked for one: when Android makes this Activity again by itself, after it ended the process of a game
 * left in the background, it closes at once, and the Player reads on Home what happened.
 */
public final class GameActivity extends NativeActivity implements Dock.Game, PlayingOptions.Game {
    private GameRunFile marks;
    private boolean asked;
    private boolean finished;
    private DockDrawer dock; // (null: not opened yet)

    @Override
    protected void onCreate(Bundle saved) {
        marks = new GameRunFile(getFilesDir());
        asked = GameRun.parse(marks.read()).mayStart();
        marks.add(asked ? GameRun.started(Process.myPid(), System.currentTimeMillis()) : GameRun.BROUGHT_BACK);
        super.onCreate(saved); // (runs the stub loader, and through it the game's own startup)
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
            if (dock == null) {
                // (this process is the game's: nobody else writes the file while it lives)
                RuntimeConfigFile config = new RuntimeConfigFile(getExternalFilesDir(null), () -> false);
                dock = new DockDrawer(this, this, new PlayingOptions(OptionsPane.table(this), config, this));
            }
            if (!dock.open(byTouch, axesHeld)) takeInput(axesHeld);
        });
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

    // ---- what the Dock asks of the game: game-hooks/dock.c and options.c have the other half, by these names and signatures
    @Override
    public native void hold(boolean on);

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

    @Override
    protected void onStart() {
        super.onStart();
        if (dock != null) dock.shown(true);
    }

    @Override
    protected void onStop() {
        if (dock != null) dock.shown(false);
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
        super.onDestroy();
        Process.killProcess(Process.myPid());
    }
}
