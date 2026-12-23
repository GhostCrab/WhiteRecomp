// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.charset.StandardCharsets;

/**
 * Saves for the tests, none of them anybody's: as many bytes as the game's, with what the App reads where the game has it (compared
 * with real ones by ticket 27). Eight bytes that say nothing here; the description, ended by a zero; from byte 264 on the
 * number and the chapter once more, in UTF-16, which nothing reads; then the game itself, here one byte all over.
 */
final class MadeUpSave {
    static final int BYTES = 300_600;

    private MadeUpSave() {}

    /**
     * @param description each char a byte, so that the game's own ones stand there as they are: {@code "\u0085W"} is its dash
     * @param game tells two Saves with the same description apart
     */
    static byte[] of(String description, int game) {
        byte[] b = new byte[BYTES];
        b[0] = 0x0d;
        b[4] = 0x60;
        b[5] = 0x40;
        b[7] = 0x48;
        put(b, 8, description.getBytes(StandardCharsets.ISO_8859_1));
        b[0x107] = 1;
        put(b, 0x108, "Save Data 01, Chapter 3, Play Time: 004:12:10".getBytes(StandardCharsets.UTF_16LE));
        for (int i = 0x208; i < b.length; i++) b[i] = (byte) game;
        return b;
    }

    private static void put(byte[] into, int at, byte[] what) {
        System.arraycopy(what, 0, into, at, what.length);
    }
}
