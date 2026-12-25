// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * One of the game's tables (.wdb): big-endian "WPD", a head of 16 bytes, 32 bytes for each record (its name, where its data
 * is and how long), the data. The record "!!strtypelist" says what each word of a record is (0 bit fields packed from the
 * low bit up, anything else a word of its own), and "!!string" holds the texts that words point into (rando.odin, wpd_*).
 * Changed in place: the bytes are the table's own.
 */
final class Wpd {
    /** A record: its name and where its data lies. */
    static final class Record {
        final String name;
        final int at, size;

        Record(String name, int at, int size) {
            this.name = name;
            this.at = at;
            this.size = size;
        }
    }

    /** A field's place in a record: which word, its lowest bit and its width. */
    static final class Field {
        final int word, bit, width;

        Field(int word, int bit, int width) {
            this.word = word;
            this.bit = bit;
            this.width = width;
        }

        long max() {
            return width >= 32 ? 0xffffffffL : (1L << width) - 1;
        }
    }

    final byte[] data;
    final List<Record> records = new ArrayList<>(); // (without those that describe the table)
    private final int[] kinds;
    private final int textAt, textSize;

    private Wpd(byte[] data, int[] kinds, int textAt, int textSize, List<Record> records) {
        this.data = data;
        this.kinds = kinds;
        this.textAt = textAt;
        this.textSize = textSize;
        this.records.addAll(records);
    }

    /** @return null for what isn't a table this reads */
    static Wpd open(byte[] data) {
        if (data.length < 16 || data[0] != 'W' || data[1] != 'P' || data[2] != 'D') return null;
        ByteBuffer b = ByteBuffer.wrap(data);
        int count = b.getInt(4);
        if (count < 0 || count > (data.length - 16) / 32) return null;
        List<Record> records = new ArrayList<>();
        int[] kinds = new int[0];
        int textAt = 0, textSize = 0;
        for (int i = 0; i < count; i++) {
            int entry = 16 + 32 * i;
            int length = 0;
            while (length < 16 && data[entry + length] != 0) length++;
            String name = new String(data, entry, length, StandardCharsets.ISO_8859_1);
            int at = b.getInt(entry + 16), size = b.getInt(entry + 20);
            if (at < 0 || size < 0 || at > data.length || size > data.length - at) return null;
            if (name.equals("!!string")) {
                textAt = at;
                textSize = size;
            } else if (name.equals("!!strtypelist")) {
                kinds = new int[size / 4];
                for (int k = 0; k < kinds.length; k++) kinds[k] = b.getInt(at + 4 * k);
            }
            if (!name.startsWith("!")) records.add(new Record(name, at, size));
        }
        return kinds.length == 0 ? null : new Wpd(data, kinds, textAt, textSize, records);
    }

    /** The text at that place of "!!string"; empty for one outside it. */
    String text(long at) {
        if (at < 0 || at >= textSize) return "";
        int from = textAt + (int) at, to = from;
        while (to < textAt + textSize && data[to] != 0) to++;
        return new String(data, from, to - from, StandardCharsets.ISO_8859_1);
    }

    /**
     * The field of that name, from the table's fields in order: a name's first letter is its kind (s text, f float, u or i a
     * number), the digits after it its width when packed. {@code fields} has all of them up to the last one wanted.
     *
     * @return null when the table hasn't got it where it should be
     */
    Field field(String[] fields, String name) {
        int i = 0;
        for (int word = 0; word < kinds.length && i < fields.length; word++) {
            if (kinds[word] != 0) {
                if (fields[i].equals(name)) return new Field(word, 0, 32);
                i++;
                continue;
            }
            int bit = 0;
            while (i < fields.length) {
                int width = width(fields[i]);
                if (bit + width > 32) break;
                if (fields[i].equals(name)) return new Field(word, bit, width);
                bit += width;
                i++;
                if (bit == 32) break;
            }
        }
        return null;
    }

    private static int width(String name) {
        int k = 1;
        while (k < name.length() && Character.isDigit(name.charAt(k))) k++;
        return k == 1 ? 32 : Math.max(1, Math.min(32, Integer.parseInt(name.substring(1, k))));
    }

    /** A field of a record; 0 where the record is too short for it. */
    long get(Record r, Field f) {
        if (4 * f.word + 4 > r.size) return 0;
        long v = word32(r.at + 4 * f.word) >>> f.bit;
        return f.width >= 32 ? v : v & ((1L << f.width) - 1);
    }

    void set(Record r, Field f, long v) {
        if (4 * f.word + 4 > r.size) return;
        int at = r.at + 4 * f.word;
        long mask = f.width >= 32 ? 0xffffffffL : ((1L << f.width) - 1) << f.bit;
        put32(at, word32(at) & ~mask | (v << f.bit) & mask);
    }

    /** A record's word k; 0 where the record is shorter. */
    long word(Record r, int k) {
        return 4 * k + 4 <= r.size ? word32(r.at + 4 * k) : 0;
    }

    /** Every text in "!!string", one after the other. */
    List<String> texts() {
        List<String> texts = new ArrayList<>();
        int from = textAt;
        for (int i = textAt; i <= textAt + textSize; i++) {
            if (i == textAt + textSize || data[i] == 0) {
                texts.add(new String(data, from, i - from, StandardCharsets.ISO_8859_1));
                from = i + 1;
            }
        }
        return texts;
    }

    // ---- by the byte

    int byte8(int at) {
        return data[at] & 0xff;
    }

    int word16(int at) {
        return byte8(at) << 8 | byte8(at + 1);
    }

    long word32(int at) {
        return (long) word16(at) << 16 | word16(at + 2);
    }

    void put8(int at, int v) {
        data[at] = (byte) v;
    }

    void put16(int at, int v) {
        put8(at, v >>> 8);
        put8(at + 1, v);
    }

    void put32(int at, long v) {
        put16(at, (int) (v >>> 16));
        put16(at + 2, (int) v);
    }

    /** A value times a factor, rounded, and not under {@code least}; nothing stays nothing. */
    static long scaled(long value, double factor, long least) {
        return value == 0 ? 0 : Math.max(least, Math.round(value * factor) & 0xffffffffL);
    }
}
