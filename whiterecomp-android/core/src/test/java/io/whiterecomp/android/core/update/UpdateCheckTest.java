// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which release of the fork's the App offers, what of it the Player reads, and when it may be installed.
package io.whiterecomp.android.core.update;

import static io.whiterecomp.android.core.update.FakeReleases.SHA;
import static io.whiterecomp.android.core.update.FakeReleases.asset;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.fetch.ReleaseAsset;
import java.io.IOException;
import org.junit.jupiter.api.Test;

class UpdateCheckTest {
    private final FakeReleases github = new FakeReleases();
    private String installed = "v0.1.0";
    private boolean beta;

    private String offered() throws IOException {
        return new UpdateCheck(github, "owner/fork").newest(AppVersion.ofTag(installed).orElseThrow(), beta).map(u -> u.version().tag()).orElse("nothing");
    }

    private String problem() {
        return UpdateCheck.problem(assertThrows(IOException.class, this::offered));
    }

    @Test
    void aNewerReleaseIsOfferedWithItsFileAndWhatIsNew() throws Exception {
        github.kit().app("v0.2.0").app("v0.1.0");
        UpdateCheck.Update update = new UpdateCheck(github, "owner/fork").newest(AppVersion.ofTag("v0.1.0").orElseThrow(), false).orElseThrow();
        assertEquals("0.2.0", update.version().name());
        assertEquals("What v0.2.0 brings.", update.whatsNew());
        assertEquals(new ReleaseAsset("owner/fork", "v0.2.0", "WhiteRecomp-v0.2.0.apk", 32_109_898, SHA), update.apk());
        assertEquals("https://github.com/owner/fork/releases/download/v0.2.0/WhiteRecomp-v0.2.0.apk", update.apk().url());
    }

    @Test
    void theHighestVersionIsOfferedInWhateverOrderTheyCome() throws Exception {
        github.app("v0.9.0").app("v0.10.0").kit().app("v0.2.0");
        assertEquals("v0.10.0", offered());
    }

    @Test
    void theInstalledVersionAndOlderOnesAreNoUpdate() throws Exception {
        github.kit().app("v0.1.0").app("v0.0.9");
        assertEquals("nothing", offered());
    }

    @Test
    void aBetaReleaseIsOfferedOnlyToThoseWhoWantThem() throws Exception {
        github.app("v0.3.0-beta.2").app("v0.2.0").app("v0.1.0");
        assertEquals("v0.2.0", offered());
        beta = true;
        assertEquals("v0.3.0-beta.2", offered());
        github.app("v0.3.0");
        assertEquals("v0.3.0", offered());
    }

    @Test
    void whoeverLeavesTheBetaChannelGetsTheNextReleaseThatIsNewer() throws Exception {
        installed = "v0.3.0-beta.2";
        github.app("v0.3.0-beta.3").app("v0.3.0-beta.2").app("v0.2.0");
        assertEquals("nothing", offered());
        github.app("v0.3.0");
        assertEquals("v0.3.0", offered());
    }

    @Test
    void aReleaseThatGitHubMarksAsPrereleaseIsForBetaWhateverItsTag() throws Exception {
        github.release("v0.2.0", false, true, "", asset("WhiteRecomp-v0.2.0.apk", 9, "uploaded", "sha256:" + SHA));
        assertEquals("nothing", offered());
        beta = true;
        assertEquals("v0.2.0", offered());
    }

    @Test
    void otherTagsAreNoReleasesOfTheApp() throws Exception {
        for (String tag : new String[] {"toolchain-kit-v9", "9.0.0", "v9", "v9.0.0-rc.1", "v9.0.0/../x", ""}) {
            github.release(tag, false, false, "", asset("WhiteRecomp-" + tag + ".apk", 9, "uploaded", "sha256:" + SHA));
        }
        beta = true;
        assertEquals("nothing", offered());
    }

    @Test
    void aReleaseThatCannotBeCheckedIsNotOffered() throws Exception {
        github.app("v0.2.0")
                .release("v0.9.0", true, false, "a draft", asset("WhiteRecomp-v0.9.0.apk", 9, "uploaded", "sha256:" + SHA))
                .release("v0.8.0", false, false, "no digest", asset("WhiteRecomp-v0.8.0.apk", 9, "uploaded", null))
                .release("v0.7.0", false, false, "another digest", asset("WhiteRecomp-v0.7.0.apk", 9, "uploaded", "sha512:" + SHA + SHA))
                .release("v0.6.0", false, false, "no size", asset("WhiteRecomp-v0.6.0.apk", 0, "uploaded", "sha256:" + SHA))
                .release("v0.5.0", false, false, "half uploaded", asset("WhiteRecomp-v0.5.0.apk", 9, "starter", "sha256:" + SHA))
                .release("v0.4.0", false, false, "no file")
                .release("v0.3.0", false, false, "another file", asset("WhiteRecomp-v0.2.9.apk", 9, "uploaded", "sha256:" + SHA));
        assertEquals("v0.2.0", offered());
    }

    @Test
    void aReleaseWithoutNotesHasNothingNewToSay() throws Exception {
        for (String notes : new String[] {null, "", "## This release\n\n| | |\n"}) {
            FakeReleases one = new FakeReleases().release("v0.2.0", false, false, notes, asset("WhiteRecomp-v0.2.0.apk", 9, "uploaded", "sha256:" + SHA));
            assertEquals("", new UpdateCheck(one, "owner/fork").newest(AppVersion.ofTag("v0.1.0").orElseThrow(), false).orElseThrow().whatsNew());
        }
    }

    @Test
    void whatWentWrongIsSaidInWords() {
        github.offline = true;
        assertTrue(problem().contains("Check the connection"), problem());
        github.offline = false;
        github.status = 401;
        assertTrue(problem().contains("doesn't take the token"), problem());
        github.status = 404;
        assertTrue(problem().contains("private"), problem());
        github.status = 403;
        assertTrue(problem().contains("HTTP 403"), problem());
        github.status = 0;
        github.answer = "<html>a hotel's sign-in page</html>";
        assertTrue(problem().contains("can't be read"), problem());
        github.answer = "{\"message\":\"no\"}";
        assertTrue(problem().contains("can't be read"), problem());
    }

    @Test
    void nothingIsInstalledOverARunningGameOrOtherWork() {
        assertEquals("", UpdateCheck.whyNotInstall(false, false, false));
        assertTrue(UpdateCheck.whyNotInstall(true, false, false).contains("game"));
        assertTrue(UpdateCheck.whyNotInstall(false, false, true).contains("Build"));
        assertTrue(UpdateCheck.whyNotInstall(true, true, true).contains("game"));
        assertTrue(UpdateCheck.whyNotInstall(false, true, true).contains("Shaders"));
    }
}
