// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which of GitHub's addresses the fork's own releases are asked for, and which requests carry the Player's token.
package io.whiterecomp.android.core.fetch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReleaseSourceTest {
    private static final String API = "https://api.github.com/repos/owner/fork/releases";

    @TempDir
    Path dir;

    private String token = "";
    private final List<String> asked = new ArrayList<>(); // ("address, token, what it wants, from byte")
    private final Map<String, byte[]> answers = new HashMap<>();
    private final ReleaseSource source = new ReleaseSource((url, from, headers) -> {
        asked.add(url + " " + headers.getOrDefault("Authorization", "-") + " " + headers.getOrDefault("Accept", "-") + " " + from);
        byte[] body = answers.get(url);
        if (body == null) throw FetchException.refused(404, url);
        return new HttpPort.Response(from, new ByteArrayInputStream(body, (int) from, body.length));
    }, "owner/fork", () -> token);

    private final byte[] kit = "the kit's bytes".getBytes(StandardCharsets.UTF_8);
    private final ReleaseAsset asset = new ReleaseAsset("owner/fork", "toolchain-kit-v0", "kit.zip", kit.length, FakeGitHub.sha256(kit));

    private void publish() {
        answers.put(asset.url(), kit);
        answers.put(API + "/tags/toolchain-kit-v0", ("{\"tag_name\":\"toolchain-kit-v0\",\"assets\":["
                + "{\"id\":1,\"name\":\"kit.zip.sha256\",\"state\":\"uploaded\",\"size\":9},{\"id\":918797537,\"name\":\"kit.zip\",\"state\":\"uploaded\",\"size\":15}]}").getBytes(StandardCharsets.UTF_8));
        answers.put(API + "/assets/918797537", kit);
    }

    private byte[] download() throws IOException {
        FakeGitHub device = new FakeGitHub();
        return Files.readAllBytes(new Download(source, device).get(asset, dir, (done, total) -> {}));
    }

    @Test
    void withoutATokenAFileComesFromItsPublicAddress() throws Exception {
        publish();
        assertArrayEquals(kit, download());
        assertEquals(List.of(asset.url() + " - - 0"), asked);
    }

    @Test
    void withATokenTheApiGivesTheFileAndResumesIt() throws Exception {
        publish();
        token = "github_pat_x";
        Files.write(dir.resolve("kit.zip.part"), "the ".getBytes(StandardCharsets.UTF_8));
        assertArrayEquals(kit, download());
        assertEquals(List.of(API + "/tags/toolchain-kit-v0 Bearer github_pat_x application/vnd.github+json 0",
                API + "/assets/918797537 Bearer github_pat_x application/octet-stream 4"), asked);
    }

    @Test
    void anotherRepositorysFilesNeverSeeTheToken() {
        token = "github_pat_x";
        for (String url : List.of("https://github.com/ps4star/WhiteRecomp/releases/download/v0.0.43/a.tar.gz", "https://github.com/owner/fork2/releases/download/v1/a",
                "https://api.github.com/repos/owner/other/releases?per_page=100")) {
            asked.clear();
            assertThrows(FetchException.class, () -> source.get(url, 0));
            assertEquals(List.of(url + " - - 0"), asked);
        }
    }

    @Test
    void theListOfReleasesIsAskedForWithTheTokenThereIsNow() throws Exception {
        String url = ReleaseSource.listUrl("owner/fork");
        answers.put(url, "[]".getBytes(StandardCharsets.UTF_8));
        source.get(url, 0);
        token = "github_pat_x";
        source.get(url, 0);
        assertEquals(List.of(url + " - application/vnd.github+json 0", url + " Bearer github_pat_x application/vnd.github+json 0"), asked);
    }

    @Test
    void aFileThatTheReleaseLacksIsRefused() {
        publish();
        token = "github_pat_x";
        answers.put(API + "/tags/toolchain-kit-v0", "{\"tag_name\":\"toolchain-kit-v0\",\"assets\":[]}".getBytes(StandardCharsets.UTF_8));
        assertEquals(FetchException.Reason.REFUSED, assertThrows(FetchException.class, this::download).reason());
    }
}
