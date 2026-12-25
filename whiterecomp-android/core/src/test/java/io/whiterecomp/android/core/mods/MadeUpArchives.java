// SPDX-License-Identifier: GPL-3.0-or-later
// Made-up archives of the game's layout (GameArchive.java) for the tests of the changed set: a list of files with its names in
// zlib-packed chunks, entries at sectors of 2048 bytes, packed where that is smaller, the zone lists as entries of the main
// archive; the Seventh Ark's zone with a text file and minimap tiles. The layouts were checked against the owner's copy by the
// comparison with Upstream's launcher (pc/'s ModFilesCommand).
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.archive.Ztr;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;

public final class MadeUpArchives {
    static final String TEXT = "txtres/zone/z105/txtres_us.ztr";
    static final String TILE = "scene/lay/scene00105/bin/scene00105_01_split_00.win32.imgb";
    static final String PLAIN = "scene/other/plain.bin";

    /** An archive: its list and its data. */
    public record Archive(byte[] list, byte[] data) {}

    /** The list's chunks have {@code perChunk} names each. */
    public static Archive archive(Map<String, byte[]> entries, int perChunk) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            byte[] content = entry.getValue();
            byte[] stored = deflate(content);
            if (stored.length >= content.length) stored = content;
            while (data.size() % 2048 != 0) data.write(0);
            names.add(String.format("%x:%x:%x:%s", data.size() / 2048, content.length, stored.length, entry.getKey()));
            data.write(stored);
        }
        int count = (names.size() + perChunk - 1) / perChunk;
        ByteBuffer records = ByteBuffer.allocate(8 * names.size()).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer table = ByteBuffer.allocate(12 * count).order(ByteOrder.LITTLE_ENDIAN);
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        for (int c = 0; c < count; c++) {
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            for (int i = c * perChunk; i < Math.min(names.size(), (c + 1) * perChunk); i++) {
                records.putInt(1000 + i).putShort((short) c).putShort((short) text.size());
                text.write(names.get(i).getBytes(StandardCharsets.US_ASCII));
                text.write(0);
            }
            byte[] packed = deflate(text.toByteArray());
            table.putInt(text.size()).putInt(packed.length).putInt(chunks.size());
            chunks.write(packed);
        }
        int tableAt = 12 + 8 * names.size();
        ByteArrayOutputStream list = new ByteArrayOutputStream();
        list.write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).putInt(tableAt).putInt(tableAt + 12 * count).putInt(names.size()).array());
        list.write(records.array());
        list.write(table.array());
        list.write(chunks.toByteArray());
        return new Archive(list.toByteArray(), data.toByteArray());
    }

    static byte[] deflate(byte[] content) {
        Deflater deflater = new Deflater();
        deflater.setInput(content);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf));
        deflater.end();
        return out.toByteArray();
    }

    /** A text file with the Ark's IDs, its lines empty as the game's are, and one other line. */
    static byte[] arkText() throws IOException {
        byte[] empty = {0, 1};
        return new Ztr(Arrays.asList("$m_z105_f083_1", "$m_z105fl_q1", "$other"),
                Arrays.asList(empty, empty, Ztr.line("Stays"))).encode();
    }

    /** A tile: a light square in the middle of nothing, as DXT1. */
    static byte[] tile(int size) {
        int[] pixels = new int[size * size];
        for (int y = size / 4; y < size / 2; y++) for (int x = size / 4; x < size / 2; x++) pixels[y * size + x] = 0xffc0c0c0;
        return Dxt1.encode(pixels, size, size);
    }

    /** A game folder "FINAL FANTASY XIII" with these regions, each with a main archive, an empty models' one and the Ark's zone. */
    static Path game(Path at, String... regions) throws IOException {
        return game(at, new byte[5000], regions);
    }

    /** The same with another last entry in each main archive, which gives it another size. */
    static Path game(Path at, byte[] last, String... regions) throws IOException {
        Path game = at.resolve("FINAL FANTASY XIII");
        Path sys = Files.createDirectories(game.resolve("white_data/sys"));
        Path zone = Files.createDirectories(game.resolve("white_data/zone"));
        for (String r : regions) {
            Map<String, byte[]> zoneEntries = new LinkedHashMap<>();
            zoneEntries.put(TEXT, arkText());
            zoneEntries.put(PLAIN, new byte[] {1, 2, 3});
            zoneEntries.put(TILE, tile(512));
            Archive z = archive(zoneEntries, 2);
            Files.write(zone.resolve("white_z105" + r + "_img.win32.bin"), z.data());
            Map<String, byte[]> main = new LinkedHashMap<>();
            main.put("db/first.bin", "first entry of the main archive".getBytes(StandardCharsets.US_ASCII));
            main.put("zone/filelist_z105" + r + ".win32.bin", z.list());
            main.put("db/last.bin", last);
            write(sys, "filelist" + r, "white_img" + r, archive(main, 2));
            write(sys, "filelist_scr" + r, "white_scr" + r, archive(Map.of("chr/a.trb", new byte[] {9}), 2));
        }
        return game;
    }

    private static void write(Path sys, String list, String data, Archive archive) throws IOException {
        Files.write(sys.resolve(list + ".win32.bin"), archive.list());
        Files.write(sys.resolve(data + ".win32.bin"), archive.data());
    }
}
