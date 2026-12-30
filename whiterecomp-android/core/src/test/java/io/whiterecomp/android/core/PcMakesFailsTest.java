// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program meets a cutscene that can't be made, no room to make one, or the Player's Stop.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.List;
import org.junit.jupiter.api.Test;

class PcMakesFailsTest extends PcMakesCutscenesRig {
    @Test
    void oneThatFailsOnceIsMadeAgain() throws Exception {
        Files.createFile(told.resolve("fails-once"));
        ModSender.Ran ran = make("--files", "z010_us");
        assertEquals(0, ran.code(), ran.said());
        assertEquals(4, calls().size());
        assertEquals(State.SMALLER, handheld.state(THREE));
        nothingIsLeft();
    }

    @Test
    void oneThatCannotBeMadeIsNamedAndTheOthersGoOn() throws Exception {
        List<Cutscene> three = SmallerCutscenes.of(THREE);
        Files.delete(told.resolve("mp4s").resolve(three.get(0).name()));
        Files.write(told.resolve("mp4s").resolve(three.get(1).name()), new MadeUpMp4(three.get(1).scene().frames() - 1).bytes());

        ModSender.Ran ran = make();

        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Left out: z010_us, cutscene 1 of 3 (the converter made nothing (z010_us.win32.wmp: no movie at 16))."), ran.said());
        assertTrue(ran.said().contains("Left out: z010_us, cutscene 2 of 3 (what the converter made isn't whole)."), ran.said());
        assertTrue(handheld.has(three.get(2)));
        assertEquals(State.ORIGINAL, handheld.state(THREE));
        nothingIsLeft();
    }

    /** Discard Old Movies cut it down, before all of its cutscenes were sent. */
    @Test
    void oneWhoseOriginalIsGoneIsNamed() throws Exception {
        Files.write(movies.resolve(THREE.fileName() + ".heads"), CutsceneIndex.text(THREE).getBytes(StandardCharsets.US_ASCII));
        try (FileChannel file = FileChannel.open(movies.resolve(THREE.fileName()), StandardOpenOption.WRITE)) {
            file.truncate(4096);
        }
        ModSender.Ran ran = make();
        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Left out: z010_us, cutscene 3 of 3 (its original isn\u2019t on this PC any more)."), ran.said());
        assertEquals(State.SMALLER, handheld.state(SHORT));
        assertEquals(List.of(), calls());
    }

    @Test
    void withoutTheSpaceNothingIsMade() throws Exception {
        ModSender.Ran ran = make("--free", "300000000");
        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Not enough space on this PC"), ran.said());
        assertEquals(List.of(), calls());
        nothingIsLeft();
    }

    @Test
    void stopEndsTheToolsTellsTheHandheldAndLeavesNothing() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("one is being made", () -> calls().size() == 1 && handheld.has(SmallerCutscenes.of(SHORT).get(0)));
        long converter = Long.parseLong(word(calls().get(0), "id"));
        running.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.US_ASCII));
        running.process.getOutputStream().flush();

        assertEquals(1, running.end());

        assertTrue(running.said().contains("Stopped. 1 of 4 cutscenes are on the handheld."), running.said());
        assertFalse(ProcessHandle.of(converter).map(ProcessHandle::isAlive).orElse(false));
        nothingIsLeft();
        until("the handheld's transfer is over", () -> !handheld.ended.isEmpty());
        assertFalse(handheld.ended.get(0).contains("broke off"), handheld.ended.toString());
    }
}
