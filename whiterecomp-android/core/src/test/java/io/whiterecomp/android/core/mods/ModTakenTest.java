// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: whether the game took the set, from its log. The lines are those a handheld wrote with a set of Upstream's (ticket 61).
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModTakenTest {
    private static final List<String> ARCHIVES = List.of("zone/white_z105u_img.win32.bin", "sys/white_imgu.win32.bin");

    @TempDir Path temp;

    private String problemAfter(String log) throws IOException {
        ModTaken taken = new ModTaken(temp.resolve("note.txt"));
        taken.started(ARCHIVES);
        Path file = temp.resolve("ff13.log");
        Files.writeString(file, log);
        taken.look(file);
        return taken.problem();
    }

    @Test
    void aGameThatOpenedTheFilesTookThem() throws IOException {
        assertNull(problemAfter("xrc: gamepads: controller 1\nxrc: mods: 2 archives changed (/x/mods)\n"
                + "xrc: mods: sys/white_imgu.win32.bin with its mods (sys/filelistu.win32.bin)\n"
                + "xrc: mods: /card/white_data/sys/white_imgu.win32.bin read with /x/mods/sys/white_imgu.win32.bin.xrcext (107533 bytes)\n"));
    }

    @Test
    void aRefusalIsSaid() throws IOException {
        String problem = problemAfter("xrc: gamepads: c\nxrc: mods: sys/white_imgu.win32.bin is 5 bytes, the mods were made for 6: not used\n");
        assertTrue(problem.contains("not used"), problem);
    }

    @Test
    void aGameThatSaysNothingOfThemDidNotTakeThem() throws IOException {
        assertTrue(problemAfter("xrc: gamepads: controller 1\n").contains("doesn't name"));
    }

    @Test
    void aLogWithNoGameInItOrOlderThanTheStartSaysNothing() throws IOException {
        assertNull(problemAfter("starting\n"));
        ModTaken taken = new ModTaken(temp.resolve("note.txt"));
        taken.started(ARCHIVES);
        Path old = temp.resolve("old.log");
        Files.writeString(old, "xrc: gamepads: c\n");
        Files.setLastModifiedTime(old, FileTime.fromMillis(1000));
        taken.look(old);
        assertNull(taken.problem());
    }

    @Test
    void aStartWithoutASetForgetsWhatWasSaid() throws IOException {
        assertEquals("the game's log doesn't name the Mods' files", problemAfter("xrc: gamepads: c\n"));
        ModTaken taken = new ModTaken(temp.resolve("note.txt"));
        taken.started(List.of());
        assertNull(taken.problem());
    }
}
