// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.CloudFile;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import io.whiterecomp.android.core.steam.SteamToken;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A Steam that is a folder on the device, in the debug APK alone (SteamWay): its files are the ones on Steam Cloud, and their times
 * the dates that Steam has for them. A folder {@code depot} in it is the game to download, as small as one likes. It takes any account that
 * the App says it is signed in to, and has nothing else. While there is a file {@code steam-stand-in-offline} beside the folder, it can't be reached.
 */
final class SteamStandIn implements SteamPort {
    /** For each connection, so that what the App shows meanwhile can be seen. */
    private static final long CONNECT_MILLIS = 1500;
    /** For each piece of the game, for the same reason. */
    private static final long CHUNK_MILLIS = 1500;
    private static final int CHUNK_BYTES = 1 << 20;

    private final Path folder;

    SteamStandIn(Path folder) {
        this.folder = folder;
    }

    private static SteamException none() {
        return new SteamException(Kind.OTHER, "the stand-in for Steam has only saves, and the game where it was given one");
    }

    private static SteamException failed(IOException e) {
        return new SteamException(Kind.OTHER, "the stand-in for Steam: " + e);
    }

    private void checkReached() throws SteamException {
        if (Files.exists(folder.resolveSibling(folder.getFileName() + "-offline"))) throw new SteamException(Kind.NO_CONNECTION, "the stand-in for Steam is offline");
    }

    @Override
    public Connection connect() throws SteamException {
        checkReached();
        return new Connection() {
            @Override
            public SteamToken signInByQr(Consumer<String> codes) throws SteamException {
                throw none();
            }

            @Override
            public SteamToken signInByPassword(String account, String password, Guard guard) throws SteamException {
                throw none();
            }

            @Override
            public void logOn(SteamToken token, int session) throws SteamException {
                sleep(CONNECT_MILLIS);
            }

            @Override
            public Ownership ownership(int app, int depot) {
                return Ownership.OWNED;
            }

            @Override
            public Depot depot(int app, int depot) throws SteamException {
                Path game = folder.resolve("depot");
                if (!Files.isDirectory(game)) throw none();
                try {
                    return new Game(game);
                } catch (IOException e) {
                    throw failed(e);
                }
            }

            @Override
            public Cloud cloud(int app, long device) {
                return new Folder();
            }

            @Override
            public void close() {}
        };
    }

    private static void sleep(long millis) throws SteamException {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            throw new SteamException(Kind.NO_CONNECTION, "interrupted");
        }
    }

    /** The files of a folder, in pieces as Steam has them. Each is read once for its list, which takes a moment for large ones. */
    private final class Game implements Depot {
        private final List<DepotFile> files = new ArrayList<>();
        private final Map<String, Path> from = new HashMap<>(); // (where each piece is, by its SHA-1)

        Game(Path game) throws IOException {
            for (Path p : Folders.walk(game)) {
                if (!Files.isRegularFile(p)) continue;
                List<DepotFile.Chunk> chunks = new ArrayList<>();
                long size = Files.size(p);
                for (long at = 0; at < size; at += CHUNK_BYTES) {
                    String sha1 = Sha1.of(read(p, at, (int) Math.min(size - at, CHUNK_BYTES)));
                    chunks.add(new DepotFile.Chunk(sha1, at, (int) Math.min(size - at, CHUNK_BYTES)));
                    from.put(sha1, p);
                }
                files.add(new DepotFile(game.relativize(p).toString(), size, size == 0 ? "" : Sha1.of(p, n -> {}), chunks));
            }
        }

        private byte[] read(Path file, long at, int size) throws IOException {
            byte[] piece = new byte[size];
            try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
                in.seek(at);
                in.readFully(piece);
            }
            return piece;
        }

        @Override
        public List<DepotFile> files() {
            return files;
        }

        @Override
        public byte[] chunk(DepotFile.Chunk chunk) throws SteamException {
            sleep(CHUNK_MILLIS);
            checkReached();
            try {
                return read(from.get(chunk.sha1()), chunk.offset(), chunk.size());
            } catch (IOException e) {
                throw failed(e);
            }
        }

        @Override
        public void close() {}
    }

    private final class Folder implements Cloud {
        @Override
        public List<CloudFile> files() throws SteamException {
            List<CloudFile> files = new ArrayList<>();
            try (DirectoryStream<Path> all = Files.newDirectoryStream(folder)) {
                for (Path p : all) {
                    if (Files.isDirectory(p)) continue; // (the game to download)
                    byte[] bytes = Files.readAllBytes(p);
                    files.add(new CloudFile(p.getFileName().toString(), bytes.length, Sha1.of(bytes), Files.getLastModifiedTime(p).toMillis()));
                }
            } catch (IOException e) {
                throw failed(e);
            }
            return files;
        }

        @Override
        public byte[] download(CloudFile file) throws SteamException {
            try {
                return Files.readAllBytes(folder.resolve(file.name()));
            } catch (IOException e) {
                throw failed(e);
            }
        }

        @Override
        public void upload(String name, byte[] bytes, long changedAt) throws SteamException {
            try {
                Files.write(folder.resolve(name), bytes);
                Files.setLastModifiedTime(folder.resolve(name), FileTime.fromMillis(changedAt));
            } catch (IOException e) {
                throw failed(e);
            }
        }
    }
}
