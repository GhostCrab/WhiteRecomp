// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A list of shader combinations as the Runtime keeps it: {@code vk_pipelist.bin}, what the game has needed on this device, and the
 * starter list, which the App brings and the Runtime only reads. What is on either is compiled as soon as the game loads its
 * two shaders, before anything asks for it.
 *
 * <p>The file is a header ("XRCPL001", and the size of what the Runtime calls a key, 256) and a record of 272 bytes for each combination: a 64-bit hash
 * of the vertex shader and of the pixel shader, then the key, which is the settings they draw with. Nothing of the
 * shaders themselves is in it. The layout is that of the Runtime's PKey and PLEnt, and a record it wouldn't take is left out here by
 * the same rules (pl_valid): vk_d3d9.c, docs/upstream-touchpoints.md, "Shader lists".
 */
public final class ShaderList {
    /** The starter list's name among the App's assets, and in the App's folder on shared storage, where the Runtime reads it. */
    public static final String STARTER = "starter-list.bin";
    /** The Runtime's own list, in the same folder. */
    public static final String OWN = "vk_pipelist.bin";

    private static final byte[] MARK = "XRCPL001".getBytes(StandardCharsets.US_ASCII);
    private static final int HEADER = 12;
    private static final int HASHES = 16;
    private static final int KEY = 256;
    private static final int RECORD = HASHES + KEY;

    private final Set<ByteBuffer> records = new LinkedHashSet<>(); // (in the file's order, which is the order they are compiled in)
    private int broken;

    /** An empty one. */
    public ShaderList() {}

    /** The list in {@code file}; none when it is of another version of the Runtime's format, or no list at all. */
    public static Optional<ShaderList> read(byte[] file) {
        if (file.length < HEADER || !headerAt(file, 0)) return Optional.empty();
        for (int i = HEADER; i + HEADER <= file.length; i++) {
            // (a second header: what follows is out of step, and could pass for records it isn't. The Runtime mends such a file itself)
            if (headerAt(file, i)) return Optional.empty();
        }
        ShaderList list = new ShaderList();
        int at = HEADER;
        for (; at + RECORD <= file.length; at += RECORD) {
            ByteBuffer record = ByteBuffer.wrap(Arrays.copyOfRange(file, at, at + RECORD)).order(ByteOrder.LITTLE_ENDIAN);
            if (valid(record)) list.records.add(record);
            else list.broken++;
        }
        if (at < file.length) list.broken++; // (cut short: the game ended, or the file was copied, in the middle of it)
        return Optional.of(list);
    }

    /**
     * Gives each record of the list in {@code in} to {@code each}, one at a time, for a list too large to hold twice. A record that isn't
     * one, or cut short, is passed over. For the lists the App writes itself: a header in the middle isn't looked for, as {@link #read} does.
     *
     * @return false when it is no list of this version
     */
    static boolean each(InputStream in, Consumer<ByteBuffer> each) throws IOException {
        DataInputStream data = new DataInputStream(in);
        byte[] header = new byte[HEADER];
        try {
            data.readFully(header);
        } catch (EOFException e) {
            return false;
        }
        if (!headerAt(header, 0)) return false;
        while (true) {
            ByteBuffer record = ByteBuffer.wrap(new byte[RECORD]).order(ByteOrder.LITTLE_ENDIAN);
            try {
                data.readFully(record.array());
            } catch (EOFException e) {
                return true;
            }
            if (valid(record)) each.accept(record);
        }
    }

    /** The whole file into {@code out}, a record at a time. */
    public void write(OutputStream out) throws IOException {
        out.write(ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN).put(MARK).putInt(KEY).array());
        for (ByteBuffer record : records) out.write(record.array());
    }

    private static boolean headerAt(byte[] file, int at) {
        for (int i = 0; i < MARK.length; i++) {
            if (file[at + i] != MARK[i]) return false;
        }
        return ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).getInt(at + MARK.length) == KEY;
    }

    public int size() {
        return records.size();
    }

    /** How many records of the file were left out. */
    public int broken() {
        return broken;
    }

    /** Puts the other's behind these. @return how many of them weren't here yet */
    public int add(ShaderList other) {
        int before = records.size();
        records.addAll(other.records);
        return records.size() - before;
    }

    /**
     * One combination: the two shaders' hashes, the samples of anti-aliasing it draws with (0 or 1: none), whether only interlaced 3D draws
     * it (the interlaced variant of its pixel shader, or one that reads a field) and the record itself.
     */
    public record Combination(long vertex, long pixel, int samples, boolean interlaced, ByteBuffer record) {}

    /** All of them, in the file's order. */
    public List<Combination> combinations() {
        List<Combination> all = new ArrayList<>(records.size());
        for (ByteBuffer r : records) {
            boolean interlaced = (r.get(HASHES + 19) & 2) != 0 || r.getShort(HASHES + 70) != 0; // (nz, and attr[0].pad2: vk_d3d9.c's KEY_FSM)
            all.add(new Combination(r.getLong(0), r.getLong(8), r.get(HASHES + 17) & 0xff, interlaced, r));
        }
        return all;
    }

    /** A list of those, in that order. */
    public static ShaderList of(Collection<Combination> some) {
        ShaderList list = new ShaderList();
        for (Combination c : some) list.records.add(c.record());
        return list;
    }

    public boolean contains(Combination c) {
        return records.contains(c.record());
    }

    /** The records alone, as they follow a file's header. */
    byte[] recordBytes() {
        byte[] whole = bytes();
        return Arrays.copyOfRange(whole, HEADER, whole.length);
    }

    /** The records, each 272 bytes, little-endian, in the list's order. */
    Set<ByteBuffer> records() {
        return records;
    }

    /** Of a file of that many bytes, the header and the whole records. */
    static long wholeLength(long length) {
        return length < HEADER ? length : HEADER + (length - HEADER) / RECORD * RECORD;
    }

    /** Puts one record behind the others, unless it is there. */
    void add(ByteBuffer record) {
        ((Buffer) record).rewind(); // (ByteBuffer's own rewind is newer than Android 10)
        records.add(record);
    }

    /** The whole file. */
    public byte[] bytes() {
        ByteBuffer file = ByteBuffer.allocate(HEADER + RECORD * records.size()).order(ByteOrder.LITTLE_ENDIAN);
        file.put(MARK).putInt(KEY);
        for (ByteBuffer record : records) file.put(record.array());
        return file.array();
    }

    // ---- the Runtime's rules for a record that a draw could have made (pl_rec_ok, pl_valid)

    private static boolean valid(ByteBuffer record) {
        if (record.getLong(0) == 0 || record.getLong(8) == 0) return false;
        ByteBuffer key = ByteBuffer.wrap(record.array(), HASHES, KEY).slice().order(ByteOrder.LITTLE_ENDIAN);
        if (key.getInt(0) != 0 || key.getInt(4) != 0) return false; // (the shaders' numbers, which are of one run alone)
        int attributes = at(key, 11);
        int buffers = at(key, 12);
        int targets = at(key, 13);
        int samples = at(key, 17);
        if (attributes > 16 || buffers > 16 || targets > 4 || samples > 64 || (samples & (samples - 1)) != 0) return false;
        if (at(key, 8) > 4 || at(key, 9) > 3 || at(key, 10) > 3 || at(key, 22) > 8) return false; // (topology, culling, fill, depth function)
        for (int i = 25; i < 33; i++) {
            if (at(key, i) > 8) return false; // (stencil)
        }
        if ((at(key, 33) & 0x0e) != 0) return false; // (blending: on or off, then its factors and operations)
        for (int i : new int[] {34, 35, 37, 38}) {
            if (at(key, i) > 17) return false;
        }
        if (at(key, 36) > 5 || at(key, 39) > 5) return false;
        for (int i = 0; i < targets; i++) {
            if (at(key, 40 + i) > 0xf) return false; // (the colors written)
        }
        Set<Integer> slots = new LinkedHashSet<>();
        for (int i = 0; i < buffers; i++) {
            int slot = at(key, 192 + 4 * i + 2);
            if (slot > 15 || !slots.add(slot)) return false;
        }
        Set<Integer> locations = new LinkedHashSet<>();
        for (int i = 0; i < attributes; i++) {
            int location = at(key, 64 + 8 * i);
            int format = at(key, 64 + 8 * i + 2);
            if (location > 15 || !locations.add(location) || (format >= 17 && format != 255) || !slots.contains(at(key, 64 + 8 * i + 1))) return false;
        }
        return true;
    }

    private static int at(ByteBuffer key, int offset) {
        return key.get(offset) & 0xff;
    }
}
