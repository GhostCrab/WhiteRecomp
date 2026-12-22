// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.NativeActivity;
import android.os.Bundle;
import android.os.Process;
import android.util.Log;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameRun;

/**
 * The game, in the ":game" process (AndroidManifest.xml). NativeActivity loads the APK's stub loader
 * (src/main/jni/game_loader.c) and calls its ANativeActivity_onCreate; the stub asks this Activity for the game
 * library's path through {@link #gameLibraryPath()}, loads it and hands it the same startup call, so the game runs
 * through its own NativeActivity glue as in Upstream's APK. Later, the Dock's Views go on top of it here.
 *
 * It leaves marks of the run (the core's GameRun), from which Home tells afterwards how the game ended. It starts a game
 * only when Play asked for one: when Android makes this Activity again by itself, after it ended the process of a game
 * left in the background, it closes at once, and the Player reads on Home what happened.
 */
public final class GameActivity extends NativeActivity {
    private GameRunFile marks;
    private boolean asked;
    private boolean finished;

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
        super.onDestroy();
        Process.killProcess(Process.myPid());
    }
}
