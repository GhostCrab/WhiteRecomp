// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** A small copy of what a Build finds in files/build: the paths of v0.0.43's Bundle, the kit's programs and two hooks. */
final class BuildFolder {
    private BuildFolder() {}

    static void fill(Path folder) throws IOException {
        for (String file : new String[] {
                "bundle/gen/src/page_0001.c", "bundle/gen/src/page_0002.c", "bundle/gen/src/page_1001e.c", "bundle/gen/src/xrc_main.c",
                "bundle/gen/src/overrides/ovr_game.c", "bundle/gen/match/m1.c", "bundle/gen/xrc_table.c",
                "bundle/include/xrc.h", "bundle/runtime/xrc_rt.c", "bundle/runtime/xrc_rt.h", "bundle/runtime/xrc_android.c", "bundle/runtime/xrc_alloc.h",
                "bundle/pgo/ff13.profdata", "bundle/cross/android_arm64/sysroot/glue/android_native_app_glue.c",
                "bundle/cross/android_arm64/turnip/libvulkan_freedreno.so", "kit/bin/clang", "kit/bin/ld.lld", "hooks/dock.c", "hooks/turnip_assets.c"}) {
            Path p = folder.resolve(file);
            Files.createDirectories(p.getParent());
            Files.write(p, ("// " + file + "\n").getBytes(StandardCharsets.UTF_8));
        }
    }
}
