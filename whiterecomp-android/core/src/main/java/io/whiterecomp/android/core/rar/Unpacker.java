// SPDX-License-Identifier: GPL-3.0-or-later
/*
 * The decompression of RAR 5 (the block format, its Huffman tables, the distances and lengths, the filters) is written after
 * libarchive's reader, libarchive/archive_read_support_format_rar5.c of libarchive 3.8.1, under its license:
 *
 * Copyright (c) 2018 Grzegorz Antoniak (http://antoniak.org)
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 * 1. Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in the
 *    documentation and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE AUTHOR(S) ``AS IS'' AND ANY EXPRESS OR
 * IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE AUTHOR(S) BE LIABLE FOR ANY DIRECT, INDIRECT,
 * INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT
 * NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF
 * THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package io.whiterecomp.android.core.rar;

import static io.whiterecomp.android.core.rar.RarException.Reason.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Turns the data of one archive's files back into their bytes, one file after another. A compressed file is a row of blocks, each a
 * run of Huffman codes: a byte as it is, a copy of bytes written before, or a filter to apply to a stretch of what comes. The window
 * holds the last bytes written, for the copies to reach; what a solid file leaves in it, and its tables, the next one goes on from.
 *
 * <p>No file gets a byte more than its header says, a copy reaches only what was written, and data that says anything else ends in a
 * {@link RarException}.
 */
final class Unpacker {
    private static final int LITERALS = 306, DISTANCES = 64, LOW = 16, LENGTHS = 44;
    private static final int MAX_FILTER = 4 << 20;
    private static final int MAX_FILTERS = 8192;
    private static final int CHUNK = 1 << 20;

    private record Filter(long start, int length, int type, int channels) {}

    private final BooleanSupplier cancelled;
    private final byte[] copy = new byte[1 << 16];

    private byte[] window = new byte[0];
    private int mask;
    /** Bytes written into the window since the solid group began. */
    private long written;
    private boolean begun;
    private final int[] distances = new int[4];
    private int lastLength;
    private Huffman literals, offsets, low, lengths;

    // the block being decoded
    private byte[] block = new byte[1 << 16];
    private long bit, bits;

    // the file being unpacked
    private RarEntry entry;
    private OutputStream out;
    private Checksum checksum;
    /** {@link #written} at the file's first byte, and at the first byte not yet given out. */
    private long start, given;
    private long due;
    private final List<Filter> filters = new ArrayList<>();
    private byte[] filtered = new byte[0];
    private byte[] changed = new byte[0];

    Unpacker(BooleanSupplier cancelled) {
        this.cancelled = cancelled;
    }

    /** The window's size for at most {@code bytes}: the power of two at or above it, 128 KiB at least. */
    static long windowFor(long bytes) {
        long size = 128 << 10;
        while (size < bytes && size < RarArchive.MAX_DICTIONARY) size <<= 1;
        return size;
    }

    /** The file whose header {@code headers} stands at, into {@code out}, or nowhere when that is null; checked either way. */
    void unpack(RarEntry entry, Headers headers, long windowSize, OutputStream out) throws IOException {
        this.entry = entry;
        this.out = out;
        this.checksum = new Checksum(entry);
        if (entry.method == 0) stored(headers);
        else compressed(headers, (int) windowSize);
        if (!checksum.fits()) throw new RarException(CHECKSUM, entry.name(), "not what the archive says");
    }

    private void stored(Headers headers) throws IOException {
        for (long left = entry.size(); left > 0; ) {
            stopIfAsked();
            int n = headers.stream().read(copy, 0, (int) Math.min(left, copy.length));
            if (n < 0) throw broken("cut off");
            headers.used(n);
            emit(copy, 0, n);
            left -= n;
        }
    }

    private void compressed(Headers headers, int windowSize) throws IOException {
        if (!entry.solid) {
            if (window.length < windowSize) {
                window = new byte[0]; // (the old one goes before the new one is made)
                window = new byte[windowSize];
            }
            mask = windowSize - 1;
            written = 0;
            Arrays.fill(distances, 0);
            lastLength = 0;
            literals = null;
            begun = true;
        } else if (!begun) {
            throw broken("solid, with nothing before it");
        }
        start = given = written;
        filters.clear();
        due = written + step();

        long left = entry.packedSize;
        boolean last = false;
        while (!last) {
            stopIfAsked();
            int flags = byteOf(headers, left--);
            int check = byteOf(headers, left--);
            int sizeBytes = ((flags >> 3) & 7) + 1;
            if (sizeBytes > 3) throw broken("a block's header");
            int size = 0;
            for (int i = 0; i < sizeBytes; i++) size |= byteOf(headers, left--) << (8 * i);
            if ((0x5A ^ flags ^ (size & 0xff) ^ (size >> 8 & 0xff) ^ (size >> 16 & 0xff)) != check) throw broken("a block's checksum");
            if (size > left) throw broken("a block longer than the data");
            fill(headers, size);
            left -= size;
            last = (flags & 0x40) != 0;
            bit = 0;
            bits = size == 0 ? 0 : (size - 1) * 8L + (flags & 7) + 1;
            if ((flags & 0x80) != 0) tables();
            decode();
        }
        flush();
        if (written - start != entry.size()) throw broken("shorter than its header says");
        if (!filters.isEmpty()) throw broken("a filter beyond the file's end");
    }

    private int byteOf(Headers headers, long left) throws IOException {
        if (left <= 0) throw broken("the data ends in the middle");
        int b = headers.stream().read();
        if (b < 0) throw broken("cut off");
        headers.used(1);
        return b;
    }

    /** The next {@code size} bytes into {@link #block}, with zeros behind them for the reading of the last bits. */
    private void fill(Headers headers, int size) throws IOException {
        if (block.length < size + 8) block = new byte[Math.max(size + 8, Math.min(2 * block.length, (1 << 24) + 8))];
        for (int at = 0; at < size; ) {
            int n = headers.stream().read(block, at, size - at);
            if (n < 0) throw broken("cut off");
            headers.used(n);
            at += n;
        }
        Arrays.fill(block, size, size + 8, (byte) 0);
    }

    /** The next {@code count} bits, 32 at most, without taking them; zeros after the block's end. */
    private int peek(int count) throws RarException {
        if (bit > bits) throw broken("a code past its block");
        int at = (int) (bit >>> 3);
        long v = (block[at] & 0xffL) << 32 | (block[at + 1] & 0xffL) << 24 | (block[at + 2] & 0xffL) << 16
            | (block[at + 3] & 0xffL) << 8 | (block[at + 4] & 0xffL);
        return (int) (v >>> (40 - (bit & 7) - count) & ((1L << count) - 1));
    }

    private int take(int count) throws RarException {
        if (count == 0) return 0;
        int v = peek(count);
        bit += count;
        if (bit > bits) throw broken("a code past its block");
        return v;
    }

    /** A canonical Huffman code of up to 15 bits: codes up to {@code quickBits} are looked up at once. */
    private static final class Huffman {
        final int quickBits;
        /** symbol &lt;&lt; 4 | length, or 0 for a longer code. */
        final int[] quick;
        /** For each length, the first code past those of that length, shifted to 15 bits; and the first symbol's place. */
        final int[] limit = new int[16], first = new int[16];
        final int[] symbols;

        Huffman(byte[] lengths, int from, int count, int quickBits) throws RarException {
            this.quickBits = quickBits;
            this.quick = new int[1 << quickBits];
            this.symbols = new int[count];
            int[] ofLength = new int[16];
            for (int i = 0; i < count; i++) ofLength[lengths[from + i]]++;
            ofLength[0] = 0;
            int code = 0, place = 0;
            for (int n = 1; n < 16; n++) {
                first[n] = place;
                place += ofLength[n];
                code += ofLength[n];
                if (code > 1 << n) throw RarException.broken("more codes than their length holds");
                limit[n] = code << (15 - n);
                code <<= 1;
            }
            int[] next = first.clone();
            for (int s = 0; s < count; s++) {
                if (lengths[from + s] != 0) symbols[next[lengths[from + s]]++] = s;
            }
            for (int n = 1; n <= quickBits; n++) {
                int begin = limit[n - 1] >> (15 - quickBits);
                int span = 1 << (quickBits - n);
                for (int i = first[n], at = begin; i < first[n] + ofLength[n]; i++, at += span) {
                    Arrays.fill(quick, at, at + span, symbols[i] << 4 | n);
                }
            }
        }
    }

    private int symbol(Huffman h) throws RarException {
        int field = peek(15);
        int found = h.quick[field >>> (15 - h.quickBits)];
        if (found != 0) {
            bit += found & 15;
            if (bit > bits) throw broken("a code past its block");
            return found >>> 4;
        }
        for (int n = h.quickBits + 1; n < 16; n++) {
            if (field < h.limit[n]) {
                bit += n;
                if (bit > bits) throw broken("a code past its block");
                return h.symbols[h.first[n] + ((field - h.limit[n - 1]) >>> (15 - n))];
            }
        }
        throw broken("a code that no table has");
    }

    /** The four codes of a block, themselves written in a fifth whose lengths come first. */
    private void tables() throws RarException {
        byte[] small = new byte[20];
        for (int i = 0; i < 20; ) {
            int n = take(4);
            if (n != 15) {
                small[i++] = (byte) n;
                continue;
            }
            int zeros = take(4);
            if (zeros == 0) small[i++] = 15;
            else for (int k = 0; k < zeros + 2 && i < 20; k++) small[i++] = 0;
        }
        Huffman code = new Huffman(small, 0, 20, 7);
        byte[] all = new byte[LITERALS + DISTANCES + LOW + LENGTHS];
        for (int i = 0; i < all.length; ) {
            int n = symbol(code);
            if (n < 16) {
                all[i++] = (byte) n;
                continue;
            }
            if (n < 18 && i == 0) throw broken("a repeat of nothing");
            byte value = n < 18 ? all[i - 1] : 0;
            int run = (n & 1) == 0 ? take(3) + 3 : take(7) + 11;
            while (run-- > 0 && i < all.length) all[i++] = value;
        }
        literals = new Huffman(all, 0, LITERALS, 10);
        offsets = new Huffman(all, LITERALS, DISTANCES, 7);
        low = new Huffman(all, LITERALS + DISTANCES, LOW, 7);
        lengths = new Huffman(all, LITERALS + DISTANCES + LOW, LENGTHS, 7);
    }

    private void decode() throws IOException {
        if (literals == null) {
            if (bit < bits) throw broken("no tables");
            return;
        }
        long end = start + entry.size();
        while (bit < bits) {
            if (written >= due) flush();
            int s = symbol(literals);
            if (s < 256) {
                if (written >= end) throw broken("longer than its header says");
                if (written - given > mask) room(1);
                window[(int) written & mask] = (byte) s;
                written++;
            } else if (s >= 262) {
                int length = length(s - 262);
                int slot = symbol(offsets);
                long distance = 1;
                if (slot < 4) {
                    distance += slot;
                } else {
                    int width = slot / 2 - 1;
                    distance += (long) (2 | slot & 1) << width;
                    if (width < 4) {
                        distance += take(width);
                    } else {
                        distance += (take(width - 4) & 0xffffffffL) << 4;
                        distance += symbol(low);
                    }
                }
                if (distance > 0x100) length++;
                if (distance > 0x2000) length++;
                if (distance > 0x40000) length++;
                if (distance > Integer.MAX_VALUE) throw broken("a distance too far");
                System.arraycopy(distances, 0, distances, 1, 3);
                distances[0] = (int) distance;
                lastLength = length;
                copy(length, (int) distance, end);
            } else if (s == 256) {
                filter();
            } else if (s == 257) {
                if (lastLength != 0) copy(lastLength, distances[0], end);
            } else {
                int which = s - 258;
                int distance = distances[which];
                System.arraycopy(distances, 0, distances, 1, which);
                distances[0] = distance;
                lastLength = length(symbol(lengths));
                copy(lastLength, distance, end);
            }
        }
    }

    private int length(int code) throws RarException {
        if (code < 8) return 2 + code;
        int width = code / 4 - 1;
        return 2 + ((4 | code & 3) << width) + take(width);
    }

    private void copy(int length, int distance, long end) throws IOException {
        if (distance <= 0 || distance > written || distance > mask + 1L) throw broken("a copy from before the start");
        if (length > end - written) throw broken("longer than its header says");
        if (written - given + length > mask + 1) room(length);
        int to = (int) written & mask;
        int from = (to - distance) & mask;
        written += length;
        if (distance >= length && to + length <= mask + 1 && from + length <= mask + 1) {
            System.arraycopy(window, from, window, to, length);
        } else {
            for (int i = 0; i < length; i++) window[(to + i) & mask] = window[(from + i) & mask];
        }
    }

    /** Makes the window free for {@code length} more bytes, which a filter that waits for its end may stand against. */
    private void room(int length) throws IOException {
        flush();
        if (written - given + length > mask + 1) throw broken("a filter larger than the dictionary");
    }

    private void filter() throws RarException {
        long from = written + (number() & 0xffffffffL);
        long length = number() & 0xffffffffL;
        int type = take(3);
        int channels = type == 0 ? take(5) + 1 : 0;
        if (type > 3) throw new RarException(UNSUPPORTED, entry.name(), "filter " + type);
        long after = filters.isEmpty() ? given : filters.get(filters.size() - 1).start + filters.get(filters.size() - 1).length;
        if (length > MAX_FILTER || length > mask + 1 || from < after || from + length > start + entry.size()) {
            throw broken("a filter over no stretch of the file");
        }
        if (filters.size() == MAX_FILTERS) throw broken("too many filters");
        filters.add(new Filter(from, (int) length, type, channels));
        due = Math.min(due, written); // (the next look at the window reckons with it)
    }

    private int number() throws RarException {
        int count = take(2) + 1;
        int v = 0;
        for (int i = 0; i < count; i++) v |= take(8) << (8 * i);
        return v;
    }

    private int step() {
        return Math.min(CHUNK, (mask + 1) / 4);
    }

    /** Gives out what is decoded, up to the first filter whose stretch isn't whole yet. */
    private void flush() throws IOException {
        while (!filters.isEmpty()) {
            Filter f = filters.get(0);
            if (written < f.start + f.length) break;
            give(f.start);
            apply(f);
            filters.remove(0);
        }
        long to = written;
        long next = written + step();
        if (!filters.isEmpty()) {
            Filter f = filters.get(0);
            to = Math.min(to, f.start);
            next = f.start + f.length > written && f.start <= written + step() ? f.start + f.length : next;
        }
        give(to);
        due = next;
    }

    private void give(long to) throws IOException {
        while (given < to) {
            int at = (int) given & mask;
            int n = (int) Math.min(to - given, mask + 1 - at);
            emit(window, at, n);
            given += n;
        }
    }

    private void emit(byte[] b, int offset, int length) throws IOException {
        checksum.update(b, offset, length);
        if (out != null) out.write(b, offset, length);
    }

    /** The filter's stretch, changed back into what was packed, given out; the window keeps it as it was. */
    private void apply(Filter f) throws IOException {
        if (filtered.length < f.length) {
            filtered = new byte[f.length];
            changed = new byte[f.length];
        }
        int at = (int) f.start & mask;
        int n = Math.min(f.length, mask + 1 - at);
        System.arraycopy(window, at, filtered, 0, n);
        System.arraycopy(window, 0, filtered, n, f.length - n);
        byte[] b = filtered;
        int place = (int) (f.start - start);
        if (f.type == 0) {
            b = changed;
            int from = 0;
            for (int channel = 0; channel < f.channels; channel++) {
                byte before = 0;
                for (int i = channel; i < f.length; i += f.channels) b[i] = before -= filtered[from++];
            }
        } else if (f.type == 3) {
            for (int i = 0; i + 3 < f.length; i += 4) {
                if (b[i + 3] != (byte) 0xEB) continue;
                int v = (word(b, i) & 0xffffff) - (int) ((i + (place & 0xffffffffL)) / 4);
                b[i] = (byte) v;
                b[i + 1] = (byte) (v >> 8);
                b[i + 2] = (byte) (v >> 16);
            }
        } else {
            // (x86: the address after a CALL, and after a JMP too for type 2, was made absolute within 16 MiB to pack better)
            int size = 1 << 24;
            for (int i = 0; i + 4 < f.length; ) {
                byte op = b[i++];
                if (op != (byte) 0xE8 && !(f.type == 2 && op == (byte) 0xE9)) continue;
                int here = Integer.remainderUnsigned(place + i, size);
                int address = word(b, i);
                if (address < 0 ? address + here >= 0 : address - size < 0) {
                    int v = address < 0 ? address + size : address - here;
                    for (int k = 0; k < 4; k++) b[i + k] = (byte) (v >>> (8 * k));
                }
                i += 4;
            }
        }
        emit(b, 0, f.length);
        given += f.length;
    }

    private static int word(byte[] b, int at) {
        return b[at] & 0xff | (b[at + 1] & 0xff) << 8 | (b[at + 2] & 0xff) << 16 | (b[at + 3] & 0xff) << 24;
    }

    private void stopIfAsked() throws RarException {
        if (cancelled.getAsBoolean()) throw new RarException(CANCELLED, entry.name(), "stopped");
    }

    private RarException broken(String detail) {
        return new RarException(BROKEN, entry.name(), detail);
    }
}
