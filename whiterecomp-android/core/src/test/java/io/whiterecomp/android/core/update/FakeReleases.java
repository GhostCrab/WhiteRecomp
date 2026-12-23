// SPDX-License-Identifier: GPL-3.0-or-later
// Test fake: GitHub's list of the fork's releases, in the form its API answered on 2026-12-23 for toolchain-kit-v0 (the fields the App
// reads, and some it doesn't), with App releases as .github/workflows/app-release.yml publishes them.
package io.whiterecomp.android.core.update;

import io.whiterecomp.android.core.fetch.FetchException;
import io.whiterecomp.android.core.fetch.HttpPort;
import io.whiterecomp.android.core.fetch.ReleaseSource;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class FakeReleases implements HttpPort {
    static final String SHA = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824";

    private final List<String> releases = new ArrayList<>();
    /** What it answers instead: an HTTP status, or a text. */
    int status;
    String answer;
    boolean offline;

    static String asset(String name, long size, String state, String digest) {
        return "{\"url\":\"https://api.github.com/repos/owner/fork/releases/assets/918797537\",\"id\":918797537,\"name\":\"" + name + "\",\"label\":\"\","
                + "\"uploader\":{\"login\":\"github-actions[bot]\",\"id\":41898282},\"content_type\":\"application/octet-stream\",\"state\":\"" + state + "\",\"size\":" + size
                + ",\"digest\":" + (digest == null ? "null" : "\"" + digest + "\"") + ",\"download_count\":0,"
                + "\"browser_download_url\":\"https://evil.example/" + name + "\"}"; // (never followed)
    }

    FakeReleases release(String tag, boolean draft, boolean prerelease, String notes, String... assets) {
        releases.add("{\"id\":492089759,\"author\":{\"login\":\"github-actions[bot]\"},\"tag_name\":\"" + tag + "\",\"target_commitish\":\"main\",\"name\":\"WhiteRecomp\",\"draft\":" + draft
                + ",\"immutable\":false,\"prerelease\":" + prerelease + ",\"published_at\":\"2026-12-22T01:07:50Z\",\"assets\":[" + String.join(",", assets) + "],\"body\":"
                + (notes == null ? "null" : "\"" + notes.replace("\n", "\\r\\n") + "\"") + "}");
        return this;
    }

    /** One as the workflow publishes it. */
    FakeReleases app(String tag) {
        return release(tag, false, tag.contains("-"), "What " + tag + " brings.\n\n## This release\n\n| | |\n", asset("WhiteRecomp-" + tag + ".apk.sha256", 95, "uploaded", "sha256:" + SHA),
                asset("WhiteRecomp-" + tag + ".apk", 32_109_898, "uploaded", "sha256:" + SHA));
    }

    FakeReleases kit() {
        return release("toolchain-kit-v0", false, false, "## Toolchain kit", asset("toolchain-kit-llvm21.1.8-android-arm64.zip", 54_824_512, "uploaded", "sha256:" + SHA));
    }

    @Override
    public Response get(String url, long from) throws IOException {
        if (offline) throw new java.net.UnknownHostException("api.github.com");
        if (!url.equals(ReleaseSource.listUrl("owner/fork"))) throw new AssertionError("asked for " + url);
        if (status != 0) {
            if (status / 100 == 5 || status == 429) throw new IOException("HTTP " + status + " for " + url);
            throw FetchException.refused(status, url);
        }
        String body = answer != null ? answer : "[" + String.join(",", releases) + "]";
        return new Response(0, new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }
}
