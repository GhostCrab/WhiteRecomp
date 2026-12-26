// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the two pinned release assets and the names one may have.
package io.whiterecomp.android.core.fetch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.whiterecomp.android.core.upstream.UpstreamRelease;
import org.junit.jupiter.api.Test;

class ReleaseAssetTest {
    static final String SHA = "0484cbbd72e15b9758cc599313624b7b8562d245232158c8b5bd7a28e6ebdc4f";

    private static ReleaseAsset asset(String tag, String name, long size, String sha256) {
        return new ReleaseAsset("ps4star/WhiteRecomp", tag, name, size, sha256);
    }

    @Test
    void theBundleComesFromUpstreamsGitHubReleases() {
        assertEquals(
                "https://github.com/ps4star/WhiteRecomp/releases/download/v0.0.44/WhiteRecomp-v0.0.44-linux-arm64.tar.gz",
                UpstreamRelease.PINNED.url());
        assertEquals(SHA, UpstreamRelease.PINNED.sha256());
        assertEquals(57_356_170L, UpstreamRelease.PINNED.size());
    }

    /** The published release, as ticket 02 recorded it. */
    @Test
    void theToolchainKitComesFromTheForksGitHubReleases() {
        assertEquals(
                "https://github.com/GhostCrab/WhiteRecomp/releases/download/toolchain-kit-v0/toolchain-kit-llvm21.1.8-android-arm64.zip",
                ToolchainKitFetch.PINNED.url());
        assertEquals("567ee4a149106abd7c698398d3a8f0aec64ad9c5fc814fa8b8598a39dcd9292a", ToolchainKitFetch.PINNED.sha256());
        assertEquals(54_824_512L, ToolchainKitFetch.PINNED.size());
    }

    @Test
    void aSha256InCapitalsIsTheSameSha256() {
        assertEquals(SHA, asset("v0.0.43", "a.tar.gz", 1, SHA.toUpperCase()).sha256());
    }

    @Test
    void anAssetNameThatIsNotAPlainFileNameIsRefused() {
        for (String name : new String[] {"../a", "a/b", "..", "a b", ""}) {
            assertThrows(IllegalArgumentException.class, () -> asset("v0.0.43", name, 1, SHA), name);
        }
    }

    @Test
    void aTagThatIsNotAPlainNameIsRefused() {
        for (String tag : new String[] {"..", ".", "v1/../v2", ""}) {
            assertThrows(IllegalArgumentException.class, () -> asset(tag, "a.tar.gz", 1, SHA), tag);
        }
    }

    @Test
    void aSizeOrSha256ThatIsNotOneIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> asset("v0.0.43", "a", 0, SHA));
        assertThrows(IllegalArgumentException.class, () -> asset("v0.0.43", "a", 1, "abc"));
    }
}
