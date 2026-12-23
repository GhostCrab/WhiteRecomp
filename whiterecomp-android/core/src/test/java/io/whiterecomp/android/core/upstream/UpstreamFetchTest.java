// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): UpstreamFetch with synthetic release assets: which of their files are unpacked, and what of an older Bundle goes (DownloadTest has the download).
package io.whiterecomp.android.core.upstream;

import static io.whiterecomp.android.core.upstream.SyntheticBundle.file;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.fetch.Download;
import io.whiterecomp.android.core.fetch.FakeGitHub;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpstreamFetchTest {
    @TempDir
    Path tmp;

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

    private int unpack(byte[] asset, Path out) throws Exception {
        return UpstreamFetch.unpackBuildParts(Files.write(tmp.resolve(ASSET), asset), tmp.resolve("work"), out);
    }

    @Test
    void theReleasesAssetIsDownloaded() throws Exception {
        FakeGitHub github = new FakeGitHub();
        byte[] asset = launcher();
        ReleaseAsset release = github.publish("v0.0.43", ASSET, asset);

        Path got = new UpstreamFetch(release, new Download(github, github)).download(tmp, (done, total) -> {});

        assertArrayEquals(asset, Files.readAllBytes(got));
    }

    /** The Bundle of launcher() in a later release: one translated page gone, one turned into a folder, one new. */
    @Test
    void filesOfAnOlderBundleThatTheNewOneLacksAreDeleted() throws Exception {
        Path out = tmp.resolve("bundle");
        unpack(launcher(), out);
        Files.createDirectories(out.resolve("obj"));
        Files.writeString(out.resolve("obj/page_0001.o"), "not the Bundle's");

        unpack(SyntheticBundle.launcher(new SyntheticBundle()
                .block(file("gen/xrc_table.c", "int table2;\n"), file("gen/src/page_0002.c", "int page2;\n"))
                .block(file("runtime/xrc_android.c/part.c", "int android;\n"), file("include/xrc.h", "#pragma once\n"))
                .block(file("vulkan/include/vulkan/vulkan.h", "/* vk */\n"), file("pgo/ff13.profdata", "prof"))
                .block(file("cross/android_arm64/apk/AndroidManifest.xml", "manifest"))
                .bytes()), out);

        TreeSet<String> left = new TreeSet<>();
        for (Path p : Folders.walk(out)) {
            if (Files.isRegularFile(p) || Files.list(p).findAny().isEmpty()) left.add(out.relativize(p).toString().replace('\\', '/'));
        }
        assertEquals(new TreeSet<>(List.of("cross/android_arm64/apk/AndroidManifest.xml", "gen/src/page_0002.c", "gen/xrc_table.c",
                "include/xrc.h", "obj/page_0001.o", "pgo/ff13.profdata", "runtime/xrc_android.c/part.c",
                "vulkan/include/vulkan/vulkan.h")), left);
        assertEquals("int table2;\n", Files.readString(out.resolve("gen/xrc_table.c")));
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
