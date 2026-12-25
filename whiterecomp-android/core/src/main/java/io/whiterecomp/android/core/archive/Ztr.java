// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A file of the game's text ({@code txtres/...ztr}): lines, each with an ID. Read and written as Upstream's launcher does it
 * (ztr.odin, whose header describes the format): big-endian; a head of five numbers, where each text chunk starts, four bytes
 * for each line (its chunk, how far into what its first packed byte unpacks to, and that byte's place), then the IDs and the
 * text, each in chunks of 4096 unpacked bytes with a dictionary of byte pairs. It is written without dictionaries, as the
 * game's own small files are. A line's bytes are the game's own characters and codes; {@link #line} makes them from text, and nothing makes text of them.
 */
public final class Ztr {
    private static final int CHUNK = 4096;
    /** A line's chunk is a byte, so a file can't hold more text than this. */
    private static final int MOST_TEXT = 256 * CHUNK;

    private final List<String> ids;
    private final List<byte[]> lines;

    public Ztr(List<String> ids, List<byte[]> lines) {
        this.ids = ids;
        this.lines = lines;
    }

    public List<String> ids() {
        return ids;
    }

    public List<byte[]> lines() {
        return lines;
    }

    /** This with these lines put in by their IDs; null when none of them is here. */
    public Ztr with(Map<String, byte[]> changed) {
        List<byte[]> now = new ArrayList<>(lines);
        boolean any = false;
        for (int i = 0; i < ids.size(); i++) {
            byte[] line = changed.get(ids.get(i));
            if (line != null) {
                now.set(i, line);
                any = true;
            }
        }
        return any ? new Ztr(ids, now) : null;
    }

    /** Something in a text that the game has no character for. */
    public static final class Unshowable extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;
        private final String character;

        Unshowable(String character) {
            super("not a character the game has: " + character);
            this.character = character;
        }

        /** The character, or the broken {@code {..}} code. */
        public String character() {
            return character;
        }
    }

    /**
     * Text as the game's bytes, with its codes written as {@code {xx}} or {@code {xx yy}} (hex), as Upstream's launcher takes
     * it (ztr.odin, ztr_text_line): ASCII as it is; the upper half of Windows-1252 as the game's row of Latin letters, 0x85
     * and a byte; half-width katakana as one byte; everything else as code page 932 (Shift-JIS) has it.
     */
    public static byte[] line(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            if (c == '{') {
                i = code(text, i, out);
                continue;
            }
            String whole = new String(Character.toChars(c));
            if (c >= 0x20 && c < 0x7f) {
                out.write(c);
            } else if (c >= 0xff61 && c <= 0xff9f) {
                out.write(0xa1 + c - 0xff61);
            } else {
                int latin = c >= 0xa0 && c <= 0xff ? c : windows(c);
                if (latin >= 0) {
                    out.write(0x85);
                    out.write(latin <= 0xbe ? latin - 0x40 : latin == 0xbf ? 0x80 : latin - 0x21);
                } else {
                    Integer pair = c <= 0xffff ? Japanese.TABLE.get((char) c) : null;
                    if (pair == null) throw new Unshowable(whole);
                    out.write(pair >> 8);
                    out.write(pair);
                }
            }
            i += Character.charCount(c);
        }
        return out.toByteArray();
    }

    /** The {@code {..}} that begins at {@code at}, written. @return where the text goes on */
    private static int code(String text, int at, ByteArrayOutputStream out) {
        int end = text.indexOf('}', at);
        if (end < 0) throw new Unshowable(text.substring(at));
        for (String hex : text.substring(at + 1, end).trim().split("\\s+")) {
            if (hex.isEmpty()) continue;
            if (!hex.matches("[0-9a-fA-F]{2}")) throw new Unshowable(text.substring(at, end + 1));
            out.write(Integer.parseInt(hex, 16));
        }
        return end + 1;
    }

    /** What Windows-1252 has at 0x80 to 0x9F, 0 where it has nothing. */
    private static final String WINDOWS = "\u20ac\0\u201a\u0192\u201e\u2026\u2020\u2021\u02c6\u2030\u0160\u2039\u0152\0\u017d\0"
            + "\0\u2018\u2019\u201c\u201d\u2022\u2013\u2014\u02dc\u2122\u0161\u203a\u0153\0\u017e\u0178";

    private static int windows(int c) {
        int at = c == 0 ? -1 : WINDOWS.indexOf(c);
        return at < 0 ? -1 : 0x80 + at;
    }

    /**
     * Code page 932, turned round, from the resource {@code cp932.bin} beside this class: for each lead byte (81 to 9F, E0 to FC)
     * and each second byte from 40 to FC the character there, two bytes, the low one first; 0 where there is none.
     */
    private static final class Japanese {
        static final Map<Character, Integer> TABLE = read();

        private static Map<Character, Integer> read() {
            byte[] table;
            try (InputStream in = Ztr.class.getResourceAsStream("cp932.bin")) {
                ByteArrayOutputStream all = new ByteArrayOutputStream();
                byte[] piece = new byte[4096];
                for (int n; (n = in.read(piece)) >= 0; ) all.write(piece, 0, n);
                table = all.toByteArray();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Map<Character, Integer> map = new HashMap<>(16384);
            int o = 0;
            for (int l = 0; l < 60; l++) {
                int lead = l < 31 ? 0x81 + l : 0xe0 + l - 31;
                for (int trail = 0x40; trail <= 0xfc; trail++, o += 2) {
                    char c = (char) (table[o] & 0xff | (table[o + 1] & 0xff) << 8);
                    if (c != 0) map.putIfAbsent(c, lead << 8 | trail);
                }
            }
            return map;
        }
    }

    public static Ztr decode(byte[] b) throws IOException {
        try {
            return read(ByteBuffer.wrap(b), b);
        } catch (IndexOutOfBoundsException | NegativeArraySizeException e) {
            throw new IOException("the text file is broken", e);
        }
    }

    private static Ztr read(ByteBuffer n, byte[] b) throws IOException {
        long one = n.getInt(4);
        int lines = n.getInt(8);
        int idSize = n.getInt(12);
        int count = n.getInt(16);
        if (n.getInt(0) != 0 || one != 1 || count < 1 || count > 4096 || lines < 0 || lines > 1 << 20 || idSize < 0 || idSize > 64 << 20) {
            throw new IOException("not a text file of the game's");
        }
        int[] offsets = new int[count];
        for (int k = 0; k < count; k++) offsets[k] = n.getInt(0x14 + 4 * k);
        int info = 0x14 + 4 * count;
        int at = info + 4 * lines;
        int base = b.length - offsets[count - 1]; // (the text part is the end of the file)
        if (at > b.length || base < at) throw new IOException("the text file is cut short");
        Bytes ids = new Bytes();
        while (ids.size < idSize) {
            at = unpack(b, at, base, Math.min(CHUNK, idSize - ids.size), ids, null);
            if (at >= base && ids.size < idSize) throw new IOException("the text file's IDs are cut short");
        }
        Bytes text = new Bytes();
        List<Ints> starts = new ArrayList<>();
        for (int c = 0; c < count - 1; c++) {
            int from = base + offsets[c], to = base + offsets[c + 1];
            if (from > to || to > b.length) throw new IOException("the text file's chunks are wrong");
            Ints of = new Ints();
            unpack(b, from, to, -1, text, of);
            starts.add(of);
        }
        List<String> names = new ArrayList<>(lines);
        List<byte[]> found = new ArrayList<>(lines);
        int name = 0;
        for (int k = 0; k < lines; k++) {
            int end = name;
            while (end < ids.size && ids.bytes[end] != 0) end++;
            names.add(new String(ids.bytes, name, end - name, StandardCharsets.ISO_8859_1));
            name = end + 1;
            int chunk = b[info + 4 * k] & 0xff, skip = b[info + 4 * k + 1] & 0xff;
            int place = (b[info + 4 * k + 2] & 0xff) << 8 | b[info + 4 * k + 3] & 0xff;
            Ints of = starts.get(chunk);
            int start = -1;
            if (place < of.size) {
                start = of.values[place] + skip;
            } else if (place == of.size) {
                start = (chunk + 1 < starts.size() && starts.get(chunk + 1).size > 0 ? starts.get(chunk + 1).values[0] : text.size) + skip;
            }
            if (start < 0 || start > text.size) throw new IOException("the text file points outside its text");
            int i = start;
            while (i + 1 < text.size && !(text.bytes[i] == 0 && text.bytes[i + 1] == 0)) i += width(text.bytes[i] & 0xff);
            if (i + 1 >= text.size) throw new IOException("the text file's last line has no end");
            found.add(Arrays.copyOfRange(text.bytes, start, i));
        }
        return new Ztr(names, found);
    }

    /** The bytes of the character that begins with this one: a code (00 xx), a lead byte of Shift-JIS and the codes F0 to FF are two. */
    private static int width(int c) {
        return c == 0 || (c >= 0x81 && c <= 0x9f) || c >= 0xe0 ? 2 : 1;
    }

    /** One packed chunk unpacked onto {@code out}; {@code starts}: where each packed byte's bytes begin. @return the next place */
    private static int unpack(byte[] b, int at, int end, int want, Bytes out, Ints starts) throws IOException {
        int size = ByteBuffer.wrap(b).getInt(at);
        if (size < 0 || size % 3 != 0 || size > end - at - 4) throw new IOException("the text file's dictionary is wrong");
        int[] first = new int[256], second = new int[256];
        Arrays.fill(first, -1);
        int q = at + 4;
        for (int k = 0; k < size; k += 3) {
            first[b[q + k] & 0xff] = b[q + k + 1] & 0xff;
            second[b[q + k] & 0xff] = b[q + k + 2] & 0xff;
        }
        q += size;
        int before = out.size;
        int[] stack = new int[128];
        while (q < end && (want < 0 || out.size - before < want)) {
            if (starts != null) starts.add(out.size);
            int depth = 1;
            stack[0] = b[q] & 0xff;
            while (depth > 0) {
                int c = stack[--depth];
                if (first[c] >= 0) {
                    if (depth + 2 > stack.length) throw new IOException("the text file's dictionary never ends");
                    stack[depth] = second[c];
                    stack[depth + 1] = first[c];
                    depth += 2;
                } else {
                    if (out.size >= 64 << 20) throw new IOException("the text file unpacks to too much");
                    out.add((byte) c);
                }
            }
            q++;
        }
        return q;
    }

    /** The file the game reads. */
    public byte[] encode() throws IOException {
        Bytes names = new Bytes(), text = new Bytes();
        for (String id : ids) {
            for (byte x : id.getBytes(StandardCharsets.ISO_8859_1)) names.add(x);
            names.add((byte) 0);
        }
        ByteBuffer info = ByteBuffer.allocate(4 * lines.size());
        for (byte[] line : lines) {
            int at = text.size;
            info.put((byte) (at / CHUNK)).put((byte) 0).put((byte) ((at % CHUNK) >> 8)).put((byte) (at % CHUNK));
            for (byte x : line) text.add(x);
            text.add((byte) 0);
            text.add((byte) 0);
        }
        if (text.size > MOST_TEXT) throw new IOException("the text is longer than the game's files can hold");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        chunks(body, text, offsets);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        put(out, 0);
        put(out, 1);
        put(out, lines.size());
        put(out, names.size);
        put(out, offsets.size());
        for (int offset : offsets) put(out, offset);
        out.write(info.array(), 0, info.capacity());
        chunks(out, names, null);
        byte[] all = body.toByteArray();
        out.write(all, 0, all.length);
        return out.toByteArray();
    }

    private static void chunks(ByteArrayOutputStream out, Bytes data, List<Integer> offsets) {
        int base = out.size();
        for (int k = 0; k < data.size; k += CHUNK) {
            if (offsets != null) offsets.add(out.size() - base);
            put(out, 0); // (no dictionary)
            out.write(data.bytes, k, Math.min(CHUNK, data.size - k));
        }
        if (offsets != null) offsets.add(out.size() - base);
    }

    private static void put(ByteArrayOutputStream out, int v) {
        for (int shift = 24; shift >= 0; shift -= 8) out.write(v >>> shift & 0xff);
    }

    private static final class Bytes {
        byte[] bytes = new byte[1024];
        int size;

        void add(byte b) {
            if (size == bytes.length) bytes = Arrays.copyOf(bytes, size * 2);
            bytes[size++] = b;
        }
    }

    private static final class Ints {
        int[] values = new int[1024];
        int size;

        void add(int v) {
            if (size == values.length) values = Arrays.copyOf(values, size * 2);
            values[size++] = v;
        }
    }
}
