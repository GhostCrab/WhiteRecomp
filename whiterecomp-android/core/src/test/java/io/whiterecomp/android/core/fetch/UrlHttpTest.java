// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1's one real adapter: UrlHttp against a web server on this machine that answers as GitHub does, a redirect included.
package io.whiterecomp.android.core.fetch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UrlHttpTest {
    private final byte[] body = "0123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private final UrlHttp http = new UrlHttp("a-test", url -> url.getHost().equals("127.0.0.1"));
    private HttpServer server;
    private HttpServer another; // (the host that a redirect leads to)
    private boolean resumes = true;
    private int status;
    private String agent;
    private final List<String> asked = new ArrayList<>(); // (the token that each request came with)

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/release", x -> {
            x.getResponseHeaders().add("Location", "/asset");
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        server.createContext("/asset", this::asset);
        server.start();
        another = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        another.createContext("/asset", this::asset);
        another.start();
    }

    private String at(HttpServer s, String path) {
        return "http://127.0.0.1:" + s.getAddress().getPort() + path;
    }

    /** A path of the first server's that leads to {@code to}. */
    private String leadsTo(String path, String to) {
        server.createContext(path, x -> {
            asked.add(String.valueOf(x.getRequestHeaders().getFirst("Authorization")));
            x.getResponseHeaders().add("Location", to);
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        return at(server, path);
    }

    @AfterEach
    void stop() {
        server.stop(0);
        another.stop(0);
    }

    private void asset(HttpExchange x) throws IOException {
        agent = x.getRequestHeaders().getFirst("User-Agent");
        asked.add(String.valueOf(x.getRequestHeaders().getFirst("Authorization")));
        String range = x.getRequestHeaders().getFirst("Range");
        int from = range == null || !resumes ? 0 : Integer.parseInt(range.replaceAll("bytes=(\\d+)-", "$1"));
        if (status != 0 || from >= body.length) {
            x.sendResponseHeaders(status != 0 ? status : 416, -1);
        } else {
            if (from > 0) x.getResponseHeaders().add("Content-Range", "bytes " + from + "-9/10");
            x.sendResponseHeaders(from > 0 ? 206 : 200, body.length - from);
            x.getResponseBody().write(body, from, body.length - from);
        }
        x.close();
    }

    private void assertGives(int start, long askedFrom) throws IOException {
        HttpPort.Response r = http.get("http://127.0.0.1:" + server.getAddress().getPort() + "/release", askedFrom);
        try (var in = r.body()) {
            assertEquals(start, r.start());
            assertArrayEquals(Arrays.copyOfRange(body, start, body.length), in.readAllBytes());
        }
    }

    @Test
    void aFileIsFetchedThroughTheRedirectWithTheAppsName() throws Exception {
        assertGives(0, 0);
        assertEquals("a-test", agent);
    }

    @Test
    void theRestOfAFileIsFetchedThroughTheRedirectToo() throws Exception {
        assertGives(4, 4);
    }

    @Test
    void aServerThatCannotResumeGivesItAll() throws Exception {
        resumes = false;
        assertGives(0, 4);
    }

    @Test
    void whenThereIsNoRestTheFileComesFromItsStart() throws Exception {
        assertGives(0, 10);
    }

    @Test
    void aFileThatIsNotThereIsRefusedAndAPassingProblemIsNot() {
        for (int refused : new int[] {403, 404}) {
            status = refused;
            FetchException e = assertThrows(FetchException.class, () -> assertGives(0, 0));
            assertEquals(FetchException.Reason.REFUSED, e.reason());
            assertEquals(refused, e.status());
        }
        for (int passing : new int[] {408, 429, 500, 503}) {
            status = passing;
            assertFalse(assertThrows(IOException.class, () -> assertGives(0, 0)) instanceof FetchException, "" + passing);
        }
    }

    private void fetch(String url) throws IOException {
        http.get(url, 0, Map.of("Authorization", "Bearer secret")).body().close();
    }

    @Test
    void aTokenStaysWithTheHostItIsFor() throws Exception {
        fetch(at(server, "/asset"));
        fetch(leadsTo("/same", "/asset"));
        assertEquals(List.of("Bearer secret", "Bearer secret", "Bearer secret"), asked);

        asked.clear();
        fetch(leadsTo("/away", at(another, "/asset")));
        assertEquals(List.of("Bearer secret", "null"), asked);

        asked.clear(); // (not given back either, when it leads home again)
        another.createContext("/back", x -> {
            x.getResponseHeaders().add("Location", at(server, "/asset"));
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        fetch(leadsTo("/there", at(another, "/back")));
        assertEquals(List.of("Bearer secret", "null"), asked);
    }

    @Test
    void aRedirectToAnotherHostIsRefusedBeforeItIsAsked() throws Exception {
        FetchException e = assertThrows(FetchException.class, () -> fetch(leadsTo("/elsewhere", "http://localhost:" + another.getAddress().getPort() + "/asset")));
        assertEquals(FetchException.Reason.OTHER_HOST, e.reason());
        assertEquals(1, asked.size());
    }

    @Test
    void aRedirectInACircleEnds() {
        assertThrows(IOException.class, () -> fetch(leadsTo("/circle", "/circle")));
        assertEquals(6, asked.size());
    }

    @Test
    void theAppConnectsToGitHubAloneAndNeverWithoutEncryption() throws Exception {
        for (String url : List.of("https://github.com/a/b/releases/download/v1/x.apk", "https://api.github.com/repos/a/b/releases",
                "https://release-assets.githubusercontent.com/x?sig=1", "https://objects.githubusercontent.com/x", "https://github.com:443/a")) {
            assertTrue(UrlHttp.GITHUB.allows(new URL(url)), url);
        }
        for (String url : List.of("http://github.com/a", "https://github.com.evil.example/a", "https://evilgithub.com/a", "https://github.com@evil.example/a",
                "https://github.com:8443/a", "https://githubusercontent.com.evil.example/", "https://evilgithubusercontent.com/", "https://user@github.com/a", "https://example.com/")) {
            assertFalse(UrlHttp.GITHUB.allows(new URL(url)), url);
        }
        assertEquals(FetchException.Reason.OTHER_HOST, assertThrows(FetchException.class, () -> new UrlHttp("a-test").get(at(server, "/asset"), 0)).reason());
        assertEquals(List.of(), asked);
    }
}
