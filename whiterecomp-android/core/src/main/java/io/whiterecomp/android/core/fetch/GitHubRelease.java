// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import io.whiterecomp.android.core.files.Json;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * A release as GitHub's API tells of it, as far as the App reads that.
 *
 * @param notes its text; empty when it has none
 */
public record GitHubRelease(String tag, boolean draft, boolean prerelease, String notes, List<Asset> assets) {
    /** @param sha256 in hex; empty when GitHub gives none */
    public record Asset(long id, String name, long size, String sha256) {}

    /** (a hundred releases take about half a megabyte) */
    private static final int LONGEST = 8 << 20;
    private static final String SHA256 = "sha256:";

    /** What a request for a list of releases was answered with. */
    public static List<GitHubRelease> list(HttpPort.Response answer) throws IOException {
        List<GitHubRelease> releases = new ArrayList<>();
        for (Object release : items(json(answer))) releases.add(release(release));
        return releases;
    }

    /** What a request for one release was answered with. */
    public static GitHubRelease one(HttpPort.Response answer) throws IOException {
        return release(json(answer));
    }

    private static Object json(HttpPort.Response answer) throws IOException {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try (InputStream in = answer.body()) {
            byte[] buf = new byte[1 << 14];
            for (int n; (n = in.read(buf)) >= 0; ) {
                if (text.size() + n > LONGEST) throw new IOException("GitHub's answer has no end");
                text.write(buf, 0, n);
            }
        }
        return Json.read(new String(text.toByteArray(), StandardCharsets.UTF_8));
    }

    private static GitHubRelease release(Object json) throws IOException {
        if (!(json instanceof Map)) throw new IOException("GitHub's answer isn't about releases");
        Map<?, ?> r = (Map<?, ?>) json;
        List<Asset> assets = new ArrayList<>();
        for (Object asset : items(r.get("assets"))) {
            if (!(asset instanceof Map)) continue;
            Map<?, ?> a = (Map<?, ?>) asset;
            if (!"uploaded".equals(a.get("state"))) continue; // (its upload hasn't ended, or broke off)
            String digest = text(a.get("digest"));
            assets.add(new Asset(number(a.get("id")), text(a.get("name")), number(a.get("size")), digest.startsWith(SHA256) ? digest.substring(SHA256.length()) : ""));
        }
        return new GitHubRelease(text(r.get("tag_name")), Boolean.TRUE.equals(r.get("draft")), Boolean.TRUE.equals(r.get("prerelease")), text(r.get("body")), assets);
    }

    private static List<?> items(Object json) throws IOException {
        if (json == null) return Collections.emptyList();
        if (!(json instanceof List)) throw new IOException("GitHub's answer isn't a list");
        return (List<?>) json;
    }

    private static String text(Object json) {
        return json instanceof String ? (String) json : "";
    }

    private static long number(Object json) {
        return json instanceof Double ? ((Double) json).longValue() : 0;
    }
}
