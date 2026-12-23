// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1's one real adapter: UrlHttp against a web server on this machine that answers as GitHub does, a redirect included.
package io.whiterecomp.android.core.fetch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UrlHttpTest {
    private final byte[] body = "0123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private final UrlHttp http = new UrlHttp("a-test");
    private HttpServer server;
    private boolean resumes = true;
    private int status;
    private String agent;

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
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void asset(HttpExchange x) throws IOException {
        agent = x.getRequestHeaders().getFirst("User-Agent");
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
}
