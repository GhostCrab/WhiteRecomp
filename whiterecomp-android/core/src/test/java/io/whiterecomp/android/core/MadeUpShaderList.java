// SPDX-License-Identifier: GPL-3.0-or-later
// The Runtime's vk_pipelist.bin with made-up combinations, for the tests. Its layout is the real one: pc/'s StarterListCommandTest reads
// the App's own starter list, put together from four real files, with the same code.
package io.whiterecomp.android.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

final class MadeUpShaderList {
    static final int HEADER = 12;
    static final int RECORD = 272;

    private MadeUpShaderList() {}

    /** One combination for each {vertex, pixel, samples}; another of the same two is told apart by a fourth number. */
    static byte[] combining(long[]... combinations) {
        ByteBuffer b = ByteBuffer.allocate(HEADER + RECORD * combinations.length).order(ByteOrder.LITTLE_ENDIAN);
        byte[] one = of(0);
        b.put(one, 0, HEADER);
        for (long[] c : combinations) {
            int at = b.position();
            b.put(one, HEADER, RECORD);
            b.putLong(at, c[0]).putLong(at + 8, c[1]);
            b.put(at + 16 + 17, (byte) c[2]);
            b.put(at + 16 + 9, (byte) (c.length > 3 ? c[3] : 0)); // (culling)
        }
        return b.array();
    }

    /** One combination for each number, no two numbers the same one. */
    static byte[] of(int... numbers) {
        ByteBuffer b = ByteBuffer.allocate(HEADER + RECORD * numbers.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put("XRCPL001".getBytes(StandardCharsets.US_ASCII)).putInt(256);
        for (int i = 0; i < numbers.length; i++) {
            int key = HEADER + RECORD * i + 16;
            b.putLong(key - 16, 0x1234_5678_9abc_def0L + numbers[i]).putLong(key - 8, 0x0fed_cba9_8765_4321L);
            b.put(key + 8, (byte) 3).put(key + 11, (byte) 2).put(key + 12, (byte) 1).put(key + 13, (byte) 1); // triangles; 2 attributes, 1 buffer, 1 target
            b.put(key + 17, (byte) 4).put(key + 22, (byte) 4).put(key + 40, (byte) 0xf); // MSAA 4x, a depth function, all colors
            b.putInt(key + 44, 44).putInt(key + 60, 130); // the targets' Vulkan formats
            b.put(key + 66, (byte) 2).put(key + 72, (byte) 1).put(key + 74, (byte) 4).putShort(key + 76, (short) 12); // position, then color
            b.putShort(key + 192, (short) 16);
        }
        return b.array();
    }
}
