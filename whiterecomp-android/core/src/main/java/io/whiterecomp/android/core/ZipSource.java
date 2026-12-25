// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * A ZIP, read from a channel: a file that the Player picked is a document without a path, which java.util.zip.ZipFile can't open. Its
 * directory at the end says what is in it, so a ZIP that was cut short isn't one. An archive with a name that leads out of its place, or with
 * a link, is refused whole. Each entry is held against what the directory says of it: no more bytes than that come out, and at the end
 * their number and checksum must be right. ZIP64 (over 4 GB) isn't read: no mod that is imported from a ZIP is that large.
 */
final class ZipSource implements ModSource {
    private record Entry(long at, long packed, int method, int crc) {}

    private static final String BROKEN = "That ZIP file is incomplete or damaged. Download it again.";
    private static final String UNSAFE = "That ZIP file is not safe: a name in it leads out of its place. It was left alone.";

    private final SeekableByteChannel channel;
    private final List<Item> items = new ArrayList<>();
    private final Map<Item, Entry> entries = new LinkedHashMap<>();

    private ZipSource(SeekableByteChannel channel) {
        this.channel = channel;
    }

    static ZipSource read(SeekableByteChannel channel) throws IOException {
        ZipSource zip = new ZipSource(channel);
        zip.directory();
        return zip;
    }

    private void directory() throws IOException {
        long size = channel.size();
        int tail = (int) Math.min(size, 22 + 65535);
        ByteBuffer end = bytes(size - tail, tail);
        int at = tail - 22;
        while (at >= 0 && end.getInt(at) != 0x06054b50) at--;
        if (at < 0) throw new ModRefused(BROKEN);
        int count = end.getShort(at + 10) & 0xffff;
        long length = end.getInt(at + 12) & 0xffffffffL;
        long start = end.getInt(at + 16) & 0xffffffffL;
        if (count == 0xffff || start == 0xffffffffL) throw new ModRefused("That ZIP file is too large to be read. Unpack it and pick the folder.");
        if (start + length > size || length > 64 << 20) throw new ModRefused(BROKEN);
        ByteBuffer directory = bytes(start, (int) length);
        for (int i = 0, p = 0; i < count; i++) {
            if (p + 46 > length || directory.getInt(p) != 0x02014b50) throw new ModRefused(BROKEN);
            int madeBy = directory.get(p + 5);
            int flags = directory.getShort(p + 8);
            int method = directory.getShort(p + 10);
            int crc = directory.getInt(p + 16);
            long packed = directory.getInt(p + 20) & 0xffffffffL;
            long unpacked = directory.getInt(p + 24) & 0xffffffffL;
            int nameLength = directory.getShort(p + 28) & 0xffff;
            int extra = directory.getShort(p + 30) & 0xffff;
            int comment = directory.getShort(p + 32) & 0xffff;
            int attributes = directory.getInt(p + 38);
            long header = directory.getInt(p + 42) & 0xffffffffL;
            if (p + 46 + nameLength > length) throw new ModRefused(BROKEN);
            byte[] raw = new byte[nameLength];
            for (int k = 0; k < nameLength; k++) raw[k] = directory.get(p + 46 + k);
            String name = new String(raw, StandardCharsets.UTF_8);
            p += 46 + nameLength + extra + comment;
            if (madeBy == 3 && (attributes >>> 16 & 0170000) == 0120000) throw new ModRefused(UNSAFE); // (a Unix link)
            boolean folder = name.endsWith("/");
            if (!ModSource.safe(folder ? name.substring(0, name.length() - 1) : name)) throw new ModRefused(UNSAFE);
            if (folder) continue;
            if ((flags & 1) != 0 || method != 0 && method != 8) throw new ModRefused("That ZIP file has a kind of packing that can't be read. Unpack it and pick the folder.");
            Item item = new Item(name, unpacked, String.format("%08x", crc));
            if (entries.put(item, new Entry(header, packed, method, crc)) != null) throw new ModRefused(BROKEN);
            items.add(item);
        }
    }

    private ByteBuffer bytes(long at, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
        channel.position(at);
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) throw new ModRefused(BROKEN);
        }
        ((Buffer) buffer).flip(); // (Android 10 has ByteBuffer.flip as Buffer's alone)
        return buffer;
    }

    @Override
    public List<Item> items() {
        return items;
    }

    @Override
    public InputStream open(Item item) throws IOException {
        Entry entry = entries.get(item);
        ByteBuffer local = bytes(entry.at, 30);
        if (local.getInt(0) != 0x04034b50) throw new ModRefused(BROKEN);
        long data = entry.at + 30 + (local.getShort(26) & 0xffff) + (local.getShort(28) & 0xffff);
        if (data + entry.packed > channel.size()) throw new ModRefused(BROKEN);
        return new Unpacking(item.bytes(), entry, data);
    }

    /** One entry's bytes. The channel is moved before each of its own reads, so that two can be open. */
    private final class Unpacking extends InputStream {
        private final long declared;
        private final Entry entry;
        private final Inflater inflater;
        private final CRC32 crc = new CRC32();
        private final ByteBuffer in = ByteBuffer.allocate(1 << 16);
        private long at; // (in the archive)
        private long left; // (of the packed bytes)
        private long out;
        private boolean over;

        Unpacking(long declared, Entry entry, long data) {
            this.declared = declared;
            this.entry = entry;
            this.inflater = entry.method == 8 ? new Inflater(true) : null;
            at = data;
            left = entry.packed;
            ((Buffer) in).limit(0); // (nothing read yet)
        }

        /** The next of the packed bytes, into {@code in}; false when there are none. */
        private boolean fill() throws IOException {
            if (left == 0) return false;
            ((Buffer) in).clear();
            ((Buffer) in).limit((int) Math.min(left, in.capacity()));
            channel.position(at);
            int n = channel.read(in);
            if (n <= 0) throw new ModRefused(BROKEN);
            at += n;
            left -= n;
            ((Buffer) in).flip();
            return true;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (over) return -1;
            int n;
            if (inflater == null) {
                if (!in.hasRemaining() && !fill()) return end();
                n = Math.min(len, in.remaining());
                in.get(b, off, n);
            } else {
                try {
                    while ((n = inflater.inflate(b, off, len)) == 0) {
                        if (inflater.finished()) return end();
                        if (!inflater.needsInput() || !fill()) throw new ModRefused(BROKEN);
                        inflater.setInput(in.array(), 0, in.limit());
                    }
                } catch (DataFormatException e) {
                    throw new ModRefused(BROKEN);
                }
            }
            out += n;
            if (out > declared) throw new ModRefused(BROKEN);
            crc.update(b, off, n);
            return n;
        }

        private int end() throws IOException {
            over = true;
            if (out != declared || (int) crc.getValue() != entry.crc) throw new ModRefused(BROKEN);
            return -1;
        }

        @Override
        public void close() {
            if (inflater != null) inflater.end();
        }
    }

    @Override
    public void close() throws IOException {
        channel.close();
    }
}
