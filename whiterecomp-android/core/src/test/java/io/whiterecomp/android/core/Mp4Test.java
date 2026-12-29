// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what is read of an MP4 before it stands in for a cutscene (Mp4), over made-up ones. "Nothing half made, half downloaded or half
// received is taken for whole": cut off at every byte, and damaged at every byte of its index.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class Mp4Test {
    @TempDir Path folder;

    private Mp4 read(byte[] bytes) throws IOException {
        return Mp4.read(Files.write(folder.resolve("a.mp4"), bytes));
    }

    @Test
    void aWholeOneSaysWhatIsInIt() throws IOException {
        Mp4 mp4 = read(new MadeUpMp4(849).bytes());
        assertEquals(849, mp4.frames());
        assertEquals(1280, mp4.width());
        assertEquals(720, mp4.height());
        assertEquals(28.328, mp4.seconds(), 0.001);
        assertEquals(28.331, mp4.soundSeconds(), 0.001); // (1,328 pieces)
        MadeUpMp4 silent = new MadeUpMp4(10);
        silent.sound = false;
        assertEquals(0, read(silent.bytes()).soundSeconds());
    }

    @Test
    void oneThatWasCutOffAnywhereIsRefused() throws IOException {
        byte[] whole = new MadeUpMp4(40).bytes();
        for (int length = 0; length < whole.length; length++) {
            byte[] cut = Arrays.copyOf(whole, length);
            assertThrows(Mp4.Bad.class, () -> read(cut), "cut off at " + length);
        }
    }

    /** 64 MB of them took a PC 14 seconds, and nothing ended it meanwhile (the security review of ticket 87). */
    @Test
    void oneMadeOfTinyBoxesIsNotReadToItsEnd() throws IOException {
        byte[] whole = new MadeUpMp4(40).bytes();
        assertEquals(40, read(behind(100, whole)).frames());
        assertEquals("it has too many boxes", assertThrows(Mp4.Bad.class, () -> read(behind(1_000, whole))).getMessage());
    }

    /** The boxes of a file behind so many empty ones: the places in its index still lie in it. */
    private static byte[] behind(int empty, byte[] whole) {
        java.nio.ByteBuffer all = java.nio.ByteBuffer.allocate(8 * empty + whole.length);
        for (int i = 0; i < empty; i++) all.putInt(8).put(new byte[] {'f', 'r', 'e', 'e'});
        return all.put(whole).array();
    }

    /** One that came with its index in front, as Upstream's have it, and lost its end. */
    @Test
    void picturesBehindTheEndOfTheFileAreRefused() throws IOException {
        byte[] whole = new MadeUpMp4(40).bytes();
        int noise = 40 + new MadeUpMp4(40).soundPieces;
        int ftyp = 24 + 32; // (and "free")
        byte[] moovFirst = new byte[whole.length - noise]; // (the places in it still name the bytes that are gone)
        System.arraycopy(whole, 0, moovFirst, 0, ftyp);
        System.arraycopy(whole, ftyp + 16 + noise, moovFirst, ftyp, whole.length - ftyp - 16 - noise);
        // (each place is moved past the end, as it would be in a long file)
        int co64 = indexOf(moovFirst, "co64");
        for (int at = co64 + 12; at < co64 + 12 + 8 * 20; at += 8) moovFirst[at + 4] = 1; // (16 MB on)
        assertEquals("it ends early", assertThrows(Mp4.Bad.class, () -> read(moovFirst)).getMessage());
    }

    private static int indexOf(byte[] in, String word) {
        for (int i = 0; i < in.length; i++) {
            if (new String(in, i, Math.min(word.length(), in.length - i), java.nio.charset.StandardCharsets.ISO_8859_1).equals(word)) return i;
        }
        throw new AssertionError("no " + word);
    }

    /** It may come from a PC: whatever stands in it ends in an answer or a refusal, and in no time. */
    @Test
    void anyDamageEndsInAnAnswerOrARefusal() throws IOException {
        byte[] whole = new MadeUpMp4(20).bytes();
        Random random = new Random(1);
        for (int round = 0; round < 4000; round++) {
            byte[] damaged = whole.clone();
            for (int n = 0; n <= round % 4; n++) damaged[random.nextInt(damaged.length)] = (byte) (round % 3 == 0 ? 0xff : random.nextInt());
            try {
                read(damaged);
            } catch (Mp4.Bad e) {
                // (refused)
            }
        }
    }

    @Test
    void whatIsNoMp4IsRefused() {
        assertThrows(Mp4.Bad.class, () -> read(MadeUpCutscenes.file(1, 5000)));
        assertThrows(Mp4.Bad.class, () -> read(new byte[0]));
    }
}
