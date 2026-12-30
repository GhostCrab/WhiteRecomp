// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/**
 * The game's cutscene files, made up: the container of a real one (z020_us and z016_us of the owner's copy, 2026-12-28) round noise. "WMP",
 * a zero and "Ver:0.01" in 16 bytes; then for each cutscene "KB2i", its length less 8, the number of frames, the largest frame, 0, the
 * frames again, 1280, 720 and the rate as a fraction.
 */
final class MadeUpCutscenes {
    static final int HEADER = 16;

    private MadeUpCutscenes() {}

    /** @param sizes of its cutscenes in bytes, each with its header of 48 at least; the frames are 100 for the first, 200 for the second ... */
    static byte[] file(int seed, int... sizes) {
        int all = HEADER;
        for (int size : sizes) all += size;
        byte[] bytes = new byte[all];
        new Random(seed).nextBytes(bytes);
        ByteBuffer out = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        out.put("WMP\0Ver:0.01\0\0\0\0".getBytes(StandardCharsets.US_ASCII));
        int at = HEADER;
        for (int i = 0; i < sizes.length; i++) {
            int frames = 100 * (i + 1);
            out.position(at);
            out.put("KB2i".getBytes(StandardCharsets.US_ASCII)).putInt(sizes[i] - 8).putInt(frames).putInt(168_656).putInt(frames).putInt(1280).putInt(720)
                    .putInt(5_000_000).putInt(166_833);
            at += sizes[i];
        }
        return bytes;
    }

    /** Every original of these languages in the game's folder, each just larger than what the Runtime takes for cut down. */
    static void originals(Path game, Cutscenes.Language... languages) throws IOException {
        for (Cutscenes.Language language : languages) {
            for (Cutscenes.Original original : Cutscenes.ALL) {
                if (original.language() == language) original(original.in(game));
            }
        }
    }

    static void original(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, file(7, 8000));
        try (RandomAccessFile whole = new RandomAccessFile(file.toFile(), "rw")) {
            whole.setLength((1 << 20) + 1);
        }
    }

    /** The index beside each stand-in, as CutsceneIndex writes it, but for the wait until it is on the storage. */
    static void indexes(Path game) throws IOException {
        for (Cutscenes.Original original : Cutscenes.ALL) Files.write(CutsceneIndex.path(original.in(game)), CutsceneIndex.text(original).getBytes(StandardCharsets.US_ASCII));
    }

    /** The stand-ins of these languages, as a download makes them. */
    static void standIns(Path game, Cutscenes.Language... languages) throws IOException {
        for (Cutscenes.Language language : languages) {
            for (Cutscenes.Original original : Cutscenes.ALL) {
                if (original.language() != language) continue;
                Files.createDirectories(original.in(game).getParent());
                Files.write(original.in(game), java.util.Arrays.copyOf(file(7, 8000), Cutscenes.STAND_IN_BYTES));
            }
        }
    }
}
