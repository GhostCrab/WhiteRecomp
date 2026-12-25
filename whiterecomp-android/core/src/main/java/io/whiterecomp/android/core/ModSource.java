// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What the Player picked, a file or a folder, as ModImport and the recognizers (ModKind.java) see it: files, each with a path inside and a
 * size. A ZIP is read by ZipSource, a folder on a path here, and a folder of Android's picker by the app's PickedModFolder.
 */
public interface ModSource extends Closeable {
    /**
     * @param path inside what was picked, with {@code /}
     * @param bytes how large it says it is; reading it gives that many, or fails
     */
    record Item(String path, long bytes) {
        /** The path in lower case: mods are made on Windows, where case says nothing. */
        String lower() {
            return path.toLowerCase(Locale.ROOT);
        }

        /** Whether the file's own name is {@code name}, in any case. */
        boolean named(String name) {
            String low = lower();
            return low.equals(name) || low.endsWith("/" + name);
        }
    }

    /** More than any mod has: a folder with more is not one, and isn't gone through to the end. */
    int MOST_ITEMS = 100_000;

    List<Item> items() throws IOException;

    InputStream open(Item item) throws IOException;

    /**
     * A file the Player picked, told by its first bytes.
     *
     * @param channel closed by {@link #close}
     * @throws ModRefused when it is no kind of file that can be read
     */
    static ModSource file(SeekableByteChannel channel) throws IOException {
        try {
            ByteBuffer start = ByteBuffer.allocate(4);
            channel.position(0);
            while (start.hasRemaining() && channel.read(start) >= 0) {}
            byte[] magic = start.array();
            if (magic[0] == 'P' && magic[1] == 'K') return ZipSource.read(channel);
            if (magic[0] == 'R' && magic[1] == 'a' && magic[2] == 'r' && magic[3] == '!') {
                throw new ModRefused("That is a RAR archive, which WhiteRecomp can't open yet. HD Fonts and GUI comes as one, and is added to the App in a later version.");
            }
            throw new ModRefused("That isn't a ZIP file. Pick the file as you got it from Nexus, or the folder you unpacked it into.");
        } catch (IOException e) {
            channel.close();
            throw e;
        }
    }

    /** A folder on a path. Links in it are left out: they lead elsewhere. */
    static ModSource folder(Path top) throws IOException {
        List<Item> items = new ArrayList<>();
        Files.walkFileTree(top, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (!attributes.isRegularFile()) return FileVisitResult.CONTINUE;
                if (items.size() >= MOST_ITEMS) throw new ModRefused("That folder holds too much to be a mod. Pick the mod's own folder.");
                items.add(new Item(top.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/"), attributes.size()));
                return FileVisitResult.CONTINUE;
            }
        });
        return new ModSource() {
            @Override
            public List<Item> items() {
                return items;
            }

            @Override
            public InputStream open(Item item) throws IOException {
                return Files.newInputStream(top.resolve(item.path()));
            }

            @Override
            public void close() {}
        };
    }

    /** Whether a path inside something picked names a place inside it, and nowhere else: no "..", nothing absolute, no drive letter. */
    static boolean safe(String path) {
        if (path.isEmpty() || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.indexOf('\0') >= 0) return false;
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        }
        return true;
    }
}
