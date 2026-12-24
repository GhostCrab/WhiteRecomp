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
    private static final int SECTOR = 2048;

    /** A file in an archive: {@code code} is the game's own number for it in the list. */
    public record Entry(int code, long offset, int size, int packedSize, String path) {}

    private final Path data;
    private final List<Entry> entries;
    private final FileChannel channel;

    private GameArchive(Path data, List<Entry> entries) throws IOException {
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
        long at = entry.offset();
        while (stored.hasRemaining()) {
            int n = channel.read(stored, at + stored.position());
            if (n < 0) throw new EOFException(data.getFileName() + " ends inside " + entry.path());
        }
        if (entry.size() == entry.packedSize()) return stored.array();
        return inflate(stored.array(), 0, stored.position(), entry.size(), entry.path());
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }

    private static List<Entry> entries(byte[] list, Path data) throws IOException {
        String broken = "not a list of files: the one for " + data.getFileName();
        try {
            ByteBuffer b = ByteBuffer.wrap(list).order(ByteOrder.LITTLE_ENDIAN);
            int table = b.getInt(0);
            int chunks = b.getInt(4);
            int files = b.getInt(8);
            if (files < 0 || table < 12 + 8L * files || chunks < table || chunks > list.length) throw new IOException(broken);
            byte[][] names = new byte[(chunks - table) / 12][];
            List<Entry> entries = new ArrayList<>(files);
            for (int i = 0; i < files; i++) {
                int code = b.getInt(12 + 8 * i);
                int chunk = b.getShort(12 + 8 * i + 4) & 0xffff;
                int at = b.getShort(12 + 8 * i + 6) & 0xffff;
                if (names[chunk] == null) {
                    int info = table + 12 * chunk;
                    names[chunk] = inflate(list, chunks + b.getInt(info + 8), b.getInt(info + 4), b.getInt(info), broken);
                }
                int end = at;
                while (names[chunk][end] != 0) end++;
                String[] parts = new String(names[chunk], at, end - at, StandardCharsets.ISO_8859_1).split(":", 4);
                entries.add(new Entry(code, Long.parseLong(parts[0], 16) * SECTOR, Integer.parseInt(parts[1], 16), Integer.parseInt(parts[2], 16), parts[3]));
            }
            return entries;
        } catch (IndexOutOfBoundsException | NumberFormatException e) {
            throw new IOException(broken, e);
        }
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
