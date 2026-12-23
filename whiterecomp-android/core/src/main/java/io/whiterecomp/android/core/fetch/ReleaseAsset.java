// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One asset of a GitHub release, pinned by its size and SHA-256. Each App release pins two: **Upstream**'s, which the
 * **Bundle** is in (UpstreamRelease.java, ADR 0001), and the **Toolchain kit** (ToolchainKitFetch.java, ADR 0003).
 * Download.java fetches them.
 *
 * @param repo the GitHub repository, as {@code owner/name}
 * @param tag the release's tag, e.g. {@code v0.0.43}
 * @param assetName the asset's file name, e.g. {@code WhiteRecomp-v0.0.43-linux-arm64.tar.gz}
 * @param size its bytes
 * @param sha256 its SHA-256, in hex
 */
public record ReleaseAsset(String repo, String tag, String assetName, long size, String sha256) {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._+-]+");
    private static final Pattern HEX = Pattern.compile("[0-9a-f]{64}");

    public ReleaseAsset {
        // (both go into a URL and assetName into a file name: plain names, none starting with a dot, so neither
        // can be "." or "..")
        if (!plainName(tag) || !plainName(assetName)) {
            throw new IllegalArgumentException("not a release tag and asset name: " + tag + " " + assetName);
        }
        if (size <= 0) {
            throw new IllegalArgumentException("not an asset's size: " + size);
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
        return "https://github.com/" + repo + "/releases/download/" + tag + "/" + assetName;
    }
}
