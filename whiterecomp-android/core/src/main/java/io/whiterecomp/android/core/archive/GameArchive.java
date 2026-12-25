// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import java.io.Closeable;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * One of the game's archives with its list of files, read entry by entry: the game's files are only read. The shaders are found through it
 * ({@code GameShaders}); a Mod that changes entries will write lists of the same layout, which is why an {@link Entry} keeps its list's code.
 *
 * <p>The layout (docs/upstream-touchpoints.md, "The game's archives"), numbers little-endian: a list begins with the place of its chunk
 * table, the place of its chunks and the number of files. A record of 8 bytes for each file follows: a code of the game's, the chunk its
 * name is in and the place in it, 16 bits each. The chunk table has 12 bytes for each chunk: its size unpacked, its size packed and its place
 * among the chunks, which are zlib streams of names ending in a zero byte. A name is {@code sector:size:packed:path}, the first three in hex;
 * the entry lies at sector times 2048 in the archive, packed with zlib where the two sizes differ.
 */
public final class GameArchive implements Closeable {
    static final int SECTOR = 2048;

    /** A file in an archive: {@code code} is the game's own number for it in the list. */
    public record Entry(int code, long offset, int size, int packedSize, String path) {}

    private final Path data;
    private final List<Entry> entries;
    private final FileChannel channel;
    private final FileChannel added; // (a changed set's extension, or null)
    private long base, end; // (what of the archive's places the extension holds)

    private GameArchive(Path data, List<Entry> entries) throws IOException {
        this.added = null;
        this.data = data;
        this.entries = entries;
        this.channel = FileChannel.open(data, StandardOpenOption.READ);
    }

    /** The archive at {@code data}, whose list of files is {@code list}. */
    public static GameArchive open(byte[] list, Path data) throws IOException {
        return new GameArchive(data, entries(list, data));
    }

    /** The same, its list read from a file. */
    public static GameArchive open(Path list, Path data) throws IOException {
        return open(Files.readAllBytes(list), data);
    }

    private GameArchive(Path data, List<Entry> entries, Path extension) throws IOException {
        this.data = data;
        this.entries = entries;
        this.channel = FileChannel.open(data, StandardOpenOption.READ);
        this.added = FileChannel.open(extension, StandardOpenOption.READ);
        ByteBuffer head = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        fill(added, head, 0, "the head of " + extension.getFileName());
        base = head.getLong(8);
        if (!new String(head.array(), 0, 8, StandardCharsets.US_ASCII).equals("XRCEXT01") || base != channel.size()) {
            close();
            throw new IOException(extension.getFileName() + " isn't this archive's");
        }
        end = base + added.size() - 16;
    }

    /**
     * A changed set read back as the Runtime does it: {@code list} is the set's, and the places beyond the archive's end are
     * in {@code extension}, a file {@code XRCEXT01}, the archive's size, and then the bytes from that place on. The game never
     * needs this; the tests and the comparison with Upstream's launcher do.
     */
    public static GameArchive open(byte[] list, Path data, Path extension) throws IOException {
        return new GameArchive(data, entries(list, data), extension);
    }

    public Path data() {
        return data;
    }

    /** In the list's order. */
    public List<Entry> entries() {
        return entries;
    }

    /** The entry, unpacked. An {@link IOException} when the archive doesn't hold it whole. */
    public byte[] read(Entry entry) throws IOException {
        ByteBuffer stored = ByteBuffer.allocate(entry.packedSize());
        if (added != null && entry.offset() >= base) {
            if (entry.offset() + entry.packedSize() > end) throw new EOFException("the added entries end inside " + entry.path());
            fill(added, stored, 16 + entry.offset() - base, entry.path());
        } else {
            fill(channel, stored, entry.offset(), entry.path());
        }
        return unpacked(stored.array(), entry);
    }

    /** An entry's content, from its bytes as the archive holds them. */
    public static byte[] unpacked(byte[] stored, Entry entry) throws IOException {
        if (entry.size() == entry.packedSize()) return stored;
        return inflate(stored, 0, stored.length, entry.size(), entry.path());
    }

    private void fill(FileChannel from, ByteBuffer into, long at, String what) throws IOException {
        while (into.hasRemaining()) {
            int n = from.read(into, at + into.position());
            if (n < 0) throw new EOFException(data.getFileName() + " ends inside " + what);
        }
    }

    @Override
    public void close() throws IOException {
        channel.close();
        if (added != null) added.close();
    }

    private static List<Entry> entries(byte[] list, Path data) throws IOException {
        String what = String.valueOf(data.getFileName());
        List<ArchiveList.Item> items = ArchiveList.parse(list, what).items();
        List<Entry> entries = new ArrayList<>(items.size());
        for (ArchiveList.Item item : items) entries.add(item.entry());
        return entries;
    }

    private static byte[] inflate(byte[] packed, int from, int length, int size, String what) throws IOException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed, from, length);
            byte[] out = new byte[size];
            int at = 0;
            while (at < size) {
                int n = inflater.inflate(out, at, size - at);
                if (n == 0) throw new IOException("cut short: " + what);
                at += n;
            }
            return out;
        } catch (DataFormatException e) {
            throw new IOException("can't be unpacked: " + what, e);
        } finally {
            inflater.end();
        }
    }
}
