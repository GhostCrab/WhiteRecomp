// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.NativeActivity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;
import android.view.WindowManager;
import io.whiterecomp.android.core.GameLibrary;
import java.io.File;

/**
 * The game's library in the mode that compiles shaders (game-hooks/prepare.c), in a process of its own, ":shaders", and a task of its own. It
 * has the graphics the library starts and nothing else: no Dock, no Companion, no Metrics display, no marks of a game and no look at the Saves.
 * As soon as the library compiles, it puts itself behind the Launcher, whose page says how far it is.
 *
 * <p>Never a game: the library is given to the stub loader only with a request for the mode waiting, and only when it has the hook for it.
 */
public final class ShaderGameActivity extends NativeActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean compiles; // (the stub loader was given the library)

    @Override
    protected void onCreate(Bundle saved) {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onCreate(saved); // (runs the stub loader, and through it the library's startup)
        if (compiles) handler.postDelayed(this::behindWhenCompiling, 200);
        else finishAndRemoveTask(); // (Android brought it back after its end, or there is nothing to load)
    }

    private void behindWhenCompiling() {
        String status = DeviceStorage.text(new File(ShaderFiles.folder(this), "status.txt"));
        if (status.startsWith("state=compiling")) moveTaskToBack(true);
        else handler.postDelayed(this::behindWhenCompiling, 200);
    }

    /** Called from native code by the stub loader, by name and signature, as GameActivity's. */
    String gameLibraryPath() {
        compiles = ShaderFiles.request(this).isFile() && ShaderFiles.libraryPrepares(this);
        return compiles ? GameLibrary.find(new AppFolder(getFilesDir())).orElse(null) : null;
    }

    /** As above. */
    void gameLibraryFailed(String reason) {
        compiles = false;
        Log.w(LauncherActivity.TAG, "shaders: the game library can't be loaded: " + reason);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
        Process.killProcess(Process.myPid()); // (the library stays loaded: the next time needs a fresh process)
    }
}
