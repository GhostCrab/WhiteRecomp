// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the marks a game run leaves, written line by line as the two processes do, and read back.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class GameRunTest {
    @Test
    void aGameThatAlreadyRanMayNotStartAgainByItself() {
        // (Android makes the game's Activity again by itself after it ended the process)
        assertFalse(GameRun.parse(GameRun.started(4242, 1000)).mayStart());
        assertFalse(GameRun.parse(GameRun.started(4242, 1000) + GameRun.BROUGHT_BACK).mayStart());
    }

    @Test
    void withNoMarksAGameMayStart() {
        assertTrue(GameRun.parse("").mayStart()); // (Play deletes the last game's)
    }

    @Test
    void aGameThatFinishedOrWasBroughtBackIsOnItsWayOut() {
        assertFalse(GameRun.parse(GameRun.started(7, 5)).leaving());
        assertTrue(GameRun.parse(GameRun.started(7, 5) + GameRun.FINISHED).leaving());
        assertTrue(GameRun.parse(GameRun.started(7, 5) + GameRun.BROUGHT_BACK).leaving());
    }

    @Test
    void itKeepsWhatHappened() {
        String text = GameRun.started(4242, 1_766_000_000_123L) + GameRun.FINISHED;
        assertEquals(new GameRun(4242, 1_766_000_000_123L, true, false, false, false, Optional.empty()), GameRun.parse(text));
    }

    @Test
    void theLoadersReasonStaysOneLine() {
        String text = GameRun.started(7, 5) + GameRun.cannotLoad("dlopen failed:\n\"libmain.so\" has bad ELF magic: 6e6f=74") + GameRun.FINISHED;
        assertEquals(new GameRun(7, 5, true, false, false, false, Optional.of("dlopen failed: \"libmain.so\" has bad ELF magic: 6e6f=74")), GameRun.parse(text));
    }

    @Test
    void itKnowsWhetherThePlayerHasSeenHowItEnded() {
        assertFalse(GameRun.parse(GameRun.started(7, 5) + GameRun.BROUGHT_BACK).seen());
        assertTrue(GameRun.parse(GameRun.started(7, 5) + GameRun.BROUGHT_BACK + GameRun.SEEN).seen());
    }

    @Test
    void aNewGameLibraryDoesNotLetTheOldGameStartAgainByItself() {
        GameRun run = GameRun.parse(GameRun.started(7, 5) + GameRun.NEW_LIBRARY);
        assertTrue(run.newLibrary());
        assertFalse(run.mayStart());
    }

    @Test
    void aLineCutShortIsSkipped() {
        assertEquals(new GameRun(0, 0, false, false, false, false, Optional.empty()), GameRun.parse("pid=\nstar"));
    }
}
