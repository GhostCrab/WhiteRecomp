// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.zip.Inflater;
import org.junit.jupiter.api.Test;

class ZlibTest {
    @Test
    void whatItPacksUnpacksToTheSame() throws Exception {
        Random random = new Random(61);
        for (int length : new int[] {0, 1, 2, 3, 300, 40000, 100000}) {
            byte[] data = new byte[length];
            for (int i = 0; i < length; i++) data[i] = (byte) (random.nextInt(8) == 0 ? random.nextInt(256) : i / 300);
            byte[] packed = Zlib.compress(data);
            Inflater inflater = new Inflater();
            inflater.setInput(packed);
            byte[] out = new byte[length + 1];
            int at = 0;
            while (!inflater.finished()) at += inflater.inflate(out, at, out.length - at);
            assertEquals(length, at);
            assertArrayEquals(data, java.util.Arrays.copyOf(out, at));
            assertTrue(length < 1000 || packed.length < length, "a repeating file gets smaller");
        }
    }
}
