// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Optional;

/**
 * Where the device-built game library lives in the App's private folder, and whether one is there to start.
 *
 * <p>The game library is the **Build**'s output, Upstream's {@code libmain.so}. It must sit in the App's internal
 * private folder ({@code Context.getFilesDir()}): shared storage, {@code Android/data} included, is mounted without
 * execute rights, so a library there can't be loaded. The Launcher (app/.../LauncherActivity.java) asks this class
 * whether to start the game or show "no game built yet"; the game Activity (app/.../GameActivity.java) hands the
 * path to the stub loader (app/src/main/jni/game_loader.c), which loads it.
 */
public final class GameLibrary {
    /** The App's private folder, as this class needs it; the shell adapts {@code Context.getFilesDir()}. */
    public interface PrivateFolder {
        /** The absolute path of {@code relativePath} inside the folder. */
        String absolutePath(String relativePath);

        /** The size in bytes of the regular file at {@code relativePath}, or -1 when there is none. */
        long fileSize(String relativePath);
    }

    /** The game library's place inside the private folder (Upstream names it {@code libmain.so}). */
    static final String PATH = "game/libmain.so";

    private GameLibrary() {}

    /** The game library's absolute path when there is one to start, else empty ("no game built yet"). */
    public static Optional<String> find(PrivateFolder folder) {
        // (an empty file is what a failed copy or adb push leaves: nothing a loader could start)
        if (folder.fileSize(PATH) <= 0) {
            return Optional.empty();
        }
        return Optional.of(folder.absolutePath(PATH));
    }
}
