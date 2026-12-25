// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * An archive's list of files (the layout: {@link GameArchive}), read so that it can be written again with some entries at
 * other places. A chunk of names with no changed entry is written as it was, byte for byte; a changed one is made anew from
 * its entries' names, compressed as Upstream's launcher does it ({@link Zlib}). The game inflates a chunk into 0x2880 bytes,
 * and a name's place in it has 16 bits, so a list that would break either is refused.
 */
public final class ArchiveList {
    /** A file of the list: {@code name} is "sector:size:packed:path", the first three in hex. */
    public static final class Item {
        private final int code, chunk, at;
        private String name;
        private boolean changed;

        private Item(int code, int chunk, int at, String name) {
            this.code = code;
            this.chunk = chunk;
            this.at = at;
            this.name = name;
        }

        public int code() {
            return code;
        }

        public String name() {
            return name;
        }

        public String path() {
            String[] parts = name.split(":", 4);
            return parts.length == 4 ? parts[3] : "";
        }

        /** The entry as the archive holds it: where, unpacked and packed. */
        public GameArchive.Entry entry() throws IOException {
            String[] parts = name.split(":", 4);
            try {
                return new GameArchive.Entry(code, Long.parseLong(parts[0], 16) * GameArchive.SECTOR,
                        Integer.parseInt(parts[1], 16), Integer.parseInt(parts[2], 16), parts[3]);
            } catch (NumberFormatException | IndexOutOfBoundsException e) {
                throw new IOException("a file of a list can't be read: " + name, e);
            }
        }

        public void rename(String name) {
            this.name = name;
            changed = true;
        }
    }

    private static final int MOST_IN_A_CHUNK = 0x2880;

    private final List<Item> items;
    private final byte[][] chunks; // (each as it was, compressed)
    private final int[] sizes; // (unpacked)
    private final byte[] rest; // (anything after the chunks)

    private ArchiveList(List<Item> items, byte[][] chunks, int[] sizes, byte[] rest) {
        this.items = items;
        this.chunks = chunks;
        this.sizes = sizes;
        this.rest = rest;
    }

    public List<Item> items() {
        return items;
    }

    /** @param what the archive the list is of, for the words of a refusal */
    public static ArchiveList parse(byte[] list, String what) throws IOException {
        String broken = "not a list of files: the one for " + what;
        try {
            ByteBuffer b = ByteBuffer.wrap(list).order(ByteOrder.LITTLE_ENDIAN);
            int table = b.getInt(0);
            int start = b.getInt(4);
            int files = b.getInt(8);
            if (files < 0 || table < 12 + 8L * files || start < table || (start - table) % 12 != 0 || start > list.length) {
                throw new IOException(broken);
            }
            int count = (start - table) / 12;
            byte[][] packed = new byte[count][];
            byte[][] names = new byte[count][];
            int[] sizes = new int[count];
            int end = start;
            for (int c = 0; c < count; c++) {
                int size = b.getInt(table + 12 * c);
                int packedSize = b.getInt(table + 12 * c + 4);
                int at = start + b.getInt(table + 12 * c + 8);
                if (size < 0 || size > 1 << 24 || packedSize < 0 || at < start || packedSize > list.length - at) throw new IOException(broken);
                packed[c] = Arrays.copyOfRange(list, at, at + packedSize);
                names[c] = inflate(packed[c], size, broken);
                sizes[c] = size;
                end = Math.max(end, at + packedSize);
            }
            List<Item> items = new ArrayList<>(files);
            for (int i = 0; i < files; i++) {
                int code = b.getInt(12 + 8 * i);
                int chunk = b.getShort(12 + 8 * i + 4) & 0xffff;
                int at = b.getShort(12 + 8 * i + 6) & 0xffff;
                int to = at;
                while (names[chunk][to] != 0) to++;
                items.add(new Item(code, chunk, at, new String(names[chunk], at, to - at, StandardCharsets.ISO_8859_1)));
            }
            return new ArchiveList(items, packed, sizes, Arrays.copyOfRange(list, end, list.length));
        } catch (IndexOutOfBoundsException e) {
            throw new IOException(broken, e);
        }
    }

    public byte[] write() throws IOException {
        int count = chunks.length;
        boolean[] dirty = new boolean[count];
        for (Item item : items) if (item.changed) dirty[item.chunk] = true;
        ByteArrayOutputStream[] texts = new ByteArrayOutputStream[count];
        for (int c = 0; c < count; c++) texts[c] = new ByteArrayOutputStream();
        int[] places = new int[items.size()];
        for (int i = 0; i < places.length; i++) {
            Item item = items.get(i);
            places[i] = item.at;
            if (dirty[item.chunk]) {
                places[i] = texts[item.chunk].size();
                byte[] name = item.name.getBytes(StandardCharsets.ISO_8859_1);
                texts[item.chunk].write(name, 0, name.length);
                texts[item.chunk].write(0);
            }
            if (places[i] > 0xffff) throw new IOException("the list of files can't hold the changes: a name is too far in its part");
        }
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        ByteBuffer table = ByteBuffer.allocate(12 * count).order(ByteOrder.LITTLE_ENDIAN);
        for (int c = 0; c < count; c++) {
            int at = data.size();
            int size = sizes[c];
            byte[] packed = chunks[c];
            if (dirty[c]) {
                if (texts[c].size() > MOST_IN_A_CHUNK) throw new IOException("the list of files can't hold the changes: a part is too long");
                size = texts[c].size();
                packed = Zlib.compress(texts[c].toByteArray());
            }
            data.write(packed, 0, packed.length);
            table.putInt(size).putInt(packed.length).putInt(at);
        }
        int tableAt = 12 + 8 * items.size();
        ByteBuffer head = ByteBuffer.allocate(tableAt).order(ByteOrder.LITTLE_ENDIAN);
        head.putInt(tableAt).putInt(tableAt + 12 * count).putInt(items.size());
        for (int i = 0; i < places.length; i++) {
            head.putInt(items.get(i).code).putShort((short) items.get(i).chunk).putShort((short) places[i]);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(head.array(), 0, head.capacity());
        out.write(table.array(), 0, table.capacity());
        byte[] all = data.toByteArray();
        out.write(all, 0, all.length);
        out.write(rest, 0, rest.length);
        return out.toByteArray();
    }

    private static byte[] inflate(byte[] packed, int size, String broken) throws IOException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(packed);
            byte[] out = new byte[size];
            int at = 0;
            while (at < size) {
                int n = inflater.inflate(out, at, size - at);
                if (n == 0) throw new IOException(broken);
                at += n;
            }
            return out;
        } catch (DataFormatException e) {
            throw new IOException(broken, e);
        } finally {
            inflater.end();
        }
    }
}
