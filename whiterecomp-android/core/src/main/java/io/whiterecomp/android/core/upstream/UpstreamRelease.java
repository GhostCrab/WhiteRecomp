// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.upstream;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One **Upstream** release asset, pinned by its SHA-256: the asset the App fetches the **Bundle** from (ADR 0001).
 * Each App release pins one that the fork's owner has tested (UpstreamFetch.java downloads it).
 *
 * @param tag Upstream's release tag, e.g. {@code v0.0.43}
 * @param assetName the release asset's file name, e.g. {@code WhiteRecomp-v0.0.43-linux-arm64.tar.gz}
 * @param sha256 the asset's SHA-256, in hex
 */
public record UpstreamRelease(String tag, String assetName, String sha256) {
    /** Upstream's GitHub repository, whose releases carry the launchers. */
    public static final String REPO = "ps4star/WhiteRecomp";

    // (before PINNED: static fields start in order, and building PINNED checks its names against these)
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._+-]+");
    private static final Pattern HEX = Pattern.compile("[0-9a-f]{64}");

    /**
     * The release asset this App release fetches the Bundle from. The smallest asset of Upstream's v0.0.43 whose
     * Bundle carries every part the Build needs (ticket 03's report, in docs/upstream-touchpoints.md).
     */
    public static final UpstreamRelease PINNED = new UpstreamRelease("v0.0.43", "WhiteRecomp-v0.0.43-linux-arm64.tar.gz",
            "24ae59c4b4b66241d6d8d6e215bc3f5250f927b27e0d38275c8c790f092deb08");

    public UpstreamRelease {
        // (both go into a URL and assetName into a file name: plain names, none starting with a dot, so neither
        // can be "." or "..")
        if (!plainName(tag) || !plainName(assetName)) {
            throw new IllegalArgumentException("not a release tag and asset name: " + tag + " " + assetName);
        }
        sha256 = sha256.toLowerCase(Locale.ROOT);
        if (!HEX.matcher(sha256).matches()) {
            throw new IllegalArgumentException("not a SHA-256: " + sha256);
        }
    }

    private static boolean plainName(String s) {
        return NAME.matcher(s).matches() && !s.startsWith(".");
    }

    /** Where GitHub serves the asset (it redirects to its asset host). */
    public String url() {
        return "https://github.com/" + REPO + "/releases/download/" + tag + "/" + assetName;
    }
}
