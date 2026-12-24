// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Optional;

/**
 * Where the device-built game library lives in the App's private folder, and whether one is there to start.
 *
 * <p>The game library is the **Build**'s output, Upstream's {@code libmain.so}. It must sit in the App's internal
 * private folder ({@code Context.getFilesDir()}): shared storage, {@code Android/data} included, is mounted without
 * execute rights, so a library there can't be loaded. Home (Home.java) asks this class
 * whether the game can be played or has to be Built; the game Activity (app/.../GameActivity.java) hands the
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
    public static final String PATH = "game/libmain.so";

    /** The hook's entry (game-hooks/prepare.c), which a game library Built before it lacks. */
    private static final byte[] PREPARES = "whiterecomp_prepare_start".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

    private GameLibrary() {}

    /**
     * Whether the library can compile shaders without the game being played: it names the hook's entry among what it exports. An older one would
     * simply play, so it is never started for that. Read as a stream: the library is large.
     */
    public static boolean prepares(java.nio.file.Path library) throws java.io.IOException {
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(library)) {
            byte[] part = new byte[65536];
            int matched = 0;
            for (int n; (n = in.read(part)) >= 0;) {
                for (int i = 0; i < n; i++) {
                    if (part[i] != PREPARES[matched]) matched = 0; // (no start of the name lies inside it: it has no second "whi")
                    if (part[i] == PREPARES[matched] && ++matched == PREPARES.length) return true;
                }
            }
        }
        return false;
    }

    /** The game library's absolute path when there is one to start, else empty ("no game built yet"). */
    public static Optional<String> find(PrivateFolder folder) {
        // (an empty file is what a failed copy or adb push leaves: nothing a loader could start)
        if (folder.fileSize(PATH) <= 0) {
            return Optional.empty();
        }
        return Optional.of(folder.absolutePath(PATH));
    }
}
