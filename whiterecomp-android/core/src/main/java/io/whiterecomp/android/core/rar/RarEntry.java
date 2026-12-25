// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.io.IOException;
import java.io.InputStream;

/** One entry of an archive as its header names it. */
public final class RarEntry {
    public enum Kind {
        FILE,
        DIRECTORY,
        /** A symbolic link or a junction: it is listed, and never made. */
        LINK
    }

    private final String name;
    private final Kind kind;
    private final long size;
    final long packedSize;
    final Integer crc32;
    final byte[] blake2sp;
    final int method;
    final long dictionary;
    final boolean solid;

    RarEntry(String name, Kind kind, long size, long packedSize, Integer crc32, byte[] blake2sp, int method, long dictionary, boolean solid) {
        this.name = name;
        this.kind = kind;
        this.size = size;
        this.packedSize = packedSize;
        this.crc32 = crc32;
        this.blake2sp = blake2sp;
        this.method = method;
        this.dictionary = dictionary;
        this.solid = solid;
    }

    /**
     * The path in the archive, its parts divided by "/": relative, and no part is empty, "." or "..". Two entries may carry names that
     * differ only in their letters' case, which Android's shared storage takes for one.
     */
    public String name() {
        return name;
    }

    public Kind kind() {
        return kind;
    }

    /** The unpacked size in bytes, as the header says it: {@link RarArchive#extract} never writes more. */
    public long size() {
        return size;
    }

    /** Whether it is packed against the files before it, so that they are unpacked to reach it. */
    public boolean solid() {
        return solid;
    }

    /** The archive's checksum of the file, as "crc32:" or "blake2sp:" and hex; null for a folder or a link. */
    public String checksum() {
        if (kind != Kind.FILE) return null;
        if (blake2sp == null) return "crc32:" + String.format("%08x", crc32);
        StringBuilder s = new StringBuilder("blake2sp:");
        for (byte b : blake2sp) s.append(String.format("%02x", b));
        return s.toString();
    }

    /**
     * Whether {@code in} holds exactly this file, by its size and checksum: what an import that goes on after a break asks of a file
     * that is there already. Reads at most one byte more than the file's size, and leaves the stream open.
     */
    public boolean isContent(InputStream in) throws IOException {
        if (kind != Kind.FILE) return false;
        Checksum sum = new Checksum(this);
        byte[] buffer = new byte[1 << 16];
        long left = size;
        for (int n; (n = in.read(buffer)) >= 0; ) {
            if (n > left) return false;
            sum.update(buffer, 0, n);
            left -= n;
        }
        return left == 0 && sum.fits();
    }

    @Override
    public String toString() {
        return name;
    }
}
