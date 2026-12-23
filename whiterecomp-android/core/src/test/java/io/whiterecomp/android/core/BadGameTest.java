// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the log of a game that ended badly outlives the next game's start, which begins ff13.log anew.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.LastGame.AndroidsRecord;
import java.io.IOException;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class BadGameTest {
    private static final long STARTED = 1_766_000_000_000L;
    private static final int EXIT_SELF = 1, NATIVE_CRASH = 5;

    private final LastGameTest.FakeTraces traces = new LastGameTest.FakeTraces();
    private final FakeLog log = new FakeLog();
    private String kept = "";
    private int readWhole;

    private final BadGame.Store store = new BadGame.Store() {
        @Override
        public String read() {
            readWhole++;
            return kept;
        }

        @Override
        public String firstLine() {
            return kept.split("\n", 2)[0];
        }

        @Override
        public void write(String text) {
            kept = text;
        }
    };

    /** A game starts, writes its log and ends; then the Launcher looks at it. */
    private void game(long started, String wrote, int reason, int status) throws IOException {
        traces.marks = GameRun.started(4242, started) + (reason == EXIT_SELF ? GameRun.FINISHED : "");
        traces.record = Optional.of(new AndroidsRecord(reason, status, started + 60_000));
        if (wrote != null) {
            log.text = wrote;
            log.writtenAt = started + 50_000;
        }
        BadGame.keep(traces, LastGame.look(traces, false), log, store);
    }

    private BadGame kept() {
        return BadGame.kept(store).orElseThrow();
    }

    @Test
    void aCrashedGamesWholeLogOutlivesTheNextGame() throws IOException {
        String whole = IntStream.range(0, 500).mapToObj(i -> "line " + i).collect(Collectors.joining("\n")) + "\n";
        game(STARTED, whole, NATIVE_CRASH, 11);
        game(STARTED + 600_000, "the next game's\n", EXIT_SELF, 0);
        assertEquals(whole, kept().log());
        assertEquals("The game crashed.", kept().sentence());
        assertEquals(STARTED, kept().startedAt());
    }

    @Test
    void aQuitKeepsNothing() throws IOException {
        game(STARTED, "all well\n", EXIT_SELF, 0);
        assertFalse(BadGame.kept(store).isPresent());
    }

    @Test
    void theNewerOfTwoCrashesStays() throws IOException {
        game(STARTED, "the first\n", NATIVE_CRASH, 11);
        game(STARTED + 600_000, "the second\n", NATIVE_CRASH, 11);
        assertEquals("the second\n", kept().log());
    }

    @Test
    void lookedAtAgainTheSameGameIsNotKeptAnew() throws IOException {
        game(STARTED, "the crash\n", NATIVE_CRASH, 11);
        log.text = "";
        game(STARTED, null, NATIVE_CRASH, 11);
        assertEquals(0, readWhole); // (up to 1 MB, and the Launcher looks twice a second)
        assertEquals("the crash\n", kept().log());
    }

    @Test
    void aGameThatDiedBeforeItsLogBeganDoesNotGetTheOneBefores() throws IOException {
        log.text = "the game before\n";
        log.writtenAt = STARTED - 60_000;
        game(STARTED, null, NATIVE_CRASH, 11);
        assertEquals("", kept().log());
    }

    @Test
    void aLibraryThatCannotLoadLeavesTheLoadersReason() throws IOException {
        log.text = "the game before\n";
        log.writtenAt = STARTED - 60_000;
        traces.marks = GameRun.started(4242, STARTED) + GameRun.cannotLoad("dlopen failed: no") + GameRun.FINISHED;
        BadGame.keep(traces, LastGame.look(traces, false), log, store);
        assertEquals("dlopen failed: no\n", kept().log());
        assertEquals(LastGame.Ending.CANNOT_LOAD.sentence, kept().sentence());
    }

    @Test
    void itIsKnownForTheLogThatIsStillThere() throws IOException {
        game(STARTED, "the crash\n", NATIVE_CRASH, 11);
        assertTrue(kept().isStill(log));
        log.writtenAt = STARTED + 700_000; // (the next game's)
        assertFalse(kept().isStill(log));
    }

    @Test
    void aKeptFileThatCannotBeReadIsNone() {
        kept = "something else\n";
        assertFalse(BadGame.kept(store).isPresent());
    }
}
