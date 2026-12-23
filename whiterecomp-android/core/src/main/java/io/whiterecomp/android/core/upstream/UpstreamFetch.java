// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.upstream;

import io.whiterecomp.android.core.fetch.Download;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The core's UpstreamFetch module (spec, "Core modules"): downloads the pinned **Upstream** release asset
 * (Download.java, which refuses any but the pinned bytes), finds the **Bundle** in it (Bundle.java) and unpacks the parts the
 * **Build** needs. Nothing of the Bundle is ever shipped by the fork (ADR 0001): the App fetches it on the device.
 *
 * <p>The PC command (whiterecomp-android/pc/src/main/java/io/whiterecomp/android/pc/UpstreamBundleCommand.java) drives this module against Upstream's real releases.
 */
public final class UpstreamFetch {
    /**
     * The Bundle's parts an Android **Build** uses, as Upstream's launcher unpacks them for a cross-compile
     * (launcher_src/build_game.odin: its source folders, less ffmpeg/ and sdl2/, which an Android Build doesn't use,
     * launcher_src/cross.odin; then the target's cross/ folder). docs/upstream-touchpoints.md has this layout.
     */
    public static final List<String> BUILD_PARTS =
            Collections.unmodifiableList(
                    Arrays.asList("gen/", "runtime/", "include/", "vulkan/", "pgo/", "cross/android_arm64/"));

    private final ReleaseAsset release;
    private final Download download;

    public UpstreamFetch(ReleaseAsset release, Download download) {
        this.release = release;
        this.download = download;
    }

    /** The pinned asset in {@code dir}, as Download.get has it. */
    public Path download(Path dir, Download.Progress progress) throws IOException {
        return download.get(release, dir, progress);
    }

    /**
     * Unpacks the Build's parts ({@link #BUILD_PARTS}) of the asset's Bundle into {@code dir}. A Bundle lacking any
     * of them is refused before anything is written. Over an older Bundle's files, those that the new one no longer has are
     * deleted first, as Upstream's launcher does (bundle_prune in launcher_src/bundle.odin): the Build compiles every translated page it finds.
     *
     * @param workDir where an archive asset is unpacked to be searched (Bundle.open)
     * @return how many files were written
     */
    public static int unpackBuildParts(Path asset, Path workDir, Path dir) throws IOException {
        try (Bundle bundle = Bundle.open(asset, workDir)) {
            List<String> missing = missingBuildParts(bundle);
            if (!missing.isEmpty()) {
                throw new UpstreamException(UpstreamException.Reason.MISSING_BUILD_PARTS,
                        "The Bundle in " + asset + " has nothing under " + String.join(", ", missing));
            }
            bundle.prune(BUILD_PARTS, dir);
            return bundle.unpack(BUILD_PARTS, dir);
        }
    }

    /** The parts of {@link #BUILD_PARTS} the Bundle has no file under. */
    public static List<String> missingBuildParts(Bundle bundle) {
        List<String> missing = new ArrayList<>(BUILD_PARTS);
        for (Bundle.Entry e : bundle.entries()) {
            missing.removeIf(p -> e.isUnder(Collections.singletonList(p)));
        }
        return missing;
    }
}
