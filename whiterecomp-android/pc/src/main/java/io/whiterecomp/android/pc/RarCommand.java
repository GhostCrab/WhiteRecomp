// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.rar.RarArchive;
import io.whiterecomp.android.core.rar.RarEntry;
import io.whiterecomp.android.core.rar.RarSink;
import io.whiterecomp.android.core.rar.RarSource;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Tries the core's RAR reader on a real archive: {@code ./gradlew :pc:rar --args="archive.rar [folder]"}. Without a folder every file is
 * unpacked and checked and nothing written; with one, the files go there. A Mod's archive and what comes out of it stay outside the repo.
 */
public final class RarCommand {
    /** Takes bytes and keeps none. */
    private static final class Nowhere extends OutputStream {
        @Override
        public void write(int b) {}

        @Override
        public void write(byte[] b, int offset, int length) {}
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1 || args.length > 2) {
            System.err.println("usage: rar ARCHIVE [FOLDER]");
            System.exit(2);
        }
        Path file = Paths.get(args[0]);
        RarSource source = () -> Files.newInputStream(file);
        long begun = System.nanoTime();
        RarArchive archive = RarArchive.open(source);
        System.out.printf("%d entries, %d bytes unpacked, %d solid; listed in %.2f s%n", archive.entries().size(), archive.unpackedSize(),
            archive.entries().stream().filter(RarEntry::solid).count(), (System.nanoTime() - begun) / 1e9);
        long[] done = new long[1];
        RarSink sink = new RarSink() {
            @Override
            public OutputStream open(RarEntry entry) throws IOException {
                if (args.length < 2) return new Nowhere();
                Path to = Paths.get(args[1]).resolve(entry.name());
                Files.createDirectories(to.getParent());
                return Files.newOutputStream(to);
            }

            @Override
            public void complete(RarEntry entry) {
                done[0]++;
            }
        };
        begun = System.nanoTime();
        archive.extract(e -> true, sink, () -> false);
        double seconds = (System.nanoTime() - begun) / 1e9;
        System.out.printf("%d files unpacked, every checksum right, in %.1f s (%.0f MB/s)%n", done[0], seconds,
            archive.unpackedSize() / 1e6 / seconds);
    }
}
