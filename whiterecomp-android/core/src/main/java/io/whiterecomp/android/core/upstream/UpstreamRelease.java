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
     * The release asset this App release fetches the Bundle from. The smallest asset of Upstream's v0.0.44 whose
     * Bundle carries every part the Build needs (docs/upstream-touchpoints.md). Upstream replaced that release's files on 2026-12-25 under
     * the same tag: this is the second set, and the first is refused.
     */
    public static final ReleaseAsset PINNED = new ReleaseAsset(REPO, "v0.0.44", "WhiteRecomp-v0.0.44-linux-arm64.tar.gz",
            57_356_170L, "0484cbbd72e15b9758cc599313624b7b8562d245232158c8b5bd7a28e6ebdc4f");

    private UpstreamRelease() {}
}
