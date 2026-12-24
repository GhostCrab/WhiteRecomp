// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.pc;

import io.whiterecomp.android.core.GameShaders;
import java.io.IOException;
import java.nio.file.Paths;

/**
 * Reads every shader out of the owner's game files (core's GameShaders), which are only read, and says how many there are and how long it
 * took. Run from whiterecomp-android/ with {@code ./gradlew -q :pc:gameShaders --args="'path/to/FINAL FANTASY XIII'"}.
 */
public final class GameShadersCommand {
    private GameShadersCommand() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("usage (from whiterecomp-android/): ./gradlew -q :pc:gameShaders --args=\"'GAME FOLDER'\"");
            System.exit(2);
        }
        long[] bytes = new long[1];
        long start = System.nanoTime();
        GameShaders.Found found = GameShaders.read(Paths.get(args[0]), shader -> bytes[0] += shader.code().length);
        System.out.printf("%d vertex and %d pixel shaders (%d of them in the program), %d MB of code, %d pairs from materials and %d from effects, "
                        + "%d unreadable, %.1f s%n",
                found.vertex().size(), found.pixel().size(), found.program().size(), bytes[0] >> 20, found.materials().size(), found.effects().size(),
                found.unreadable(), (System.nanoTime() - start) / 1e9);
    }
}
