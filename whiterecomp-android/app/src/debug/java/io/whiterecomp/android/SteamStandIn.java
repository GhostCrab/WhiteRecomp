// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.CloudFile;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import io.whiterecomp.android.core.steam.SteamToken;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A Steam that is a folder on the device, in the debug APK alone (SteamWay): its files are the ones on Steam Cloud, and their times
 * the dates that Steam has for them. It takes any account that the App says it is signed in to, and has nothing else.
 */
final class SteamStandIn implements SteamPort {
    /** For each connection, so that what the App shows meanwhile can be seen. */
    private static final long CONNECT_MILLIS = 1500;

    private final Path folder;

    SteamStandIn(Path folder) {
        this.folder = folder;
    }

    private static SteamException none() {
        return new SteamException(Kind.OTHER, "the stand-in for Steam has only saves");
    }

    private static SteamException failed(IOException e) {
        return new SteamException(Kind.OTHER, "the stand-in for Steam: " + e);
    }

    @Override
    public Connection connect() {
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
                try {
                    Thread.sleep(CONNECT_MILLIS);
                } catch (InterruptedException e) {
                    throw new SteamException(Kind.NO_CONNECTION, "interrupted");
                }
            }

            @Override
            public Ownership ownership(int app, int depot) {
                return Ownership.OWNED;
            }

            @Override
            public Depot depot(int app, int depot) throws SteamException {
                throw none();
            }

            @Override
            public Cloud cloud(int app, long device) {
                return new Folder();
            }

            @Override
            public void close() {}
        };
    }

    private final class Folder implements Cloud {
        @Override
        public List<CloudFile> files() throws SteamException {
            List<CloudFile> files = new ArrayList<>();
            try (DirectoryStream<Path> all = Files.newDirectoryStream(folder)) {
                for (Path p : all) {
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
