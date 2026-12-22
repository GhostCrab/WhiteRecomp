// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the Bundle found in synthetic release assets, listed and unpacked.
package io.whiterecomp.android.core.upstream;

import static io.whiterecomp.android.core.upstream.SyntheticBundle.file;
import static io.whiterecomp.android.core.upstream.SyntheticBundle.program;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BundleTest {
    @TempDir
    Path tmp;

    static SyntheticBundle twoBlocks() {
        return new SyntheticBundle()
                .block(file("gen/src/page_0001.c", "int page1;\n"), file("gen/xrc_table.c", "int table;\n"))
                .block(file("runtime/xrc_android.c", "int android;\n"), program("tools/helper", "#!/bin/sh\n"));
    }

    Path write(String name, byte[] bytes) throws Exception {
        Path p = tmp.resolve(name);
        Files.write(p, bytes);
        return p;
    }

    @Test
    void theBundleInsideALauncherIsListedWithEachFilesSizeAndMode() throws Exception {
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(twoBlocks().bytes()));
        try (Bundle bundle = Bundle.open(asset, tmp)) {
            assertEquals(
                    List.of(
                            new Bundle.Entry("gen/src/page_0001.c", 11, false),
                            new Bundle.Entry("gen/xrc_table.c", 11, false),
                            new Bundle.Entry("runtime/xrc_android.c", 13, false),
                            new Bundle.Entry("tools/helper", 10, true)),
                    bundle.entries());
        }
    }

    @Test
    void theBundlesSizeIsTheBytesItTakesInTheLauncher() throws Exception {
        byte[] bundle = twoBlocks().bytes();
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(bundle));
        try (Bundle b = Bundle.open(asset, tmp)) {
            assertEquals(bundle.length, b.size());
        }
    }

    @Test
    void unpackingWritesOnlyTheFilesUnderTheChosenPrefixesAtTheirPaths() throws Exception {
        SyntheticBundle synthetic = twoBlocks();
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(synthetic.bytes()));
        Path out = tmp.resolve("out");
        try (Bundle bundle = Bundle.open(asset, tmp)) {
            assertEquals(3, bundle.unpack(List.of("gen/", "tools/"), out));
        }
        assertArrayEquals("int page1;\n".getBytes(UTF_8), Files.readAllBytes(out.resolve("gen/src/page_0001.c")));
        assertArrayEquals("int table;\n".getBytes(UTF_8), Files.readAllBytes(out.resolve("gen/xrc_table.c")));
        assertArrayEquals("#!/bin/sh\n".getBytes(UTF_8), Files.readAllBytes(out.resolve("tools/helper")));
        assertFalse(Files.exists(out.resolve("runtime")));
    }

    @Test
    void unpackingAgainRewritesOnlyTheFilesThatDiffer() throws Exception {
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(twoBlocks().bytes()));
        Path out = tmp.resolve("out");
        FileTime old = FileTime.fromMillis(1_000_000_000_000L);
        try (Bundle bundle = Bundle.open(asset, tmp)) {
            bundle.unpack(List.of("gen/"), out);
            Files.setLastModifiedTime(out.resolve("gen/src/page_0001.c"), old);
            Files.setLastModifiedTime(out.resolve("gen/xrc_table.c"), old);
            Files.writeString(out.resolve("gen/xrc_table.c"), "edited\n");

            assertEquals(1, bundle.unpack(List.of("gen/"), out));
        }
        assertEquals(old, Files.getLastModifiedTime(out.resolve("gen/src/page_0001.c")));
        assertEquals("int table;\n", Files.readString(out.resolve("gen/xrc_table.c")));
    }

    @Test
    void theBundleIsFoundInALauncherInsideATarGz() throws Exception {
        SyntheticBundle synthetic = twoBlocks();
        byte[] launcher = SyntheticBundle.launcher(synthetic.bytes());
        Path asset = write("WhiteRecomp-v0.0.43-linux-x64.tar.gz", SyntheticBundle.tarGz("WhiteRecompLauncher_linux", launcher));
        assertUnpacksWhole(synthetic, asset);
    }

    @Test
    void theBundleIsFoundInALauncherInsideAZip() throws Exception {
        SyntheticBundle synthetic = twoBlocks();
        byte[] launcher = SyntheticBundle.launcher(synthetic.bytes());
        Path asset = write("WhiteRecomp-v0.0.43-windows-x64.zip", SyntheticBundle.zip("WhiteRecompLauncher_windows.exe", launcher));
        assertUnpacksWhole(synthetic, asset);
    }

    void assertUnpacksWhole(SyntheticBundle synthetic, Path asset) throws Exception {
        Path out = tmp.resolve("out");
        try (Bundle bundle = Bundle.open(asset, tmp.resolve("work"))) {
            assertEquals(synthetic.files().size(), bundle.unpack(List.of(""), out));
        }
        for (Map.Entry<String, byte[]> f : synthetic.files().entrySet()) {
            assertArrayEquals(f.getValue(), Files.readAllBytes(out.resolve(f.getKey())), f.getKey());
        }
    }

    @Test
    void aProgramIsUnpackedRunnableWhereTheFileSystemKeepsModes() throws Exception {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "no file modes here");
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(twoBlocks().bytes()));
        Path out = tmp.resolve("out");
        try (Bundle bundle = Bundle.open(asset, tmp)) {
            bundle.unpack(List.of("gen/", "tools/"), out);
            assertTrue(Files.isExecutable(out.resolve("tools/helper")));
            assertFalse(Files.isExecutable(out.resolve("gen/xrc_table.c")));

            // (a program whose mode was lost gets it back, though its bytes are the same and it isn't rewritten)
            Files.setPosixFilePermissions(out.resolve("tools/helper"), PosixFilePermissions.fromString("rw-r--r--"));
            assertEquals(0, bundle.unpack(List.of("tools/"), out));
        }
        assertTrue(Files.isExecutable(out.resolve("tools/helper")));
    }

    @Test
    void aStrayMagicBeforeTheBundleIsSkipped() throws Exception {
        SyntheticBundle synthetic = twoBlocks();
        ByteArrayOutputStream launcher = new ByteArrayOutputStream();
        launcher.write("...FFBUNDL2 is the magic the reader compares...".getBytes(UTF_8));
        launcher.write(SyntheticBundle.launcher(synthetic.bytes()));
        Path asset = write("WhiteRecompLauncher_linux", launcher.toByteArray());
        assertUnpacksWhole(synthetic, asset);
    }

    @Test
    void anAssetWithNoBundleIsRefused() throws Exception {
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.filler(10_000, 3));
        assertRefused(UpstreamException.Reason.NO_BUNDLE, asset);
    }

    @Test
    void aBundleCutShortIsRefused() throws Exception {
        byte[] bundle = twoBlocks().bytes();
        Path asset = write("WhiteRecompLauncher_linux", Arrays.copyOf(bundle, bundle.length - 10));
        assertRefused(UpstreamException.Reason.CORRUPT_BUNDLE, asset);
    }

    @Test
    void aFileReachingPastTheEndOfItsBlockIsRefused() throws Exception {
        byte[] bundle = new SyntheticBundle().block(file("gen/xrc_table.c", "int table;\n")).bytes();
        // (the one file's size field: after the header, one block and the path "gen/xrc_table.c", flags, block, offset)
        int sizeField = 16 + 24 + 2 + "gen/xrc_table.c".length() + 4 + 4 + 8;
        ByteBuffer.wrap(bundle).order(ByteOrder.LITTLE_ENDIAN).putLong(sizeField, 12);
        assertRefused(UpstreamException.Reason.CORRUPT_BUNDLE, write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(bundle)));
    }

    @Test
    void aPathLeavingTheUnpackFolderIsRefused() throws Exception {
        for (String path : List.of("../evil.c", "gen/../../evil.c", "/etc/evil.c", "gen\\evil.c", "gen//evil.c")) {
            byte[] bundle = new SyntheticBundle().block(file(path, "int evil;\n")).bytes();
            assertRefused(UpstreamException.Reason.CORRUPT_BUNDLE, write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(bundle)));
        }
    }

    @Test
    void aBlockThatDoesNotDecodeIsRefusedWhenUnpacked() throws Exception {
        byte[] bundle = twoBlocks().bytes();
        // (the first block's .lzma properties byte, at its offset in the block table: 9 * 5 * 5 and up is invalid)
        long firstBlock = ByteBuffer.wrap(bundle).order(ByteOrder.LITTLE_ENDIAN).getLong(16 + 16);
        bundle[(int) firstBlock] = (byte) 0xff;
        Path asset = write("WhiteRecompLauncher_linux", SyntheticBundle.launcher(bundle));
        try (Bundle b = Bundle.open(asset, tmp)) {
            UpstreamException e = assertThrows(UpstreamException.class, () -> b.unpack(List.of("gen/"), tmp.resolve("out")));
            assertEquals(UpstreamException.Reason.CORRUPT_BUNDLE, e.reason());
        }
    }

    void assertRefused(UpstreamException.Reason reason, Path asset) {
        UpstreamException e = assertThrows(UpstreamException.class, () -> Bundle.open(asset, tmp).close());
        assertEquals(reason, e.reason(), e.getMessage());
    }
}
