// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.NativeActivity;
import io.whiterecomp.android.core.GameLibrary;

/**
 * The game, in the ":game" process (AndroidManifest.xml). NativeActivity loads the APK's stub loader
 * (src/main/jni/game_loader.c) and calls its ANativeActivity_onCreate; the stub asks this Activity for the game
 * library's path through {@link #gameLibraryPath()}, loads it and hands it the same startup call, so the game runs
 * through its own NativeActivity glue as in Upstream's APK. Later, the Dock's Views go on top of it here.
 */
public final class GameActivity extends NativeActivity {
    /**
     * The game library to start, or null when there is none ("no game built yet"). Called from native code by the
     * stub loader, by name and signature: keep both in step with game_loader.c.
     */
    String gameLibraryPath() {
        return GameLibrary.find(new AppFolder(getFilesDir())).orElse(null);
    }
}
