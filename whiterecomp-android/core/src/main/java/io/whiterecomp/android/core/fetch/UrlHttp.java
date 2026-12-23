// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.io.FilterInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The real HttpPort, over the HTTP client that both the PC's Java and Android have. It is the one adapter in the core: the App
 * and the PC command (pc/) use the same one, and its test runs it against a web server.
 *
 * <p>It connects to GitHub's own hosts and to no others, whatever a redirect says. ReleaseSource.java gives it the headers for the
 * fork's own releases, a token among them, which go to the host they were meant for and never along with a redirect to another.
 */
public final class UrlHttp implements HttpPort, ReleaseSource.Transport {
    private static final Pattern RANGE = Pattern.compile("bytes (\\d+)-.*");
    private static final int REDIRECTS = 5;

    /** Where it may connect to. */
    public interface Hosts {
        boolean allows(URL url);
    }

    /** GitHub's site, its API, and the hosts that its release assets are on. */
    public static final Hosts GITHUB = url -> url.getProtocol().equals("https") && url.getUserInfo() == null && (url.getPort() == -1 || url.getPort() == 443)
            && (url.getHost().equals("github.com") || url.getHost().equals("api.github.com") || url.getHost().endsWith(".githubusercontent.com"));

    private final String agent;
    private final Hosts hosts;

    /** @param agent what it calls itself to the server */
    public UrlHttp(String agent) {
        this(agent, GITHUB);
    }

    /** One for other hosts than GitHub's, for a test. */
    public UrlHttp(String agent, Hosts hosts) {
        this.agent = agent;
        this.hosts = hosts;
    }

    @Override
    public Response get(String url, long from) throws IOException {
        return get(url, from, Collections.emptyMap());
    }

    @Override
    public Response get(String url, long from, Map<String, String> headers) throws IOException {
        URL at = new URL(url);
        Map<String, String> sent = headers;
        for (int redirects = 0; ; redirects++) {
            if (!hosts.allows(at)) {
                throw new FetchException(FetchException.Reason.OTHER_HOST, "The download leads away from GitHub, to " + at.getHost() + ", so it was refused.");
            }
            HttpURLConnection c = open(at, from, sent);
            int status = c.getResponseCode();
            if (status == HttpURLConnection.HTTP_OK) return new Response(0, body(c));
            if (status == HttpURLConnection.HTTP_PARTIAL) {
                Matcher range = RANGE.matcher(String.valueOf(c.getHeaderField("Content-Range")));
                if (range.matches()) return new Response(Long.parseLong(range.group(1)), body(c));
            }
            String to = c.getHeaderField("Location");
            c.disconnect();
            if (status / 100 == 3 && to != null && redirects < REDIRECTS) {
                URL next = new URL(at, to);
                if (!next.getProtocol().equals(at.getProtocol()) || !next.getAuthority().equals(at.getAuthority())) sent = Collections.emptyMap();
                at = next;
                continue;
            }
            if (status == 416 && from > 0) return get(url, 0, headers); // (the file ends before that byte: it isn't the one the rest is wanted of)
            if (status / 100 == 4 && status != 408 && status != 429) { // (too slow, too many requests: those pass)
                throw FetchException.refused(status, url);
            }
            throw new IOException("HTTP " + status + " for " + url);
        }
    }

    private HttpURLConnection open(URL url, long from, Map<String, String> headers) throws IOException {
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        c.setInstanceFollowRedirects(false); // (get does, and looks at each host first)
        c.setRequestProperty("User-Agent", agent);
        c.setRequestProperty("Accept-Encoding", "identity"); // (Android's client asks for gzip by itself, and the bytes wouldn't be the file's)
        headers.forEach(c::setRequestProperty);
        if (from > 0) c.setRequestProperty("Range", "bytes=" + from + "-");
        return c;
    }

    private static FilterInputStream body(HttpURLConnection c) throws IOException {
        return new FilterInputStream(c.getInputStream()) {
            @Override
            public void close() {
                c.disconnect(); // (closing the stream would first read on for a while, for the connection to be used again)
            }
        };
    }
}
