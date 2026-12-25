// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * The folder beside a Mod's place into which a recognizer (ModKind.java) unpacks: every file the import writes goes through here, so that
 * none lands outside the folder, and together they are never more than was checked for. ModImport moves the folder into place when all
 * is written.
 */
final class ModStaging {
    /** Looked at between the pieces of a file: it throws when the import is to end. */
    interface Check {
        void go() throws IOException;
    }

    private final Path folder;
    private final long most;
    private final Check check;
    private final ModImport.Progress progress;
    private long written;

    ModStaging(Path folder, long most, Check check, ModImport.Progress progress) {
        this.folder = folder;
        this.most = most;
        this.check = check;
        this.progress = progress;
    }

    void write(String name, byte[] bytes) throws IOException {
        write(name, new ByteArrayInputStream(bytes), bytes.length);
    }

    /**
     * A file of exactly {@code bytes}, on the storage once this returns.
     *
     * @param name its path in the folder, with {@code /}
     */
    void write(String name, InputStream in, long bytes) throws IOException {
        if (!ModSource.safe(name)) throw new ModRefused("A name in that mod leads out of its place. It was left alone.");
        if (bytes > most - written) throw new ModRefused("That mod holds more than it says. It was left alone.");
        Path file = folder.resolve(name);
        Files.createDirectories(file.getParent());
        long mine = 0;
        try (FileChannel out = FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            byte[] piece = new byte[1 << 17];
            for (int n; (n = in.read(piece)) >= 0; ) {
                check.go();
                mine += n;
                if (mine > bytes) throw new ModRefused("That mod holds more than it says. It was left alone.");
                for (ByteBuffer b = ByteBuffer.wrap(piece, 0, n); b.hasRemaining(); ) out.write(b);
                written += n;
                progress.at(written, most);
            }
            out.force(true);
        }
        if (mine != bytes) throw new ModRefused("That mod is incomplete or damaged. Download it again.");
    }
}
