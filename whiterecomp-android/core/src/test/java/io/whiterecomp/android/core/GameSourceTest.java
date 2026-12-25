// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static io.whiterecomp.android.core.MadeUpGame.PIXEL;
import static io.whiterecomp.android.core.MadeUpGame.VERTEX;
import static io.whiterecomp.android.core.MadeUpGame.join;
import static io.whiterecomp.android.core.MadeUpGame.shader;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameSourceTest {
    @TempDir Path folder;

    private static long hash(boolean pixel, int number) {
        byte[] code = shader(pixel, number);
        return GameShaders.hash(code, 0, code.length);
    }

    @Test
    void givesWhatIsWantedAndEndsOnceItHasAll() throws IOException {
        new MadeUpGame()
                .file("a.trb", join(shader(VERTEX, 1), shader(PIXEL, 2), shader(PIXEL, 3)))
                .file("b.trb", shader(PIXEL, 4))
                .program(shader(VERTEX, 5))
                .write(folder);
        List<Long> given = new ArrayList<>();
        int[] looked = {0, 0};

        assertTrue(new GameSource(folder, java.util.List.of()).read(Set.of(hash(VERTEX, 1)), Set.of(hash(PIXEL, 2)), s -> given.add(s.hash()), (done, of) -> {
            looked[0] = done;
            looked[1] = of;
        }));

        assertEquals(List.of(hash(VERTEX, 1), hash(PIXEL, 2)), given);
        assertEquals(0, looked[0]); // (the first entry had the last of them: no file was finished)
    }
}
