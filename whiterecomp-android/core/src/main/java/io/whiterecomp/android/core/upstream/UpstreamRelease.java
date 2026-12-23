// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.upstream;

import io.whiterecomp.android.core.fetch.ReleaseAsset;

/**
 * The **Upstream** release asset the App fetches the **Bundle** from (ADR 0001; UpstreamFetch.java downloads it). Each App
 * release pins one that the fork's owner has tested.
 */
public final class UpstreamRelease {
    /** Upstream's GitHub repository, whose releases carry the launchers. */
    public static final String REPO = "ps4star/WhiteRecomp";

    /**
     * The release asset this App release fetches the Bundle from. The smallest asset of Upstream's v0.0.43 whose
     * Bundle carries every part the Build needs (ticket 03's report, in docs/upstream-touchpoints.md).
     */
    public static final ReleaseAsset PINNED = new ReleaseAsset(REPO, "v0.0.43", "WhiteRecomp-v0.0.43-linux-arm64.tar.gz",
            56_654_107L, "24ae59c4b4b66241d6d8d6e215bc3f5250f927b27e0d38275c8c790f092deb08");

    private UpstreamRelease() {}
}
