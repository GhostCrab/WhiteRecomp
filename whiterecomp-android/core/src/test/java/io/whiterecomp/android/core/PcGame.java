// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.CutsceneIndex.Scene;
import io.whiterecomp.android.core.Cutscenes.Original;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

/** Originals of the game on a PC, as far as the PC's program reads them. */
final class PcGame {
    private PcGame() {}

    /** One with the headers of the real one at their places, and nothing between them (a sparse file). */
    static void original(Path movies, Original file) throws IOException {
        try (FileChannel out = FileChannel.open(movies.resolve(file.fileName()), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.SPARSE)) {
            out.write(ByteBuffer.wrap("WMP\0Ver:0.01\0\0\0\0".getBytes(StandardCharsets.US_ASCII)), 0);
            List<Scene> scenes = CutsceneIndex.scenes(file);
            for (int i = 0; i < scenes.size(); i++) {
                Scene scene = scenes.get(i);
                long end = i + 1 < scenes.size() ? scenes.get(i + 1).place() : file.bytes();
                ByteBuffer head = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN).put("KB2i".getBytes(StandardCharsets.US_ASCII)).putInt((int) (end - scene.place() - 8))
                        .putInt(scene.frames()).putInt(168_656).putInt(scene.frames()).putInt(1280).putInt(736).putInt(scene.otherRate() ? 5_000_000 : 10_000_000)
                        .putInt(scene.otherRate() ? 166_833 : 333_667);
                ((java.nio.Buffer) head).position(0);
                out.write(head, scene.place());
            }
            out.write(ByteBuffer.allocate(1), file.bytes() - 1);
        }
    }
}
