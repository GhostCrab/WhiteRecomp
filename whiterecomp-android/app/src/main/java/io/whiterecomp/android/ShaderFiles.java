// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.KeptLog;
import io.whiterecomp.android.core.ShaderList;
import io.whiterecomp.android.core.ShaderNeeds;
import io.whiterecomp.android.core.ShaderPack;
import java.io.File;
import java.io.IOException;
import java.util.List;

/** Where the preparing of shaders has its files, what it goes by, and whether the game library can do it. */
final class ShaderFiles {
    /** The driver's cache, in the App's folder on shared storage, as the Runtime names it by itself. */
    static final String CACHE = "vk_pipelines.bin";
    /** The request's name in the App's private folder (game-hooks/prepare.c). */
    static final String REQUEST = "shader-prepare.txt";

    private static String looked = ""; // (the library last looked at: path, size and time)
    private static boolean lookedCan;

    private ShaderFiles() {}

    static File folder(Context c) {
        return new File(c.getFilesDir(), ShaderPack.FOLDER);
    }

    static File request(Context c) {
        return new File(c.getFilesDir(), REQUEST);
    }

    /** The App's folder on shared storage, or null while it can't be reached. */
    static File shared(Context c) {
        return c.getExternalFilesDir(null);
    }

    /** The driver the game is set to, with its version as far as the App can know it: Turnip comes with the Build, the other with Android. */
    static String driver(Context c, String setting) {
        return setting + "@" + (setting.equals("turnip") ? new AppFolder(c.getFilesDir()).lastBuild().map(b -> b.upstreamTag()).orElse("?")
                : android.os.Build.FINGERPRINT);
    }

    /** What the options need of what is known so far. */
    static List<ShaderList.Combination> needed(Context c, String antiAliasing) throws IOException {
        Shaders.placeStarter(c);
        return ShaderNeeds.of(antiAliasing, Shaders.list(c, ShaderList.STARTER), Shaders.list(c, ShaderList.OWN));
    }

    /** Whether the Built game library can compile without playing; false with none. Looked at once for each library. */
    static synchronized boolean libraryPrepares(Context c) {
        String path = GameLibrary.find(new AppFolder(c.getFilesDir())).orElse(null);
        if (path == null) return false;
        File library = new File(path);
        String now = path + " " + library.length() + " " + library.lastModified();
        if (!now.equals(looked)) {
            try {
                lookedCan = GameLibrary.prepares(library.toPath());
                looked = now;
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the game library can't be read", e);
                return false;
            }
        }
        return lookedCan;
    }

    /** The game's log back in its place (KeptLog), once no process compiles any more. */
    static void restoreLog(Context c) {
        File shared = shared(c);
        if (shared == null || ShaderProcess.running(c)) return;
        try {
            KeptLog.restore(shared.toPath());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's log can't be put back", e);
        }
    }
}
