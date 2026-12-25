// SPDX-License-Identifier: GPL-3.0-or-later
// Made-up tables of the game's layout (Wpd.java): a "WPD" head, 32 bytes for each record, the types of the words, the texts,
// the records. The Crystarium's records have their fields where CrystalTable looks for them; an enemy's are 360 bytes with its
// numbers at their places. Checked against the owner's copy by the comparison with Upstream's launcher.
package io.whiterecomp.android.core.mods.rando;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

final class MadeUpTables {
    static byte[] table(Map<String, byte[]> records, int... kinds) {
        return table(records, "\0ab1\0", kinds);
    }

    /** With these texts in "!!string": a word names one by its place among them. */
    static byte[] table(Map<String, byte[]> records, String strings, int... kinds) {
        Map<String, byte[]> all = new LinkedHashMap<>();
        ByteBuffer types = ByteBuffer.allocate(4 * kinds.length);
        for (int k : kinds) types.putInt(k);
        all.put("!!strtypelist", types.array());
        all.put("!!string", strings.getBytes(StandardCharsets.US_ASCII));
        all.putAll(records);
        ByteBuffer head = ByteBuffer.allocate(16 + 32 * all.size());
        head.put("WPD".getBytes(StandardCharsets.US_ASCII)).put((byte) 0).putInt(all.size());
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int i = 0;
        for (Map.Entry<String, byte[]> r : all.entrySet()) {
            int at = 16 + 32 * i++;
            head.position(at);
            head.put(r.getKey().getBytes(StandardCharsets.US_ASCII));
            head.putInt(at + 16, 16 + 32 * all.size() + data.size()).putInt(at + 20, r.getValue().length);
            data.write(r.getValue(), 0, r.getValue().length);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(head.array(), 0, head.capacity());
        out.write(data.toByteArray(), 0, data.size());
        return out.toByteArray();
    }

    /** A Crystarium node: cost, ability, role, stage, type, value. */
    record Node(int cost, int ability, int role, int stage, int type, int value) {}

    static byte[] crystal(List<Node> nodes) {
        Map<String, byte[]> records = new LinkedHashMap<>();
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            ByteBuffer b = ByteBuffer.allocate(12);
            b.putInt(n.cost()).putInt(n.ability()).putInt(n.role() | n.stage() << 4 | n.type() << 8 | n.value() << 16);
            records.put("node_" + i, b.array());
        }
        return table(records, 3, 2, 0);
    }

    static List<Node> nodes(byte[] table) {
        ByteBuffer b = ByteBuffer.wrap(table);
        List<Node> nodes = new ArrayList<>();
        for (int i = 2; i < b.getInt(4); i++) {
            int at = b.getInt(16 + 32 * i + 16);
            int packed = b.getInt(at + 8);
            nodes.add(new Node(b.getInt(at), b.getInt(at + 4), packed & 15, packed >> 4 & 15, packed >> 8 & 255, packed >>> 16));
        }
        return nodes;
    }

    /** Forty nodes of all kinds: a start (no cost) and role levels among them. */
    static List<Node> someNodes() {
        Random r = new Random(63);
        List<Node> nodes = new ArrayList<>();
        nodes.add(new Node(0, 9, 1, 1, 1, 100));
        for (int i = 1; i < 40; i++) {
            int type = 1 + r.nextInt(7);
            nodes.add(new Node(100 + r.nextInt(1000), type == 6 ? 1 + r.nextInt(50) : 0, 1 + r.nextInt(3), 1 + r.nextInt(3), type,
                    type == 7 ? 7 : 1 + r.nextInt(200)));
        }
        return nodes;
    }

    /** An enemy with these numbers at their places; the rest of its 360 bytes is as {@code seed} makes it. */
    static byte[] enemy(int seed, int hp) {
        byte[] b = new byte[0x168];
        Random r = new Random(seed);
        r.nextBytes(b);
        ByteBuffer w = ByteBuffer.wrap(b);
        w.putInt(0x10, hp);
        w.putShort(0x10c, (short) (50 + r.nextInt(900))).putShort(0x10e, (short) (50 + r.nextInt(900)));
        w.putShort(0x126, (short) (101 + r.nextInt(800))).putInt(0x24, 1 + r.nextInt(98));
        b[0x128] = (byte) (r.nextInt(4) << 4 | r.nextInt(4));
        b[0x100] = (byte) (0xc3 | r.nextInt(5) << 3); // (the other bits are flags)
        for (int at : new int[] {0x130, 0x131, 0x132, 0x133, 0x134, 0x136, 0x137, 0x13b, 0x13c, 0x13e, 0x13f, 0x140}) {
            b[at] = (byte) (10 * r.nextInt(9));
        }
        return b;
    }

    static byte[] enemies(Map<String, byte[]> records) {
        return table(records, 0);
    }

    /** The bytes of one record. */
    static byte[] record(byte[] table, String name) {
        ByteBuffer b = ByteBuffer.wrap(table);
        for (int i = 0; i < b.getInt(4); i++) {
            int at = 16 + 32 * i;
            int length = 0;
            while (length < 16 && table[at + length] != 0) length++;
            if (new String(table, at, length, StandardCharsets.US_ASCII).equals(name)) {
                int from = b.getInt(at + 16);
                return Arrays.copyOfRange(table, from, from + b.getInt(at + 20));
            }
        }
        throw new AssertionError(name);
    }
}
