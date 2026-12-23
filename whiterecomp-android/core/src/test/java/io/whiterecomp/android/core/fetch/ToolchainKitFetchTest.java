// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the Toolchain kit downloaded over a fake server and unpacked, its programs runnable.
package io.whiterecomp.android.core.fetch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class ToolchainKitFetchTest {
    @TempDir
    Path tmp;

    /** The same time in every zip: by the clock, two zips of the same files could differ, and so did their SHA-256 now and then. */
    public static ZipEntry entry(String name) {
        ZipEntry entry = new ZipEntry(name);
        entry.setTimeLocal(LocalDateTime.of(2026, 1, 1, 0, 0));
        return entry;
    }

    /**
     * A zip of these names, each file holding its own name. A name ending in "/" is a folder. Written as the kit's is: no
     * folder round it all, and an entry for each folder in it.
     */
    public static byte[] zip(String... names) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (String name : names) {
                z.putNextEntry(entry(name));
                if (!name.endsWith("/")) z.write(name.getBytes(StandardCharsets.UTF_8));
            }
        }
        return out.toByteArray();
    }

    public static byte[] kit() throws IOException {
        return zip("KIT.txt", "LICENSE.TXT", "bin/", "bin/clang", "bin/ld.lld", "lib/", "lib/clang/", "lib/clang/21/", "lib/clang/21/include/",
                "lib/clang/21/include/stddef.h");
    }

    private Path write(byte[] zip) throws IOException {
        return Files.write(tmp.resolve("kit.zip"), zip);
    }

    @Test
    void theKitIsDownloadedAndUnpacked() throws Exception {
        FakeGitHub github = new FakeGitHub();
        ReleaseAsset asset = github.publish("toolchain-kit-v9", "kit.zip", kit());
        Path kit = tmp.resolve("kit");
        Path zip = new ToolchainKitFetch(asset, new Download(github, github)).download(tmp, (done, total) -> {});
        ToolchainKitFetch.unpack(zip, kit);
        assertEquals("bin/clang", Files.readString(kit.resolve("bin/clang")));
        assertEquals("lib/clang/21/include/stddef.h", Files.readString(kit.resolve("lib/clang/21/include/stddef.h")));
    }

    @Test
    void itsProgramsAreRunnableWhereTheFileSystemKeepsModes() throws Exception {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "no file modes here");
        Path kit = tmp.resolve("kit");
        ToolchainKitFetch.unpack(write(kit()), kit);
        assertTrue(Files.isExecutable(kit.resolve("bin/clang")));
        assertTrue(Files.isExecutable(kit.resolve("bin/ld.lld")));
        assertFalse(Files.isExecutable(kit.resolve("KIT.txt")));
    }

    @Test
    void nothingOfAnOlderKitStays() throws Exception {
        Path kit = tmp.resolve("kit");
        ToolchainKitFetch.unpack(write(zip("bin/clang", "bin/ld.lld", "lib/clang/20/include/stddef.h")), kit);
        ToolchainKitFetch.unpack(write(kit()), kit);
        assertFalse(Files.exists(kit.resolve("lib/clang/20")));
        assertTrue(Files.exists(kit.resolve("lib/clang/21/include/stddef.h")));
    }

    @Test
    void aZipWithoutBothProgramsIsNoKit() throws Exception {
        FetchException e = assertThrows(FetchException.class,
                () -> ToolchainKitFetch.unpack(write(zip("KIT.txt", "bin/clang")), tmp.resolve("kit")));
        assertEquals(FetchException.Reason.BAD_KIT, e.reason());
        assertTrue(e.getMessage().contains("bin/ld.lld"), e.getMessage());
    }

    @Test
    void aNameThatLeavesTheKitsFolderIsRefused() throws Exception {
        byte[] zip = zip("bin/clang", "bin/ld.lld", "../evil");
        FetchException e = assertThrows(FetchException.class, () -> ToolchainKitFetch.unpack(write(zip), tmp.resolve("kit")));
        assertEquals(FetchException.Reason.BAD_KIT, e.reason());
        assertFalse(Files.exists(tmp.resolve("evil")));
    }

    @Test
    void aFileThatIsNoZipIsNoKit() throws Exception {
        FetchException e = assertThrows(FetchException.class, () -> ToolchainKitFetch.unpack(write(new byte[1000]), tmp.resolve("kit")));
        assertEquals(FetchException.Reason.BAD_KIT, e.reason());
    }
}
