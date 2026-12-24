// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The last game's log, kept from the compiling of shaders: the Runtime starts {@code ff13.log} over each time it starts, also when it only
 * compiles (game-hooks/prepare.c). Moved aside before, put back after, with its own time, so that Home and the shared log (LastGame.java,
 * LogReport.java) don't take a preparing for a game.
 */
public final class KeptLog {
    private static final String KEPT = ".game";

    private KeptLog() {}

    /** Where the last game's log is now: aside while shaders are compiled, else in its place. */
    public static Path gameLog(Path folder) {
        Path kept = folder.resolve(LogReport.GAME_LOG + KEPT);
        return Files.exists(kept) ? kept : folder.resolve(LogReport.GAME_LOG);
    }

    /** Before the game's library starts to compile. What is kept already is the game's: a second keeping would replace it with a preparing's log. */
    public static void keep(Path folder) throws IOException {
        Path log = folder.resolve(LogReport.GAME_LOG);
        Path kept = folder.resolve(LogReport.GAME_LOG + KEPT);
        if (Files.exists(kept)) return;
        if (Files.exists(log)) Files.move(log, kept, StandardCopyOption.ATOMIC_MOVE);
        else Files.createFile(kept); // (no log before, and none after)
    }

    /** Once no process compiles any more: the game's log is back. Nothing to do when none is kept. */
    public static void restore(Path folder) throws IOException {
        Path log = folder.resolve(LogReport.GAME_LOG);
        Path kept = folder.resolve(LogReport.GAME_LOG + KEPT);
        if (!Files.exists(kept)) return;
        if (Files.size(kept) == 0) {
            Files.deleteIfExists(log);
            Files.delete(kept);
        } else {
            Files.move(kept, log, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
