// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.zip.Adler32;

/**
 * A zlib stream as Upstream's launcher makes it for the game's archives (mods.odin, zlib_compress): one fixed-Huffman
 * block, LZ77 with a 32 KiB window and at most 64 tries down a hash chain. Java's own Deflater would do for the game,
 * whose entries are a mix of kinds, but then an entry of a changed set couldn't be held against Upstream's byte for byte,
 * and a zone's list of files, which holds its entries' packed sizes, would differ with every compressor.
 */
public final class Zlib {
    private static final int WINDOW = 32768;
    private static final int HASHES = 1 << 15;
    private static final int TRIES = 64;
    private static final int[] LENGTH_BASE = {3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115,
            131, 163, 195, 227, 258};
    private static final int[] LENGTH_EXTRA = {0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0};
    private static final int[] DISTANCE_BASE = {1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025,
            1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577};
    private static final int[] DISTANCE_EXTRA = {0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13};

    private final ByteArrayOutputStream out;
    private long held;
    private int bits;

    private Zlib(int expected) {
        out = new ByteArrayOutputStream(expected);
    }

    public static byte[] compress(byte[] data) {
        return new Zlib(data.length / 2 + 16).deflate(data);
    }

    private byte[] deflate(byte[] data) {
        out.write(0x78);
        out.write(0x01);
        put(1, 1); // (the last block)
        put(1, 2); // (fixed Huffman codes)
        int[] head = new int[HASHES];
        int[] previous = new int[WINDOW];
        Arrays.fill(head, -1);
        int n = data.length;
        for (int i = 0; i < n; ) {
            int best = 0, distance = 0;
            if (i + 2 < n) {
                int candidate = head[hash(data, i)];
                for (int tries = 0; candidate >= 0 && i - candidate <= WINDOW - 1 && tries < TRIES; tries++) {
                    if (best == 0 || (i + best < n && data[candidate + best] == data[i + best])) {
                        int length = 0;
                        while (length < 258 && i + length < n && data[candidate + length] == data[i + length]) length++;
                        if (length > best) {
                            best = length;
                            distance = i - candidate;
                            if (length == 258) break;
                        }
                    }
                    int next = previous[candidate % WINDOW];
                    if (next >= candidate) break;
                    candidate = next;
                }
            }
            if (best >= 3) {
                int code = 28;
                while (LENGTH_BASE[code] > best) code--;
                literal(257 + code);
                put(best - LENGTH_BASE[code], LENGTH_EXTRA[code]);
                int distanceCode = 29;
                while (DISTANCE_BASE[distanceCode] > distance) distanceCode--;
                put(reverse(distanceCode, 5), 5);
                put(distance - DISTANCE_BASE[distanceCode], DISTANCE_EXTRA[distanceCode]);
                for (int k = 0; k < best; k++) insert(data, head, previous, i + k);
                i += best;
            } else {
                literal(data[i] & 0xff);
                insert(data, head, previous, i);
                i++;
            }
        }
        literal(256);
        if (bits > 0) out.write((int) (held & 0xff));
        Adler32 sum = new Adler32();
        sum.update(data);
        int value = (int) sum.getValue();
        for (int shift = 24; shift >= 0; shift -= 8) out.write(value >>> shift & 0xff);
        return out.toByteArray();
    }

    private static int hash(byte[] d, int i) {
        int mixed = (d[i] & 0xff) << 10 ^ (d[i + 1] & 0xff) << 5 ^ (d[i + 2] & 0xff);
        return (int) ((mixed & 0xffffffffL) * 2654435761L >>> 17) & (HASHES - 1); // (on 64 bits, as Upstream's int is)
    }

    private static void insert(byte[] data, int[] head, int[] previous, int i) {
        if (i + 2 >= data.length) return;
        int h = hash(data, i);
        previous[i % WINDOW] = head[h];
        head[h] = i;
    }

    private void put(int value, int count) {
        held |= (value & 0xffffffffL) << bits;
        bits += count;
        while (bits >= 8) {
            out.write((int) (held & 0xff));
            held >>>= 8;
            bits -= 8;
        }
    }

    private static int reverse(int value, int count) {
        int r = 0;
        for (int i = 0; i < count; i++) r = r << 1 | (value >>> i) & 1;
        return r;
    }

    /** The fixed code of a literal or a length, its most significant bit first. */
    private void literal(int value) {
        if (value < 144) put(reverse(0x30 + value, 8), 8);
        else if (value < 256) put(reverse(0x190 + value - 144, 9), 9);
        else if (value < 280) put(reverse(value - 256, 7), 7);
        else put(reverse(0xc0 + value - 280, 8), 8);
    }
}
