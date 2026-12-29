// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * A smaller cutscene, made up: the boxes of a real one round a byte of noise for each picture and each piece of sound. By the index of the MP4
 * that the Nova made of z020_us (2026-12-28): "ftyp", "free", "mdat" with a length of 64 bits, and "moov" behind it with the sound's track
 * first, in pieces of 1,024 at 48,000, then the pictures', 848 at 3,003 of 90,000 parts of a second, both with places of 64 bits.
 */
final class MadeUpMp4 {
    int frames;
    int width = 1280;
    int height = 720;
    /** Of 90,000 parts of a second, each picture's: 29.97 a second. */
    int step = 3003;
    int soundPieces;
    boolean sound = true;

    /** One as the converter makes it for so many frames: the sound a whole piece longer at most. */
    MadeUpMp4(int frames) {
        this.frames = frames;
        soundPieces = (int) Math.ceil(frames * 1001 / 30000.0 * 48000 / 1024);
    }

    static byte[] of(CutsceneIndex.Scene scene) {
        return new MadeUpMp4(scene.frames()).bytes();
    }

    byte[] bytes() {
        byte[] ftyp = box("ftyp", ascii("mp42"), ints(0), ascii("isommp42"));
        byte[] noise = new byte[frames + soundPieces];
        new Random(frames).nextBytes(noise);
        byte[] free = box("free", new byte[24]);
        byte[] mdat = join(ints(1), ascii("mdat"), ByteBuffer.allocate(8).putLong(noise.length + 16).array(), noise);
        int from = ftyp.length + free.length + 16;
        byte[] picture = box("avc1", new byte[24], ByteBuffer.allocate(4).putShort((short) width).putShort((short) height).array(), new byte[50]);
        byte[] video = track("vide", 90_000, picture, frames, step, from);
        byte[] audio = sound ? track("soun", 48_000, box("mp4a", new byte[28]), soundPieces, 1024, from + frames) : new byte[0];
        return join(ftyp, free, mdat, box("moov", box("mvhd", new byte[100]), audio, video));
    }

    /** All samples of one byte, two in the first run's parts and what is left in the last. */
    private static byte[] track(String kind, int scale, byte[] entry, int samples, int step, int from) {
        int chunks = (samples + 1) / 2;
        ByteBuffer places = ByteBuffer.allocate(8 + 8 * chunks).putInt(0).putInt(chunks);
        for (int i = 0; i < chunks; i++) places.putLong(from + 2 * i);
        ByteBuffer sizes = ByteBuffer.allocate(12 + 4 * samples).putInt(0).putInt(0).putInt(samples);
        for (int i = 0; i < samples; i++) sizes.putInt(1);
        byte[] runs = samples % 2 == 0 ? ints(0, 1, 1, 2, 1) : ints(0, 2, 1, 2, 1, chunks, 1, 1);
        byte[] table = box("stbl", box("stsd", ints(0, 1), entry), box("stts", ints(0, 1, samples, step)), box("stsz", sizes.array()), box("stsc", runs),
                box("co64", places.array()));
        return box("trak", box("tkhd", new byte[84]), box("mdia", box("mdhd", ints(0, 0, 0, scale, samples * step, 0)), box("hdlr", ints(0, 0), ascii(kind), new byte[13]),
                box("minf", table)));
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] ints(int... values) {
        ByteBuffer out = ByteBuffer.allocate(4 * values.length);
        for (int v : values) out.putInt(v);
        return out.array();
    }

    private static byte[] box(String type, byte[]... inside) {
        byte[] all = join(inside);
        return join(ints(all.length + 8), ascii(type), all);
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] part : parts) all.write(part, 0, part.length);
        return all.toByteArray();
    }
}
