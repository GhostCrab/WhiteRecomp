// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): UpstreamFetch driven through a fake HttpPort serving synthetic release assets.
package io.whiterecomp.android.core.upstream;

import static io.whiterecomp.android.core.upstream.SyntheticBundle.file;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpstreamFetchTest {
    @TempDir
    Path tmp;

    /** Serves one asset's bytes at any URL, and records the URLs asked for. */
    static final class FakeHttp implements UpstreamFetch.HttpPort {
        final byte[] body;
        final List<String> asked = new ArrayList<>();

        FakeHttp(byte[] body) {
            this.body = body;
        }

        @Override
        public InputStream open(String url) {
            asked.add(url);
            return new ByteArrayInputStream(body);
        }
    }

    static String sha256(byte[] b) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
    }

    static final String ASSET = "WhiteRecompLauncher_linux_arm64";

    static byte[] launcher() throws Exception {
        return SyntheticBundle.launcher(new SyntheticBundle()
                .block(file("gen/xrc_table.c", "int table;\n"), file("gen/src/page_0001.c", "int page1;\n"))
                .block(file("runtime/xrc_android.c", "int android;\n"), file("include/xrc.h", "#pragma once\n"))
                .block(file("vulkan/include/vulkan/vulkan.h", "/* vk */\n"), file("pgo/ff13.profdata", "prof"))
                .block(file("cross/android_arm64/sysroot/glue/android_native_app_glue.c", "glue"),
                        file("cross/android_arm64/apk/AndroidManifest.xml", "manifest"),
                        file("cross/linux_arm64/sysroot/usr/lib/libc.so", "linux"))
                .block(file("tools/steamhelper.exe", "MZ"), file("ffmpeg/lib/libavcodec.a", "!<arch>"))
                .bytes());
    }

    @Test
    void theAssetIsDownloadedFromItsReleaseAndKeptWhenItsSha256IsThePinnedOne() throws Exception {
        byte[] asset = launcher();
        FakeHttp http = new FakeHttp(asset);
        UpstreamFetch fetch = new UpstreamFetch(new UpstreamRelease("v0.0.43", ASSET, sha256(asset)), http);

        Path got = fetch.download(tmp);

        assertEquals(List.of("https://github.com/ps4star/WhiteRecomp/releases/download/v0.0.43/" + ASSET), http.asked);
        assertEquals(tmp.resolve(ASSET), got);
        assertArrayEquals(asset, Files.readAllBytes(got));
    }

    @Test
    void anAssetWhoseSha256DiffersIsRefusedAndNothingIsKept() throws Exception {
        byte[] asset = launcher();
        byte[] tampered = asset.clone();
        tampered[100] ^= 1;
        UpstreamFetch fetch = new UpstreamFetch(new UpstreamRelease("v0.0.43", ASSET, sha256(asset)), new FakeHttp(tampered));

        UpstreamException e = assertThrows(UpstreamException.class, () -> fetch.download(tmp));

        assertEquals(UpstreamException.Reason.CHECKSUM_MISMATCH, e.reason());
        try (var left = Files.list(tmp)) {
            assertEquals(0, left.count());
        }
    }

    @Test
    void aDownloadCutOffPartWayLeavesNoAssetBehind() throws Exception {
        byte[] asset = launcher();
        UpstreamFetch.HttpPort dropping = url -> new InputStream() {
            int sent;

            @Override
            public int read() throws IOException {
                if (sent == 1000) {
                    throw new IOException("connection reset");
                }
                return asset[sent++] & 0xff;
            }
        };
        UpstreamFetch fetch = new UpstreamFetch(new UpstreamRelease("v0.0.43", ASSET, sha256(asset)), dropping);

        assertThrows(IOException.class, () -> fetch.download(tmp));
        try (var left = Files.list(tmp)) {
            assertEquals(0, left.count());
        }
    }

    @Test
    void anIntactEarlierDownloadIsKeptWithoutDownloadingAgain() throws Exception {
        byte[] asset = launcher();
        Files.write(tmp.resolve(ASSET), asset);
        FakeHttp http = new FakeHttp(asset);
        UpstreamFetch fetch = new UpstreamFetch(new UpstreamRelease("v0.0.43", ASSET, sha256(asset)), http);

        assertEquals(tmp.resolve(ASSET), fetch.download(tmp));
        assertEquals(List.of(), http.asked);
    }

    @Test
    void aDamagedEarlierDownloadIsReplaced() throws Exception {
        byte[] asset = launcher();
        Files.write(tmp.resolve(ASSET), new byte[] {1, 2, 3});
        FakeHttp http = new FakeHttp(asset);
        UpstreamFetch fetch = new UpstreamFetch(new UpstreamRelease("v0.0.43", ASSET, sha256(asset)), http);

        assertArrayEquals(asset, Files.readAllBytes(fetch.download(tmp)));
        assertEquals(1, http.asked.size());
    }

    @Test
    void onlyThePartsTheBuildNeedsAreUnpacked() throws Exception {
        Path asset = tmp.resolve(ASSET);
        Files.write(asset, launcher());
        Path out = tmp.resolve("bundle");

        assertEquals(8, UpstreamFetch.unpackBuildParts(asset, tmp.resolve("work"), out));

        for (String p : List.of("gen/xrc_table.c", "gen/src/page_0001.c", "runtime/xrc_android.c", "include/xrc.h",
                "vulkan/include/vulkan/vulkan.h", "pgo/ff13.profdata",
                "cross/android_arm64/sysroot/glue/android_native_app_glue.c",
                "cross/android_arm64/apk/AndroidManifest.xml")) {
            assertTrue(Files.isRegularFile(out.resolve(p)), p);
        }
        for (String p : List.of("cross/linux_arm64", "tools", "ffmpeg")) {
            assertFalse(Files.exists(out.resolve(p)), p);
        }
    }

    @Test
    void aBundleWithoutTheAndroidCrossFilesIsRefusedBeforeAnythingIsUnpacked() throws Exception {
        Path asset = tmp.resolve(ASSET);
        Files.write(asset, SyntheticBundle.launcher(new SyntheticBundle()
                .block(file("gen/xrc_table.c", "int table;\n"), file("runtime/xrc_android.c", "int android;\n"))
                .block(file("include/xrc.h", "#pragma once\n"), file("vulkan/include/vulkan/vulkan.h", "/* vk */\n"),
                        file("pgo/ff13.profdata", "prof"))
                .bytes()));
        Path out = tmp.resolve("bundle");

        UpstreamException e = assertThrows(UpstreamException.class,
                () -> UpstreamFetch.unpackBuildParts(asset, tmp.resolve("work"), out));

        assertEquals(UpstreamException.Reason.MISSING_BUILD_PARTS, e.reason());
        assertTrue(e.getMessage().contains("cross/android_arm64/"), e.getMessage());
        assertFalse(Files.exists(out));
    }
}
