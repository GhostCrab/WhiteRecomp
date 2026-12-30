// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program makes cutscenes and the connection breaks off, or the code changes.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.State;
import java.net.InetAddress;
import java.nio.file.Files;
import org.junit.jupiter.api.Test;

class PcMakesBreakTest extends PcMakesCutscenesRig {
    // ---- breaks

    @Test
    void afterABreakItGoesOnByItselfAndMakesNothingTwice() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("the finished one has come, and one is being made", () -> handheld.has(SmallerCutscenes.of(SHORT).get(0)) && calls().size() == 1);
        cable.pull();
        until("it says so", () -> running.said().contains("The handheld doesn\u2019t answer."));
        Files.delete(told.resolve("hold"));
        until("it goes on making meanwhile", () -> calls().size() == 2);
        cable.back();

        assertEquals(0, running.end(), running.said());

        assertEquals(State.SMALLER, handheld.state(THREE));
        assertEquals(3, calls().size(), calls().toString());
        nothingIsLeft();
    }

    /** The handheld took it just as the connection broke off, and nobody heard of that. */
    @Test
    void oneWhoseAnswerWasLostIsNeitherMadeNorSentAgain() throws Exception {
        handheld.onReceiving = () -> {
            if (handheld.done > 0) handheld.plays = true; // (it isn't taken before the game is over)
        };
        Running running = new Running("--files", "z010_us");
        until("the first has come over", () -> handheld.plays);
        cable.pull();
        until("it says so", () -> running.said().contains("answer."));
        handheld.onReceiving = () -> {};
        handheld.plays = false;
        until("it is taken", () -> handheld.has(SmallerCutscenes.of(THREE).get(0)));
        cable.back();

        assertEquals(0, running.end(), running.said());
        assertEquals(3, calls().size(), calls().toString());
        assertEquals(State.SMALLER, handheld.state(THREE));
        nothingIsLeft();
    }

    @Test
    void anotherCodeAfterABreakIsAskedFor() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("one is being made", () -> calls().size() == 1);
        cable.pull();
        receiver.close();
        try (PcReceiver other = PcReceiver.open(handheld, InetAddress.getLoopbackAddress(), 0)) {
            cable.to = other.port();
            cable.back();
            assertEquals(1, running.end(), running.said());
        }
        assertTrue(running.said().contains("The handheld shows another code now."), running.said());
        nothingIsLeft();
    }
}
