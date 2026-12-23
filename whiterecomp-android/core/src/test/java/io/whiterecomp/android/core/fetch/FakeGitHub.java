// SPDX-License-Identifier: GPL-3.0-or-later
// Test fake: a server of release assets (HttpPort) and the device round a download (Download.Device). It answers a request for
// the rest of a file as GitHub's asset host does, and can drop the connection, be out of reach, know nothing of resuming, or be metered.
package io.whiterecomp.android.core.fetch;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;

public final class FakeGitHub implements HttpPort, Download.Device {
    public final Map<String, byte[]> bodies = new HashMap<>();
    /** Every request, as "the file's name, the byte it is wanted from". */
    public final List<String> asked = new ArrayList<>();
    /** For each coming connection, after how many bytes it drops; none: they hold. */
    public final Deque<Integer> drops = new ArrayDeque<>();
    /** A dropped connection says so (as a reset does), or just ends (as a closed one does). */
    public boolean dropsSilently;
    public boolean offline;
    public boolean resumes = true;
    public long free = 100_000_000_000L;
    /** What is free once something was served, by another app's doing; -1: no change. */
    public long freeAfterServing = -1;
    public final List<Long> pauses = new ArrayList<>();
    /** What the Player is asked before each piece; none: every connection may be used. */
    public LongPredicate mayDownload = left -> true;
    /** What happens meanwhile, whenever a download waits. */
    public Runnable whileWaiting = () -> {};

    public static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    /** Publishes {@code body}, and gives the asset pinned to it. */
    public ReleaseAsset publish(String tag, String name, byte[] body) {
        ReleaseAsset a = new ReleaseAsset("owner/repo", tag, name, body.length, sha256(body));
        bodies.put(a.url(), body);
        return a;
    }

    @Override
    public Response get(String url, long from) throws IOException {
        asked.add(url.substring(url.lastIndexOf('/') + 1) + " " + from);
        if (offline) throw new java.net.UnknownHostException("github.com");
        byte[] body = bodies.get(url);
        if (body == null) throw FetchException.refused(404, url);
        long start = resumes ? from : 0;
        byte[] rest = Arrays.copyOfRange(body, (int) start, body.length);
        Integer drop = drops.poll();
        int holds = drop == null ? rest.length : Math.min(drop, rest.length);
        InputStream in = new ByteArrayInputStream(rest, 0, holds) {
            @Override
            public synchronized int read(byte[] b, int off, int len) {
                int n = super.read(b, off, len);
                if (freeAfterServing >= 0) free = freeAfterServing;
                if (n < 0 && drop != null && !dropsSilently) throw new java.io.UncheckedIOException(new IOException("connection reset"));
                return n;
            }
        };
        return new Response(start, new InputStream() { // (ByteArrayInputStream.read declares no IOException)
            @Override
            public int read() throws IOException {
                byte[] one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                try {
                    return in.read(b, off, len);
                } catch (java.io.UncheckedIOException e) {
                    throw e.getCause();
                }
            }
        });
    }

    @Override
    public long freeBytes(Path folder) {
        return free;
    }

    @Override
    public void pause(long millis) {
        pauses.add(millis);
        whileWaiting.run();
    }

    @Override
    public boolean mayDownload(long left) {
        return mayDownload.test(left);
    }
}
