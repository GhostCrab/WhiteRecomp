// SPDX-License-Identifier: GPL-3.0-or-later
// A game folder with made-up archives and shaders, for the tests. The layouts are the game's: an archive's list of files (a header of three
// numbers, a record of 8 bytes for each file, the zlib-packed chunks of "sector:size:packed:path" names), entries at sectors of 2048 bytes,
// the zone lists as entries of the first archive, shader bytecode with the CTAB comment the game's has, and material blocks ("SEDBshd", its
// size at 0x10). Checked against the owner's copy by pc/'s ShaderListCommand, which reads the real game with the same code.
package io.whiterecomp.android.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;

final class MadeUpGame {
    static final boolean PIXEL = true;
    static final boolean VERTEX = false;

    private final Map<String, byte[]> first = new LinkedHashMap<>();
    private final Map<String, byte[]> scripts = new LinkedHashMap<>();
    private final Map<String, Map<String, byte[]>> zones = new LinkedHashMap<>();
    private byte[] program = new byte[0];

    /** A shader, told apart by its number. */
    static byte[] shader(boolean pixel, int number) {
        ByteBuffer b = ByteBuffer.allocate(4 * 8).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(pixel ? 0xffff0300 : 0xfffe0300);
        b.putInt(0x0002fffe).put("CTAB".getBytes(StandardCharsets.US_ASCII)).putInt(number); // a comment of two words
        b.putInt(0x02000001).putInt(0x800f0800).putInt(0xa0e40000); // mov oC0, c0
        b.putInt(0x0000ffff);
        return b.array();
    }

    static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.write(part, 0, part.length);
        return out.toByteArray();
    }

    /** A material's shader block: one vertex shader and its pixel shaders. */
    static byte[] material(byte[]... shaders) {
        byte[] body = join(shaders);
        ByteBuffer b = ByteBuffer.allocate(0x40 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("SEDBshd".getBytes(StandardCharsets.US_ASCII));
        b.putInt(0x10, b.capacity());
        b.position(0x40);
        b.put(body);
        return b.array();
    }

    MadeUpGame file(String path, byte[] bytes) {
        first.put(path, bytes);
        return this;
    }

    MadeUpGame scriptFile(String path, byte[] bytes) {
        scripts.put(path, bytes);
        return this;
    }

    /** A file of an area's archive ("z001u"), or of its second one ("z001u/2"). */
    MadeUpGame zoneFile(String zone, String path, byte[] bytes) {
        zones.computeIfAbsent(zone, z -> new LinkedHashMap<>()).put(path, bytes);
        return this;
    }

    MadeUpGame program(byte[] bytes) {
        program = bytes;
        return this;
    }

    /** Writes the game's folder. @return it */
    Path write(Path folder) throws IOException {
        Path data = folder.resolve("white_data");
        Files.createDirectories(data.resolve("sys"));
        Files.createDirectories(data.resolve("zone"));
        Files.createDirectories(data.resolve("prog/win/bin"));
        Files.write(data.resolve("prog/win/bin/ffxiiiimg.exe"), program);
        Map<String, byte[]> all = new LinkedHashMap<>(first);
        for (Map.Entry<String, Map<String, byte[]>> zone : zones.entrySet()) {
            byte[][] written = archive(zone.getValue());
            String[] name = zone.getKey().split("/");
            String second = name.length > 1 ? name[1] : "";
            Files.write(data.resolve("zone/white_" + name[0] + "_img" + second + ".win32.bin"), written[1]);
            all.put("zone/filelist_" + name[0] + ".win32.bin" + second, written[0]);
        }
        byte[][] written = archive(all);
        Files.write(data.resolve("sys/filelistu.win32.bin"), written[0]);
        Files.write(data.resolve("sys/white_imgu.win32.bin"), written[1]);
        written = archive(scripts);
        Files.write(data.resolve("sys/filelist_scru.win32.bin"), written[0]);
        Files.write(data.resolve("sys/white_scru.win32.bin"), written[1]);
        return folder;
    }

    /** The list and the archive. Every other entry is packed, as the game's are some and some. */
    static byte[][] archive(Map<String, byte[]> files) {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        List<String> names = new ArrayList<>();
        int i = 0;
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            byte[] bytes = file.getValue();
            byte[] stored = i++ % 2 == 0 ? bytes : deflate(bytes);
            names.add(Long.toHexString(data.size() / 2048) + ":" + Integer.toHexString(bytes.length) + ":" + Integer.toHexString(stored.length) + ":" + file.getKey());
            data.write(stored, 0, stored.length);
            while (data.size() % 2048 != 0) data.write(0);
        }
        // (two names to a chunk, so that there is more than one chunk)
        ByteBuffer records = ByteBuffer.allocate(8 * names.size()).order(ByteOrder.LITTLE_ENDIAN);
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        List<int[]> infos = new ArrayList<>();
        for (int from = 0; from < names.size(); from += 2) {
            ByteArrayOutputStream chunk = new ByteArrayOutputStream();
            for (int k = from; k < Math.min(from + 2, names.size()); k++) {
                records.putInt(k).putShort((short) (from / 2)).putShort((short) chunk.size());
                byte[] name = (names.get(k) + "\0").getBytes(StandardCharsets.US_ASCII);
                chunk.write(name, 0, name.length);
            }
            byte[] packed = deflate(chunk.toByteArray());
            infos.add(new int[] {chunk.size(), packed.length, chunks.size()});
            chunks.write(packed, 0, packed.length);
        }
        int table = 12 + records.capacity();
        int start = table + 12 * infos.size();
        ByteBuffer list = ByteBuffer.allocate(start + chunks.size()).order(ByteOrder.LITTLE_ENDIAN);
        list.putInt(table).putInt(start).putInt(names.size()).put(records.array());
        for (int[] info : infos) list.putInt(info[0]).putInt(info[1]).putInt(info[2]);
        list.put(chunks.toByteArray());
        return new byte[][] {list.array(), data.toByteArray()};
    }

    private static byte[] deflate(byte[] bytes) {
        Deflater deflater = new Deflater();
        deflater.setInput(bytes);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] block = new byte[4096];
        while (!deflater.finished()) out.write(block, 0, deflater.deflate(block));
        deflater.end();
        return out.toByteArray();
    }
}
