// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.io.FilterInputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The real HttpPort, over the HTTP client that both the PC's Java and Android have. It is the one adapter in the core: the App
 * and the PC command (pc/) use the same one, and its test runs it against a web server.
 */
public final class UrlHttp implements HttpPort {
    private static final Pattern RANGE = Pattern.compile("bytes (\\d+)-.*");

    private final String agent;

    /** @param agent what it calls itself to the server */
    public UrlHttp(String agent) {
        this.agent = agent;
    }

    @Override
    public Response get(String url, long from) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        c.setInstanceFollowRedirects(true); // (never from https to http)
        c.setRequestProperty("User-Agent", agent);
        c.setRequestProperty("Accept-Encoding", "identity"); // (Android's client asks for gzip by itself, and the bytes wouldn't be the file's)
        if (from > 0) c.setRequestProperty("Range", "bytes=" + from + "-");
        int status = c.getResponseCode();
        if (status == HttpURLConnection.HTTP_OK) return new Response(0, body(c));
        if (status == HttpURLConnection.HTTP_PARTIAL) {
            Matcher range = RANGE.matcher(String.valueOf(c.getHeaderField("Content-Range")));
            if (range.matches()) return new Response(Long.parseLong(range.group(1)), body(c));
        }
        c.disconnect();
        if (status == 416 && from > 0) return get(url, 0); // (the file ends before that byte: it isn't the one the rest is wanted of)
        if (status / 100 == 4 && status != 408 && status != 429) { // (too slow, too many requests: those pass)
            throw FetchException.refused(status, url);
        }
        throw new IOException("HTTP " + status + " for " + url);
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
