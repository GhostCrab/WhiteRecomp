// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The shape of the vertices that a draw reads, as the Runtime's key holds it (ShaderList.java): for each input of the vertex shader, in the order
 * of its registers, where in the vertex it lies and in which format, and the buffers with their strides. It follows from the vertex shader's
 * declared inputs and the mesh's vertex shape: an input that the mesh has no value for reads zeros from buffer 15, as the Runtime does it.
 *
 * @param attributes how many inputs, {@code buffers} how many buffers, and {@code block} the key's 192 bytes of them, from its offset 64
 */
record VertexLayout(int attributes, int buffers, ByteBuffer block) {
    static final int BLOCK = 16 * 8 + 16 * 4;
    private static final int ZEROS = 15; // the Runtime's buffer of zeros
    private static final int NOTHING = 255;

    /** An input of a vertex shader: its register, and what it wants (Direct3D's usage and number). */
    record Input(int register, int usage, int number) {}

    /** The layout, or nothing when the mesh stores a value in a way not met before. */
    static Optional<VertexLayout> of(List<Input> inputs, GameModels.Declaration mesh) {
        ByteBuffer block = ByteBuffer.allocate(BLOCK).order(ByteOrder.LITTLE_ENDIAN);
        boolean zeros = false;
        int n = 0;
        List<Input> ordered = new ArrayList<>(inputs);
        ordered.sort((a, b) -> Integer.compare(a.register(), b.register()));
        for (Input input : ordered) {
            GameModels.Element element = null;
            for (GameModels.Element e : mesh.elements()) {
                if (wants(e.usage(), input)) element = e;
            }
            int format = element == null ? NOTHING : format(element.storage(), element.components());
            if (element != null && format < 0) return Optional.empty();
            block.put(8 * n, (byte) input.register()).put(8 * n + 1, (byte) (element == null ? ZEROS : 0)).put(8 * n + 2, (byte) format);
            block.putShort(8 * n + 4, (short) (element == null ? 0 : element.offset()));
            zeros |= element == null;
            n++;
        }
        block.putShort(128, (short) mesh.stride());
        if (zeros) block.put(128 + 4 + 2, (byte) ZEROS);
        return Optional.of(new VertexLayout(n, zeros ? 2 : 1, block.asReadOnlyBuffer()));
    }

    /** Whether the game's number for a mesh's value is what a shader's input wants (found by comparing with what was drawn: ticket 70). */
    private static boolean wants(int usage, Input input) {
        int[] meaning = switch (usage) {
            case 0 -> new int[] {0, 0}; // position
            case 2 -> new int[] {3, 0}; // normal
            case 3 -> new int[] {10, 0}; // color
            case 4 -> new int[] {10, 1};
            case 8, 9, 10, 11 -> new int[] {5, usage - 8}; // texture coordinates
            case 13, 14, 15 -> new int[] {5, usage - 8}; // the skinning's and tangent space's, as coordinates 5 to 7
            default -> null;
        };
        return meaning != null && meaning[0] == input.usage() && meaning[1] == input.number();
    }

    /** Direct3D's vertex format (D3DDECLTYPE) for the game's storage and component numbers, -1 for a pair not met. */
    private static int format(int storage, int components) {
        return switch (storage * 16 + components) {
            case 0x44 -> 7; // SHORT4
            case 0x34 -> 8; // UBYTE4N
            case 0x22 -> 15; // FLOAT16_2
            case 0x24 -> 16; // FLOAT16_4
            case 0x64 -> 5; // UBYTE4
            case 0x13 -> 2; // FLOAT3
            default -> -1;
        };
    }
}
