// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KeptLogTest {
    @TempDir Path folder;

    @Test
    void theGamesLogIsBackAfterAPreparingAlsoOneCutShort() throws IOException {
        Path log = folder.resolve("ff13.log");
        Files.writeString(log, "the game");
        KeptLog.keep(folder);
        Files.writeString(log, "compiling");
        assertEquals("the game", Files.readString(KeptLog.gameLog(folder))); // (what Home and a shared log read meanwhile)
        KeptLog.keep(folder); // (the App was ended, and begins again)
        KeptLog.restore(folder);
        assertEquals("the game", Files.readString(log));
        KeptLog.restore(folder);
        assertEquals("the game", Files.readString(log));
    }

    @Test
    void withNoLogBeforeThereIsNoneAfter() throws IOException {
        KeptLog.keep(folder);
        Files.writeString(folder.resolve("ff13.log"), "compiling");
        KeptLog.restore(folder);
        assertFalse(Files.exists(folder.resolve("ff13.log")));
    }

    @Test
    void anOldLibraryIsToldFromOneThatCanCompile() throws IOException {
        Path library = folder.resolve("libmain.so");
        String pinned = io.whiterecomp.android.core.upstream.UpstreamRelease.PINNED.tag();
        byte[] filler = new byte[70_000];
        Files.write(library, filler);
        assertFalse(GameLibrary.prepares(library, pinned));
        byte[] older = "MESA_SHADER_CACHE_DISABLE".getBytes(); // (a hook that didn't look for the release)
        System.arraycopy(older, 0, filler, 100, older.length);
        Files.write(library, filler);
        assertFalse(GameLibrary.prepares(library, pinned));
        byte[] words = "sshaders: not the pinned release".getBytes();
        System.arraycopy(words, 0, filler, 65_530, words.length); // (across the parts it is read in)
        Files.write(library, filler);
        assertTrue(GameLibrary.prepares(library, pinned));
    }
}
