// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The fork's own releases, public or private: the HttpPort for the App's updates (UpdateCheck.java) and the **Toolchain kit**. With
 * a token it asks GitHub's API for a file of theirs, since the address a browser downloads from knows nothing of tokens and
 * answers "not found" for a private repository. The token goes with requests about this one repository to the API's host, and with
 * no others: not with **Upstream**'s files, nor to the host that the API redirects a download to (UrlHttp.java sees to that).
 */
public final class ReleaseSource implements HttpPort {
    /** Requests with headers. UrlHttp.java is the real one. */
    public interface Transport {
        /** As {@link HttpPort#get}. The headers go to {@code url}'s own host alone, not along with a redirect to another. */
        Response get(String url, long from, Map<String, String> headers) throws IOException;
    }

    private static final String API = "https://api.github.com/repos/";

    private final Transport http;
    private final String repo;
    private final Supplier<String> token;
    private final Map<String, Long> assetIds = new ConcurrentHashMap<>();

    /**
     * @param repo the fork's repository, as {@code owner/name}
     * @param token gives the Player's token at the time of asking; empty for none
     */
    public ReleaseSource(Transport http, String repo, Supplier<String> token) {
        this.http = http;
        this.repo = repo;
        this.token = token;
    }

    /** The newest hundred releases, of every kind. */
    public static String listUrl(String repo) {
        return API + repo + "/releases?per_page=100";
    }

    @Override
    public Response get(String url, long from) throws IOException {
        String secret = token.get();
        if (url.equals(listUrl(repo))) return http.get(url, from, headers(secret, "application/vnd.github+json"));
        String downloads = "https://github.com/" + repo + "/releases/download/";
        if (secret.isEmpty() || !url.startsWith(downloads)) return http.get(url, from, Collections.emptyMap());
        String[] tagAndName = url.substring(downloads.length()).split("/", 2);
        long id = assetId(url, tagAndName[0], tagAndName[1], secret);
        return http.get(API + repo + "/releases/assets/" + id, from, headers(secret, "application/octet-stream"));
    }

    /** (kept: a download that goes on asks for the same file again) */
    private long assetId(String url, String tag, String name, String secret) throws IOException {
        Long known = assetIds.get(url);
        if (known != null) return known;
        GitHubRelease release = GitHubRelease.one(http.get(API + repo + "/releases/tags/" + tag, 0, headers(secret, "application/vnd.github+json")));
        for (GitHubRelease.Asset asset : release.assets()) {
            if (asset.name().equals(name)) {
                assetIds.put(url, asset.id());
                return asset.id();
            }
        }
        throw FetchException.refused(404, url);
    }

    private static Map<String, String> headers(String secret, String accept) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", accept);
        headers.put("X-GitHub-Api-Version", "2022-11-28");
        if (!secret.isEmpty()) headers.put("Authorization", "Bearer " + secret);
        return headers;
    }
}
