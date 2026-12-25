// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Builds the compressed data of an entry by hand, block by block, as the format's version 5.0 lays it out: a block header, the
 * Huffman tables when the block brings new ones, then symbols. The tables give every symbol of an alphabet the same length unless a test
 * says otherwise, so the codes are the symbols' own numbers.
 */
final class RarBlocks {
    static final int LITERALS = 306, DISTANCES = 64, LOW = 16, LENGTHS = 44;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final List<Boolean> bits = new ArrayList<>();
    private boolean tables;
    /** The code lengths in use, kept from block to block as the decoder keeps them. */
    final int[] literalLengths = filled(LITERALS, 9), distanceLengths = filled(DISTANCES, 6), lowLengths = filled(LOW, 4),
        repeatLengths = filled(LENGTHS, 6);

    static int[] filled(int n, int v) {
        int[] a = new int[n];
        Arrays.fill(a, v);
        return a;
    }

    /** Writes the tables in use into this block. */
    RarBlocks tables() {
        tables = true;
        for (int i = 0; i < 20; i++) put(5, 4); // the lengths of the code that the tables are written in
        for (int[] table : new int[][] {literalLengths, distanceLengths, lowLengths, repeatLengths}) {
            int i = 0;
            while (i < table.length) {
                int run = 1;
                while (i + run < table.length && table[i + run] == table[i]) run++;
                if (table[i] == 0 && run >= 11) { // symbol 19: 11 and up zeros, 7 bits
                    run = Math.min(run, 138);
                    put(19, 5);
                    put(run - 11, 7);
                } else if (table[i] == 0 && run >= 3) { // symbol 18: 3 to 10 zeros
                    run = Math.min(run, 10);
                    put(18, 5);
                    put(run - 3, 3);
                } else if (i > 0 && table[i - 1] == table[i] && run >= 3) { // symbol 16: the one before, 3 to 10 times
                    run = Math.min(run, 10);
                    put(16, 5);
                    put(run - 3, 3);
                } else {
                    run = 1;
                    put(table[i], 5);
                }
                i += run;
            }
        }
        return this;
    }

    RarBlocks literal(int b) {
        symbol(literalLengths, b & 0xff);
        return this;
    }

    RarBlocks literals(String s) {
        for (char c : s.toCharArray()) literal(c);
        return this;
    }

    RarBlocks literals(byte[] s) {
        for (byte b : s) literal(b);
        return this;
    }

    /** A match of {@code length} bytes, {@code distance} back. The format adds to the length of a far one by itself. */
    RarBlocks match(int length, long distance) {
        int coded = length - (distance > 0x100 ? 1 : 0) - (distance > 0x2000 ? 1 : 0) - (distance > 0x40000 ? 1 : 0);
        int[] l = lengthCode(coded);
        symbol(literalLengths, 262 + l[0]);
        if (l[1] > 0) put(l[2], l[1]);
        long d = distance - 1;
        if (d < 4) {
            symbol(distanceLengths, (int) d);
            return this;
        }
        int width = 63 - Long.numberOfLeadingZeros(d) - 1; // the bits below the top two
        int slot = 2 * width + 2 + (int) ((d >>> width) & 1);
        long rest = d & ((1L << width) - 1);
        symbol(distanceLengths, slot);
        if (width >= 4) {
            if (width > 4) put((int) (rest >>> 4), width - 4);
            symbol(lowLengths, (int) (rest & 15));
        } else {
            put((int) rest, width);
        }
        return this;
    }

    /** The last match again. */
    RarBlocks again() {
        symbol(literalLengths, 257);
        return this;
    }

    /** A match at one of the last four distances, the latest at {@code which} 0. */
    RarBlocks cached(int which, int length) {
        symbol(literalLengths, 258 + which);
        int[] l = lengthCode(length);
        symbol(repeatLengths, l[0]);
        if (l[1] > 0) put(l[2], l[1]);
        return this;
    }

    /** A filter over {@code length} bytes that begin {@code start} bytes after the place written now. */
    RarBlocks filter(int start, int length, int type, int channels) {
        symbol(literalLengths, 256);
        number(start);
        number(length);
        put(type, 3);
        if (type == 0) put(channels - 1, 5);
        return this;
    }

    private void number(int v) {
        int bytes = v >>> 24 != 0 ? 4 : v >>> 16 != 0 ? 3 : v >>> 8 != 0 ? 2 : 1;
        put(bytes - 1, 2);
        for (int i = 0; i < bytes; i++) put((v >>> (8 * i)) & 0xff, 8);
    }

    private static int[] lengthCode(int length) { // {code, extra bits, their value}
        int v = length - 2;
        if (v < 8) return new int[] {v, 0, 0};
        int width = 31 - Integer.numberOfLeadingZeros(v) - 2;
        return new int[] {4 * (width + 1) + ((v >>> width) & 3), width, v & ((1 << width) - 1)};
    }

    private void symbol(int[] lengths, int symbol) { // canonical Huffman: shorter codes first, then by symbol
        int code = 0;
        for (int length = 1; length <= 15; length++) {
            for (int s = 0; s < lengths.length; s++) {
                if (lengths[s] != length) continue;
                if (s == symbol) {
                    put(code, length);
                    return;
                }
                code++;
            }
            code <<= 1;
        }
        throw new AssertionError("no code for " + symbol);
    }

    void put(int value, int count) {
        for (int i = count - 1; i >= 0; i--) bits.add((value >>> i & 1) != 0);
    }

    /** Ends the block begun; {@code last} says that the file ends with it. */
    RarBlocks block(boolean last) {
        int size = (bits.size() + 7) / 8;
        int inLast = bits.size() - (size - 1) * 8;
        int count = size > 0xffff ? 2 : size > 0xff ? 1 : 0;
        int flags = ((inLast - 1) & 7) | count << 3 | (last ? 0x40 : 0) | (tables ? 0x80 : 0);
        int check = 0x5A ^ flags;
        for (int i = 0; i <= count; i++) check ^= (size >>> (8 * i)) & 0xff;
        out.write(flags);
        out.write(check);
        for (int i = 0; i <= count; i++) out.write((size >>> (8 * i)) & 0xff);
        for (int i = 0; i < size; i++) {
            int b = 0;
            for (int j = 0; j < 8; j++) b = b << 1 | (i * 8 + j < bits.size() && bits.get(i * 8 + j) ? 1 : 0);
            out.write(b);
        }
        bits.clear();
        tables = false;
        return this;
    }

    /** The data so far; the next file's starts empty, with the same tables. */
    byte[] take() {
        byte[] b = out.toByteArray();
        out.reset();
        return b;
    }
}
