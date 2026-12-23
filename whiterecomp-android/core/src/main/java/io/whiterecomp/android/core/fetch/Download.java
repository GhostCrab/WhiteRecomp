// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import io.whiterecomp.android.core.files.Sha1;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Downloads a pinned release asset, for UpstreamFetch and ToolchainKitFetch. The bytes go to a {@code .part} file, which gets
 * the asset's name only once its SHA-256 is the pinned one, so a cut-off or tampered download never stands in for the asset.
 * A dropped connection is taken up again where it stopped, a few times by itself, and by the next call after that: the
 * {@code .part} file stays until it is whole and found wrong.
 */
public final class Download {
    /** The device round the download. */
    public interface Device {
        /** The free bytes where {@code folder} is; -1 when that isn't known. */
        long freeBytes(Path folder);

        /** Waits before the connection is tried again. */
        void pause(long millis);

        /**
         * Whether the connection there is now may be used for the {@code left} bytes still to come (MeteredQuestion). While it may
         * not, the download has none open, and asks again every second.
         */
        boolean mayDownload(long left);
    }

    /** Told how far a download is, many times a second. */
    public interface Progress {
        /** So many bytes of so many are there. Throwing StoppedException ends the work, which can go on later. */
        void at(long done, long total) throws IOException;
    }

    /** How often in a row a connection may bring nothing before the download gives up: after 1, 2, 4 and 8 s. */
    private static final int TRIES = 5;

    private final HttpPort http;
    private final Device device;

    public Download(HttpPort http, Device device) {
        this.http = http;
        this.device = device;
    }

    /**
     * {@code asset} in {@code dir}, downloaded unless an intact copy is already there.
     *
     * @throws FetchException saying why it isn't there
     */
    public Path get(ReleaseAsset asset, Path dir, Progress progress) throws IOException {
        Files.createDirectories(dir);
        Path whole = dir.resolve(asset.assetName());
        if (Files.isRegularFile(whole) && sha256(whole).equals(asset.sha256())) {
            progress.at(asset.size(), asset.size());
            return whole;
        }
        Path part = dir.resolve(asset.assetName() + ".part");
        long most = 0; // (the furthest it got: a server that can't resume sends again what was counted before)
        for (int failed = 0; ; ) {
            long had = Files.isRegularFile(part) ? Files.size(part) : 0;
            most = Math.max(most, had);
            if (had >= asset.size()) break;
            if (!device.mayDownload(asset.size() - had)) {
                progress.at(most, asset.size()); // (which can end the work)
                device.pause(1000);
                continue;
            }
            IOException cut = append(asset, part, had, most, progress);
            if (cut == null) continue;
            failed = Files.isRegularFile(part) && Files.size(part) > most ? 1 : failed + 1;
            if (failed == TRIES) {
                throw new FetchException(FetchException.Reason.CUT_OFF, asset.url() + " can't be downloaded now: " + cut, cut);
            }
            device.pause(1000L << (failed - 1));
        }
        String got = sha256(part);
        if (!got.equals(asset.sha256())) {
            Files.delete(part);
            throw new FetchException(FetchException.Reason.CHECKSUM_MISMATCH, asset.url()
                    + " has SHA-256 " + got + ", not the pinned " + asset.sha256() + ": a broken or changed download");
        }
        Files.move(part, whole, StandardCopyOption.REPLACE_EXISTING);
        return whole;
    }

    /**
     * One connection's worth, added to {@code part}. What the network does wrong is returned, to be tried again; a storage that
     * can't be written to, a refusal and a stop are thrown.
     *
     * @return null when the asset's size was reached, or when the connection may not be used any more
     */
    private IOException append(ReleaseAsset asset, Path part, long had, long shown, Progress progress) throws IOException {
        needRoom(asset, part, had);
        HttpPort.Response response;
        try {
            response = http.get(asset.url(), had);
        } catch (FetchException e) {
            throw e;
        } catch (IOException e) {
            return e;
        }
        try (InputStream in = response.body()) {
            if (response.start() != had && response.start() != 0) {
                return new IOException("asked for byte " + had + " on, and got byte " + response.start() + " on");
            }
            long done = response.start();
            try (OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    done == 0 ? StandardOpenOption.TRUNCATE_EXISTING : StandardOpenOption.APPEND)) {
                byte[] buf = new byte[1 << 16];
                while (done < asset.size() && device.mayDownload(asset.size() - done)) {
                    int n;
                    try {
                        n = in.read(buf, 0, (int) Math.min(buf.length, asset.size() - done));
                    } catch (IOException e) {
                        return e;
                    }
                    if (n < 0) return new IOException("the connection ended after " + done + " of " + asset.size() + " bytes");
                    needRoom(asset, part, done);
                    out.write(buf, 0, n);
                    done += n;
                    progress.at(Math.max(shown, done), asset.size());
                }
            }
            return null;
        }
    }

    /** Asked before every write: another app can take the room meanwhile. */
    private void needRoom(ReleaseAsset asset, Path part, long done) throws FetchException {
        long free = device.freeBytes(part.getParent());
        if (free >= 0 && free < asset.size() - done) {
            throw new FetchException(FetchException.Reason.NO_ROOM, "This device's own storage has no room for the rest of the download. Make some room and try again.");
        }
    }

    private static String sha256(Path file) throws IOException {
        MessageDigest md;
        try {
            md = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java and Android runtime has SHA-256", e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) >= 0; ) {
                md.update(buf, 0, n);
            }
        }
        return Sha1.hex(md.digest());
    }
}
