// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
import java.util.function.BooleanSupplier;

/**
 * What the Player picked, a file or a folder, as ModImport and the recognizers (ModKind.java) see it: files, each with a path inside and a
 * size. A ZIP is read by ZipSource, a folder on a path here, and a folder of Android's picker by the app's PickedModFolder.
 */
public interface ModSource extends Closeable {
    /**
     * @param path inside what was picked, with {@code /}
     * @param bytes how large it says it is; reading it gives that many, or fails
     * @param check what tells its content apart from another of the same size, as far as the source says: an archive's checksum, a
     *        folder's time of change; empty where it says nothing
     */
    record Item(String path, long bytes, String check) {
        Item(String path, long bytes) {
            this(path, bytes, "");
        }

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

    /** Whether {@link #open} gives any file by itself, so that a copy of a large one that broke off can go on inside it. */
    default boolean opens() {
        return true;
    }

    /** The folder's own path, where this is one that the App reads by its path: one that could be moved whole. */
    default Path folderPath() {
        return null;
    }

    /** Where {@link #copy} puts the files. */
    interface Target {
        OutputStream open(Item item) throws IOException;

        /** The file opened last was closed, and every byte of it came out as the source has it. */
        void complete(Item item) throws IOException;
    }

    /**
     * The files of {@code wanted}, in the source's own order, into {@code target}. An archive that unpacks its files one after another
     * (RarModSource) does it in one go.
     */
    default void copy(List<Item> wanted, Target target, BooleanSupplier cancelled) throws IOException {
        byte[] piece = new byte[1 << 17];
        for (Item item : wanted) {
            try (InputStream in = open(item); OutputStream out = target.open(item)) {
                for (int n; (n = in.read(piece)) >= 0; ) out.write(piece, 0, n);
            }
            target.complete(item);
        }
    }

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
            if (magic[0] == 'R' && magic[1] == 'a' && magic[2] == 'r' && magic[3] == '!') return RarModSource.read(channel);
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
                items.add(new Item(top.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/"), attributes.size(),
                        "m" + attributes.lastModifiedTime().toMillis()));
                return FileVisitResult.CONTINUE;
            }
        });
        return new ModSource() {
            @Override
            public List<Item> items() {
                return items;
            }

            @Override
            public Path folderPath() {
                return top;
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
        if (path.isEmpty() || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.chars().anyMatch(c -> c < ' ')) return false;
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        }
        return true;
    }
}
