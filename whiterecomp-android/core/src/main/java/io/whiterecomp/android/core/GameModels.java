// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * What an entry of the game's archives says about its models: the materials, with the shaders each holds, and the meshes, with the material each
 * is drawn with and the shape of its vertices (docs/upstream-touchpoints.md, "Shaders in the game's files"). Numbers are big-endian, but for
 * the size of a block itself. Only what {@code GameShaders} needs is read.
 */
final class GameModels {
    /**
     * A material's block: its name, where it lies, and its word of flags, from which the game's code sets how it is drawn
     * ({@code ModelCombinations}); -1 when the block has none to read.
     */
    record Material(String name, int flags, int from, int to) {}

    /**
     * A mesh. {@code reference} is the material's name where the material is in another file, and empty where it is the file's own, named like the
     * mesh ({@code name}).
     */
    record Mesh(String name, String reference, Declaration declaration) {}

    /** The vertex shape: the bytes of one vertex, and what lies where in them. */
    record Declaration(int stride, List<Element> elements) {}

    /** One value of a vertex: where it lies, how it is stored (two numbers of the game's), and what it is (the game's number). */
    record Element(int offset, int storage, int components, int usage) {}

    private static final byte[] MATERIAL = {'S', 'E', 'D', 'B', 's', 'h', 'd'};
    private static final byte[] MODEL = {'S', 'E', 'D', 'B', 'w', 'r', 'b'};
    private static final Pattern NUMBER = Pattern.compile("_\\d{3}\\.vpo$|\\.vpo$");

    private GameModels() {}

    /** The material blocks, in order. */
    static List<Material> materials(byte[] b) {
        List<Material> materials = new ArrayList<>();
        for (int i = 0; i + 0x14 <= b.length; i++) {
            if (b[i] != 'S' || !at(b, i, MATERIAL)) continue;
            int size = little(b, i + 0x10);
            if (size < 0x14 || size > b.length - i) continue;
            materials.add(material(b, i, i + size));
            i += size - 1;
        }
        return materials;
    }

    /** The name that the block's vertex shader file has, without its number (empty when there is none), and the flags of its {@code PRAM}. */
    private static Material material(byte[] b, int from, int to) {
        String name = "";
        int flags = -1;
        if (to - from < 0x50 || little(b, from + 0x30) != 0x00444853) return new Material(name, flags, from, to); // "SHD"
        int count = big(b, from + 0x40);
        long at = from + 0x50L;
        for (int i = 0; i < count && at + 0x1c <= to; i++) {
            int p = (int) at;
            int size = big(b, p + 12) != 0 ? big(b, p + 12) : big(b, p + 8);
            if (size < 16) break;
            if (b[p] == 'F' && b[p + 1] == 'I' && b[p + 2] == 'L' && b[p + 3] == 'E') {
                String file = text(b, p + 0x1c, Math.min(to, p + 0x1c + 64));
                if (file.endsWith(".vpo")) name = NUMBER.matcher(file).replaceFirst("");
            } else if (b[p] == 'P' && b[p + 1] == 'R' && b[p + 2] == 'A' && b[p + 3] == 'M' && p + 18 <= to) {
                flags = (b[p + 16] & 0xff) | (b[p + 17] & 0xff) << 8;
            }
            at += size;
        }
        return new Material(name, flags, from, to);
    }

    /** The meshes of every model block; a block that isn't laid out as known gives what it did up to there. */
    static List<Mesh> meshes(byte[] b) {
        List<Mesh> meshes = new ArrayList<>();
        for (int i = 0; i + 0x50 <= b.length; i++) {
            if (b[i] != 'S' || !at(b, i, MODEL)) continue;
            int size = little(b, i + 0x10);
            if (size < 0x50 || size > b.length - i) continue;
            chunks(b, i + 0x50, i + size, new Pieces(), meshes);
            i += size - 1;
        }
        return meshes;
    }

    /** A mesh as its chunks are met. */
    private static final class Pieces {
        String name = "";
        String reference = "";
        int streams;
        Declaration declaration;
    }

    /** Chunks: a tag of four characters, four bytes, the size and the size to the next one. A container's header is 32 bytes long. */
    private static void chunks(byte[] b, int from, int to, Pieces mesh, List<Mesh> meshes) {
        long at = from;
        while (at + 16 <= to) {
            int p = (int) at;
            String tag = new String(b, p, 4, StandardCharsets.ISO_8859_1);
            int size = big(b, p + 8);
            int step = big(b, p + 12) != 0 ? big(b, p + 12) : size;
            if (size < 16 || step < 16 || p + (long) size > to) return;
            if (tag.equals("MDLC") || tag.equals("MDL\0")) {
                if (size >= 32) chunks(b, p + 32, p + size, mesh, meshes);
            } else if (tag.equals("MESH")) {
                Pieces own = new Pieces();
                if (size >= 32) chunks(b, p + 32, p + size, own, meshes);
                if (own.declaration != null) meshes.add(new Mesh(own.name, own.reference, own.declaration));
            } else if (tag.equals("STR\0")) {
                mesh.name = text(b, p + 16, p + size);
            } else if (tag.equals("RSID")) {
                mesh.reference = text(b, p + 16, p + size);
            } else if (tag.equals("STMS") && ++mesh.streams == 2) { // (the first is the triangles)
                mesh.declaration = declaration(b, p + 16, p + size);
            }
            at += step;
        }
    }

    private static Declaration declaration(byte[] b, int from, int to) {
        if (to - from < 16) return null;
        int count = big(b, from);
        int stride = big(b, from + 8);
        if (count <= 0 || count > 16 || from + 16L + 16L * count > to || stride <= 0 || stride > 0xffff) return null;
        List<Element> elements = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int e = from + 16 + 16 * i;
            elements.add(new Element(big(b, e), big(b, e + 4), big(b, e + 8), (b[e + 12] & 0xff) << 8 | (b[e + 13] & 0xff)));
        }
        return new Declaration(stride, Collections.unmodifiableList(elements));
    }

    private static String text(byte[] b, int from, int to) {
        int end = from;
        while (end < to && b[end] != 0) end++;
        return new String(b, from, Math.max(0, end - from), StandardCharsets.ISO_8859_1);
    }

    private static boolean at(byte[] b, int i, byte[] name) {
        if (i + name.length > b.length) return false;
        for (int k = 0; k < name.length; k++) {
            if (b[i + k] != name[k]) return false;
        }
        return true;
    }

    private static int little(byte[] b, int i) {
        return (b[i] & 0xff) | (b[i + 1] & 0xff) << 8 | (b[i + 2] & 0xff) << 16 | (b[i + 3] & 0xff) << 24;
    }

    private static int big(byte[] b, int i) {
        return Integer.reverseBytes(little(b, i));
    }
}
