// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): GameLibrary driven through a fake private folder.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GameLibraryTest {
    /** An in-memory private folder at /data/user/0/io.whiterecomp.android/files, holding regular files by size. */
    static final class FakeFolder implements GameLibrary.PrivateFolder {
        final Map<String, Long> files = new HashMap<>();

        @Override
        public String absolutePath(String relativePath) {
            return "/data/user/0/io.whiterecomp.android/files/" + relativePath;
        }

        @Override
        public long fileSize(String relativePath) {
            return files.getOrDefault(relativePath, -1L);
        }
    }

    @org.junit.jupiter.api.io.TempDir java.nio.file.Path scratch;

    @Test
    void onlyABuildOfThePinnedReleaseCanPrepare() throws Exception {
        java.nio.file.Path library = scratch.resolve("libmain.so");
        java.nio.file.Files.writeString(library, "...shaders: not the pinned release...");
        String pinned = io.whiterecomp.android.core.upstream.UpstreamRelease.PINNED.tag();
        assertTrue(GameLibrary.prepares(library, pinned));
        assertFalse(GameLibrary.prepares(library, "v0.0.0"));
        assertFalse(GameLibrary.prepares(library, ""));
        java.nio.file.Files.writeString(library, "...MESA_SHADER_CACHE_DISABLE..."); // (a hook that didn't look for the release)
        assertFalse(GameLibrary.prepares(library, pinned));
    }

    @Test
    void onlyABuildWithTheHookMakesCutscenesSmaller() throws Exception {
        java.nio.file.Path library = scratch.resolve("libmain.so");
        String pinned = io.whiterecomp.android.core.upstream.UpstreamRelease.PINNED.tag();
        java.nio.file.Files.writeString(library, "...shaders: not the pinned release...");
        assertFalse(GameLibrary.makesSmaller(library, pinned));
        java.nio.file.Files.writeString(library, "...shaders: not the pinned release\0not the pinned release's decoder\0...");
        assertTrue(GameLibrary.makesSmaller(library, pinned));
        assertFalse(GameLibrary.makesSmaller(library, "v0.0.0"));
    }

    @Test
    void noGameLibraryMeansNothingToStart() {
        assertEquals(Optional.empty(), GameLibrary.find(new FakeFolder()));
    }

    @Test
    void aGameLibraryInThePrivateFolderIsStartedFromItsAbsolutePath() {
        FakeFolder folder = new FakeFolder();
        folder.files.put("game/libmain.so", 6_000_000L);
        assertEquals(Optional.of("/data/user/0/io.whiterecomp.android/files/game/libmain.so"), GameLibrary.find(folder));
    }

    @Test
    void anEmptyFileLeftByAFailedCopyIsNoGame() {
        FakeFolder folder = new FakeFolder();
        folder.files.put("game/libmain.so", 0L);
        assertEquals(Optional.empty(), GameLibrary.find(folder));
    }
}
