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
import java.util.Arrays;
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

    /** A vertex shader that reads these inputs: usage and number of each (Direct3D's: 0 position, 5 coordinates, 10 color), in registers from 0. */
    static byte[] reading(int number, int[]... inputs) {
        ByteBuffer b = ByteBuffer.allocate(4 * (5 + 3 * inputs.length)).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0xfffe0300);
        b.putInt(0x0002fffe).put("CTAB".getBytes(StandardCharsets.US_ASCII)).putInt(number);
        for (int i = 0; i < inputs.length; i++) b.putInt(0x0200001f).putInt(0x80000000 | inputs[i][0] | inputs[i][1] << 16).putInt(0x900f0000 | i);
        b.putInt(0x0000ffff);
        return b.array();
    }

    /** A mesh: the material it is drawn with, by its own name or by {@code reference} to another file's, its flag byte, and its vertex shape. */
    static byte[] mesh(String name, String reference, int flags, int stride, int[]... elements) {
        ByteBuffer decl = ByteBuffer.allocate(16 + 16 * elements.length);
        decl.putInt(elements.length).putInt(3).putInt(stride).putInt(0);
        // (each: place, how it is stored, how many components, what it is)
        for (int[] e : elements) decl.putInt(e[0]).putInt(e[1]).putInt(e[2]).putShort((short) e[3]).putShort((short) 0);
        ByteBuffer head = ByteBuffer.allocate(16);
        head.put(2, (byte) 2).put(3, (byte) flags);
        return container("MESH", chunk("HEAD", head.array()), chunk("STR\0", text(name)), chunk("RSID", text(reference)),
                chunk("STMS", new byte[16]), chunk("STMS", decl.array()));
    }

    /** A model block with its meshes. */
    static byte[] model(byte[]... meshes) {
        byte[] body = container("MDLC", container("MDL\0", meshes));
        ByteBuffer b = ByteBuffer.allocate(0x50 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("SEDBwrb".getBytes(StandardCharsets.US_ASCII));
        b.putInt(0x10, b.capacity());
        b.position(0x50);
        b.put(body);
        return b.array();
    }

    private static byte[] text(String text) {
        return Arrays.copyOf(text.getBytes(StandardCharsets.US_ASCII), Math.max(16, (text.length() / 16 + 1) * 16));
    }

    private static byte[] chunk(String tag, byte[] payload) {
        ByteBuffer b = ByteBuffer.allocate(16 + payload.length);
        b.put(tag.getBytes(StandardCharsets.US_ASCII)).putInt(0).putInt(16 + payload.length).putInt(16 + payload.length).put(payload);
        return b.array();
    }

    private static byte[] container(String tag, byte[]... children) {
        byte[] body = join(children);
        ByteBuffer b = ByteBuffer.allocate(32 + body.length);
        b.put(tag.getBytes(StandardCharsets.US_ASCII)).putInt(0).putInt(32 + body.length).putInt(32 + body.length).putInt(children.length);
        b.position(32);
        b.put(body);
        return b.array();
    }

    static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) out.write(part, 0, part.length);
        return out.toByteArray();
    }

    /** A material's shader block: one vertex shader and its pixel shaders, in files named after the material. */
    static byte[] material(byte[]... shaders) {
        return materialNamed("m", shaders);
    }

    static byte[] materialNamed(String name, byte[]... shaders) {
        return flagged(name, 0x18, shaders);
    }

    /** The same with this word of flags in its parameters' block. */
    static byte[] flagged(String name, int flags, byte[]... shaders) {
        ByteArrayOutputStream files = new ByteArrayOutputStream();
        for (int i = 0; i < shaders.length; i++) {
            String file = name + "_000." + (shaders[i][2] == -2 ? "vpo" : "fpo");
            // (a file: the place of its code, a number, the name's length, the name, and the code behind it)
            ByteBuffer b = ByteBuffer.allocate(16 + 12 + 32 + shaders[i].length);
            b.put("FILE".getBytes(StandardCharsets.US_ASCII)).putInt(0).putInt(b.capacity()).putInt(b.capacity());
            b.putInt(12 + 32).putInt(12).putInt(32).put(Arrays.copyOf(file.getBytes(StandardCharsets.US_ASCII), 32)).put(shaders[i]);
            files.write(b.array(), 0, b.capacity());
        }
        // (the parameters: the last block, whose size to the next one is 0; its first two bytes are the flags, little-endian)
        ByteBuffer parameters = ByteBuffer.allocate(32);
        parameters.put("PRAM".getBytes(StandardCharsets.US_ASCII)).putInt(0).putInt(32).putInt(0).put((byte) flags).put((byte) (flags >> 8));
        files.write(parameters.array(), 0, 32);
        ByteBuffer b = ByteBuffer.allocate(0x50 + files.size()).order(ByteOrder.LITTLE_ENDIAN);
        b.put("SEDBshd".getBytes(StandardCharsets.US_ASCII));
        b.putInt(0x10, b.capacity());
        b.position(0x30);
        b.put("SHD\0".getBytes(StandardCharsets.US_ASCII));
        b.order(ByteOrder.BIG_ENDIAN).putInt(0x40, shaders.length + 1);
        b.position(0x50);
        b.put(files.toByteArray());
        return b.array();
    }

    /** An effect's block with its shaders and one vertex stream: each value {place, storage, components, what it is}, the effects' numbers. */
    static byte[] effect(byte[] shaders, int stride, int[]... values) {
        ByteBuffer stream = ByteBuffer.allocate(28 + 10 * values.length + 2).order(ByteOrder.LITTLE_ENDIAN);
        stream.putShort((short) 0).putShort((short) 4).putShort((short) stride).putShort((short) values.length);
        stream.position(28);
        for (int[] v : values) stream.put((byte) v[2]).put((byte) v[1]).put((byte) v[3]).put((byte) 0).putInt(16);
        // (the places stand behind all the values)
        ByteBuffer places = ByteBuffer.allocate(2 * values.length).order(ByteOrder.LITTLE_ENDIAN);
        for (int[] v : values) places.putShort((short) v[0]);
        stream.position(28 + 8 * values.length);
        stream.put(places.array());
        byte[] body = stream.array();
        ByteBuffer b = ByteBuffer.allocate(0x40 + 12 + body.length + shaders.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("SEDBvanm".getBytes(StandardCharsets.US_ASCII));
        b.putInt(0x10, b.capacity());
        b.position(0x40);
        b.putInt(0x0b).putInt(4 + body.length).putInt(1).put(body).put(shaders);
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
