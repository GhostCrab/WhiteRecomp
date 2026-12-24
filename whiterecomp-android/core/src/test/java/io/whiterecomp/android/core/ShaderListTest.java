// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the Runtime's lists of shader combinations, read, put together and written as the Runtime does it.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class ShaderListTest {
    private static ShaderList list(byte[] file) {
        return ShaderList.read(file).orElseThrow(() -> new AssertionError("not a list of this version"));
    }

    @Test
    void listsArePutTogetherWithoutDoublesInTheirOrder() {
        ShaderList all = list(MadeUpShaderList.of(1, 2, 3));
        assertEquals(2, all.add(list(MadeUpShaderList.of(5, 3, 4, 1))));
        assertEquals(0, all.add(list(MadeUpShaderList.of(4, 5))));
        assertEquals(5, all.size());
        assertArrayEquals(MadeUpShaderList.of(1, 2, 3, 5, 4), all.bytes());
    }

    @Test
    void aBrokenRecordIsLeftOutAndTheOthersStay() {
        int second = MadeUpShaderList.HEADER + MadeUpShaderList.RECORD;
        int key = second + 16;
        // (each a thing the Runtime takes no record with: pl_rec_ok and pl_valid in its vk_d3d9.c)
        int[][] faults = {{key, 7}, {key + 4, 7}, {key + 8, 5}, {key + 9, 4}, {key + 11, 17}, {key + 13, 5}, {key + 17, 3}, {key + 22, 9}, {key + 25, 9},
            {key + 33, 2}, {key + 34, 18}, {key + 40, 16}, {key + 64, 16}, {key + 65, 9}, {key + 66, 17}, {key + 194, 16}};
        for (int[] fault : faults) {
            byte[] file = MadeUpShaderList.of(1, 2, 3);
            file[fault[0]] = (byte) fault[1];
            ShaderList read = list(file);
            assertArrayEquals(MadeUpShaderList.of(1, 3), read.bytes(), "byte " + (fault[0] - key) + " of the key");
            assertEquals(1, read.broken());
        }
        byte[] noShader = MadeUpShaderList.of(1, 2, 3);
        Arrays.fill(noShader, second + 8, second + 16, (byte) 0);
        assertEquals(2, list(noShader).size());
    }

    /** A game that was ended while it wrote, or a list copied while one runs. */
    @Test
    void aRecordCutShortAtTheEndIsLeftOut() {
        byte[] file = MadeUpShaderList.of(1, 2, 3);
        ShaderList read = list(Arrays.copyOf(file, file.length - 100));
        assertArrayEquals(MadeUpShaderList.of(1, 2), read.bytes());
        assertEquals(1, read.broken());
    }

    @Test
    void aListOfAnotherVersionIsNone() {
        byte[] otherKey = MadeUpShaderList.of(1, 2);
        otherKey[8] = 4; // (a key of 260 bytes)
        byte[] otherMark = MadeUpShaderList.of(1, 2);
        otherMark[7] = '2';
        for (byte[] file : new byte[][] {otherKey, otherMark, new byte[0], "XRCPL001".getBytes()}) {
            assertTrue(ShaderList.read(file).isEmpty());
        }
        assertEquals(0, list(MadeUpShaderList.of()).size());
    }

    /** Windows runs of an old Runtime left these: what follows one is out of step, and could pass for records it isn't. */
    @Test
    void aListWithASecondHeaderInsideIsNone() {
        byte[] first = MadeUpShaderList.of(1);
        byte[] second = MadeUpShaderList.of(2);
        byte[] both = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        assertTrue(ShaderList.read(both).isEmpty());
    }
}
