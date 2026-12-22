// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the pinned Upstream release and the names a release may have.
package io.whiterecomp.android.core.upstream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class UpstreamReleaseTest {
    static final String SHA = "24ae59c4b4b66241d6d8d6e215bc3f5250f927b27e0d38275c8c790f092deb08";

    @Test
    void thePinnedReleaseIsDownloadedFromUpstreamsGitHubReleases() {
        assertEquals(
                "https://github.com/ps4star/WhiteRecomp/releases/download/v0.0.43/WhiteRecomp-v0.0.43-linux-arm64.tar.gz",
                UpstreamRelease.PINNED.url());
        assertEquals(SHA, UpstreamRelease.PINNED.sha256());
    }

    @Test
    void aSha256InCapitalsIsTheSameSha256() {
        assertEquals(SHA, new UpstreamRelease("v0.0.43", "a.tar.gz", SHA.toUpperCase()).sha256());
    }

    @Test
    void anAssetNameThatIsNotAPlainFileNameIsRefused() {
        for (String name : new String[] {"../a", "a/b", "..", "a b", ""}) {
            assertThrows(IllegalArgumentException.class, () -> new UpstreamRelease("v0.0.43", name, SHA), name);
        }
    }

    @Test
    void aTagThatIsNotAPlainNameIsRefused() {
        for (String tag : new String[] {"..", ".", "v1/../v2", ""}) {
            assertThrows(IllegalArgumentException.class, () -> new UpstreamRelease(tag, "a.tar.gz", SHA), tag);
        }
    }

    @Test
    void aSha256ThatIsNotOneIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new UpstreamRelease("v0.0.43", "a", "abc"));
    }
}
