// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): GameLibrary driven through a fake private folder.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
