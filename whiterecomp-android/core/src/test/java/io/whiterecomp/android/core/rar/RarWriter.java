// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/**
 * Writes small RAR 5 archives for the tests, after the published format description (rarlab.com/technote.htm), since no free tool writes
 * RAR: a signature, a main header, one header and its data for each entry, and the end header. {@link RarBlocks} makes compressed data.
 */
final class RarWriter {
    static final int DIRECTORY = 1, MTIME = 2, CRC = 4, SIZE_UNKNOWN = 8;

    /** A file header's fields; the defaults are a stored file with a CRC32. */
    static final class File {
        String name;
        byte[] packed = new byte[0];
        long size;
        int fileFlags = CRC, headerFlags, crc, method, version, dictionary;
        boolean solid;
        byte[] extra = new byte[0];

        File method(int m) {
            method = m;
            return this;
        }

        File solid() {
            solid = true;
            return this;
        }

        File dictionary(int power) {
            dictionary = power;
            return this;
        }

        File size(long s) {
            size = s;
            return this;
        }

        File crc(int c) {
            crc = c;
            return this;
        }
    }

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    RarWriter() {
        this(0);
    }

    RarWriter(int archiveFlags) {
        out.writeBytes(new byte[] {0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00});
        header(1, 0, new byte[0], -1, vint(archiveFlags));
    }

    static File file(String name, byte[] content) {
        File f = new File();
        f.name = name;
        f.packed = content;
        f.size = content.length;
        f.crc = crc32(content);
        return f;
    }

    /** A compressed file (method 3) whose blocks are {@code packed} and whose content is {@code content}. */
    static File compressed(String name, byte[] packed, byte[] content) {
        File f = file(name, content).method(3);
        f.packed = packed;
        return f;
    }

    static int crc32(byte[] b) {
        CRC32 c = new CRC32();
        c.update(b);
        return (int) c.getValue();
    }

    RarWriter stored(String name, String content) {
        return add(file(name, content.getBytes(StandardCharsets.UTF_8)));
    }

    RarWriter directory(String name) {
        File f = file(name, new byte[0]);
        f.fileFlags = DIRECTORY;
        return add(f);
    }

    RarWriter add(File f) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(vint(f.fileFlags));
        body.writeBytes(vint(f.size));
        body.writeBytes(vint(0x20)); // attributes
        if ((f.fileFlags & CRC) != 0) body.writeBytes(le32(f.crc));
        body.writeBytes(vint(f.version | (f.solid ? 0x40 : 0) | f.method << 7 | f.dictionary << 10));
        body.writeBytes(vint(0)); // Windows
        byte[] name = f.name.getBytes(StandardCharsets.UTF_8);
        body.writeBytes(vint(name.length));
        body.writeBytes(name);
        header(2, f.headerFlags, f.extra, f.packed.length, body.toByteArray());
        out.writeBytes(f.packed);
        return this;
    }

    /** Any header: its type, flags, extra area, size of the data after it (or -1) and the fields of its type. */
    RarWriter header(int type, int flags, byte[] extra, long dataSize, byte[] fields) {
        ByteArrayOutputStream h = new ByteArrayOutputStream();
        h.writeBytes(vint(type));
        h.writeBytes(vint(flags | (extra.length > 0 ? 1 : 0) | (dataSize >= 0 ? 2 : 0)));
        if (extra.length > 0) h.writeBytes(vint(extra.length));
        if (dataSize >= 0) h.writeBytes(vint(dataSize));
        h.writeBytes(fields);
        h.writeBytes(extra);
        byte[] size = vint(h.size());
        CRC32 c = new CRC32();
        c.update(size);
        c.update(h.toByteArray());
        out.writeBytes(le32((int) c.getValue()));
        out.writeBytes(size);
        out.writeBytes(h.toByteArray());
        return this;
    }

    /** The archive, its end header written. */
    byte[] end() {
        header(5, 0, new byte[0], -1, vint(0));
        return out.toByteArray();
    }

    /** The archive as far as written, without an end. */
    byte[] unended() {
        return out.toByteArray();
    }

    static byte[] record(int type, byte[] data) {
        ByteArrayOutputStream r = new ByteArrayOutputStream();
        byte[] t = vint(type);
        r.writeBytes(vint(t.length + data.length));
        r.writeBytes(t);
        r.writeBytes(data);
        return r.toByteArray();
    }

    static byte[] vint(long v) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        do {
            int low = (int) (v & 0x7f);
            v >>>= 7;
            b.write(v != 0 ? low | 0x80 : low);
        } while (v != 0);
        return b.toByteArray();
    }

    static byte[] le32(int v) {
        return new byte[] {(byte) v, (byte) (v >>> 8), (byte) (v >>> 16), (byte) (v >>> 24)};
    }
}
