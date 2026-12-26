// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: how the last game ended, from the marks it left and Android's own record of it, for each ending.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.LastGame.AndroidsRecord;
import io.whiterecomp.android.core.LastGame.Ending;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LastGameTest {
    private static final long STARTED = 1_766_000_000_000L;
    private static final String RAN = GameRun.started(4242, STARTED);
    // Android's ApplicationExitInfo reasons, by number
    private static final int UNKNOWN = 0, EXIT_SELF = 1, SIGNALED = 2, LOW_MEMORY = 3, JAVA_CRASH = 4, NATIVE_CRASH = 5, ANR = 6,
            EXCESSIVE_USE = 9, USER_REQUESTED = 10, USER_STOPPED = 11, OTHER = 13, PACKAGE_UPDATED = 16;

    /** What a game left behind, in memory. */
    static final class FakeTraces implements LastGame.Traces {
        String marks = "";
        boolean running;
        boolean keepsRecords = true;
        Optional<AndroidsRecord> record = Optional.empty();
        long logWrittenAt = -1;
        String log = "";

        @Override
        public String marks() {
            return marks;
        }

        @Override
        public boolean gameRuns() {
            return running;
        }

        @Override
        public boolean androidKeepsRecords() {
            return keepsRecords;
        }

        @Override
        public Optional<AndroidsRecord> androidsRecord(int pid) {
            return pid == 4242 ? record : Optional.empty();
        }

        @Override
        public long logWrittenAt() {
            return logWrittenAt;
        }

        @Override
        public byte[] logEnd(int most) {
            byte[] all = log.getBytes(StandardCharsets.UTF_8);
            return Arrays.copyOfRange(all, Math.max(0, all.length - most), all.length);
        }
    }

    private final FakeTraces traces = new FakeTraces();

    private Ending ending(String marks, int reason, int status) {
        traces.marks = marks;
        traces.record = Optional.of(new AndroidsRecord(reason, status, STARTED + 60_000));
        return LastGame.look(traces, false).ending();
    }

    @Test
    void withNoGameSoFarThereIsNothingToSay() {
        assertEquals(LastGame.NOTHING, LastGame.look(traces, false));
    }

    @Test
    void aNewGameLibraryClearsWhatThereWasToSayOfTheLastGame() {
        traces.marks = RAN + GameRun.cannotLoad("dlopen failed");
        assertEquals(Ending.CANNOT_LOAD, LastGame.look(traces, false).ending());
        traces.marks += GameRun.NEW_LIBRARY;
        assertEquals(LastGame.NOTHING, LastGame.look(traces, false));
        assertEquals(Ending.QUIT, ending(RAN + GameRun.NEW_LIBRARY, NATIVE_CRASH, 11));
    }

    @Test
    void whileTheGameOfTheOldLibraryStillRunsItIsNotOverYet() {
        traces.marks = RAN + GameRun.NEW_LIBRARY;
        traces.running = true;
        assertEquals(Ending.NOT_KNOWN_YET, LastGame.look(traces, true).ending());
    }

    @Test
    void aNormalQuitSaysNothing() {
        assertEquals(Ending.QUIT, ending(RAN + GameRun.FINISHED, EXIT_SELF, 0));
        assertEquals(Ending.QUIT, ending(RAN, EXIT_SELF, 0)); // (its last mark didn't make it out in time)
        assertEquals("", Ending.QUIT.sentence);
    }

    @Test
    void theAppsOwnKillAfterTheGameFinishedIsAQuit() {
        assertEquals(Ending.QUIT, ending(RAN + GameRun.FINISHED, SIGNALED, 9)); // (GameActivity.onDestroy)
    }

    @Test
    void aCrashOnTheWayOutAfterQuittingIsStillAQuit() {
        assertEquals(Ending.QUIT, ending(RAN + GameRun.FINISHED, NATIVE_CRASH, 11));
        assertEquals(Ending.QUIT, ending(RAN + GameRun.FINISHED, EXIT_SELF, 3)); // (one the Runtime caught)
    }

    @Test
    void thePlayerClosingTheAppIsAQuit() {
        assertEquals(Ending.QUIT, ending(RAN, USER_REQUESTED, 0)); // (swiped away, or Force stop)
        assertEquals(Ending.QUIT, ending(RAN, USER_STOPPED, 0));
        assertEquals(Ending.QUIT, ending(RAN, PACKAGE_UPDATED, 0));
    }

    @Test
    void aCrashIsACrash() {
        assertEquals(Ending.CRASHED, ending(RAN, NATIVE_CRASH, 11));
        assertEquals(Ending.CRASHED, ending(RAN, JAVA_CRASH, 0));
        assertEquals(Ending.CRASHED, ending(RAN, SIGNALED, 11)); // (one Android's crash reporter missed)
    }

    @Test
    void aCrashTheRuntimeCaughtItselfIsACrashToo() {
        assertEquals(Ending.CRASHED, ending(RAN, EXIT_SELF, 3)); // (it writes its report and exits with 3)
        assertEquals(Ending.CRASHED, ending(RAN + GameRun.BROUGHT_BACK, EXIT_SELF, 3));
    }

    @Test
    void aGameThatEndsItselfWithAnErrorSaysSo() {
        assertEquals(Ending.ERROR, ending(RAN, EXIT_SELF, 2));
        assertEquals(Ending.ERROR, ending(RAN + GameRun.FINISHED, EXIT_SELF, 1)); // (one it closes the Activity for)
        assertEquals(Ending.ERROR, ending(RAN + GameRun.FINISHED, EXIT_SELF, 4)); // (a fatal one of the graphics: game-hooks/dock.c)
    }

    @Test
    void androidEndingItIsToldApartFromACrash() {
        assertEquals(Ending.NO_MEMORY, ending(RAN, LOW_MEMORY, 0));
        assertEquals(Ending.PROBABLY_NO_MEMORY, ending(RAN, SIGNALED, 9)); // (a device that doesn't report low memory)
        assertEquals(Ending.FROZE, ending(RAN, ANR, 0));
        assertEquals(Ending.CLOSED, ending(RAN, EXCESSIVE_USE, 0));
        assertEquals(Ending.CLOSED, ending(RAN, OTHER, 0));
    }

    @Test
    void aGameAndroidMadeAgainWasNotQuitByThePlayer() {
        assertEquals(Ending.CLOSED, ending(RAN + GameRun.BROUGHT_BACK, EXIT_SELF, 0)); // (the Runtime ends when its screen is taken away)
        assertEquals(Ending.CLOSED, ending(RAN + GameRun.BROUGHT_BACK, USER_REQUESTED, 0)); // (an app that "cleans" memory)
        assertEquals(Ending.NO_MEMORY, ending(RAN + GameRun.BROUGHT_BACK, LOW_MEMORY, 0));
        assertEquals(Ending.CRASHED, ending(RAN + GameRun.BROUGHT_BACK, NATIVE_CRASH, 11));
    }

    @Test
    void aLibraryThatFailsToLoadBringsTheLoadersReason() {
        // (the process is ended by the App then, so Android's record alone would look like a kill)
        traces.marks = RAN + GameRun.cannotLoad("dlopen failed: no") + GameRun.FINISHED;
        traces.record = Optional.of(new AndroidsRecord(SIGNALED, 9, STARTED + 60_000));
        traces.logWrittenAt = STARTED - 60_000;
        traces.log = "the game before\n";
        assertEquals(new LastGame(Ending.CANNOT_LOAD, List.of("dlopen failed: no")), LastGame.look(traces, false));
    }

    @Test
    void onAndroid10OnlyTheMarksTell() {
        traces.keepsRecords = false;
        traces.marks = RAN;
        assertEquals(Ending.UNEXPECTED, LastGame.look(traces, true).ending());
        traces.marks = RAN + GameRun.FINISHED;
        assertEquals(Ending.QUIT, LastGame.look(traces, true).ending());
        traces.marks = RAN + GameRun.BROUGHT_BACK;
        assertEquals(Ending.CLOSED, LastGame.look(traces, true).ending());
    }

    @Test
    void whileTheGameStillRunsNothingIsKnown() {
        traces.marks = RAN + GameRun.FINISHED;
        traces.running = true;
        assertEquals(Ending.NOT_KNOWN_YET, LastGame.look(traces, true).ending());
        assertEquals(Ending.NOT_KNOWN_YET, LastGame.look(traces, false).ending());
    }

    @Test
    void androidsRecordIsWaitedForButNotForever() {
        traces.marks = RAN;
        assertEquals(Ending.NOT_KNOWN_YET, LastGame.look(traces, true).ending());
        assertEquals(Ending.UNEXPECTED, LastGame.look(traces, false).ending());
        traces.record = Optional.of(new AndroidsRecord(UNKNOWN, 0, STARTED + 60_000)); // (what Android writes before it has the reason)
        assertEquals(Ending.NOT_KNOWN_YET, LastGame.look(traces, true).ending());
        assertEquals(Ending.UNEXPECTED, LastGame.look(traces, false).ending());
        traces.marks = RAN + GameRun.FINISHED;
        assertEquals(Ending.QUIT, LastGame.look(traces, false).ending());
    }

    @Test
    void anOlderGamesRecordUnderTheSameNumberIsNotThisOnes() {
        traces.marks = RAN;
        traces.record = Optional.of(new AndroidsRecord(LOW_MEMORY, 0, STARTED - 86_400_000)); // (numbers come round again)
        assertEquals(Ending.NOT_KNOWN_YET, LastGame.look(traces, true).ending());
        assertEquals(Ending.UNEXPECTED, LastGame.look(traces, false).ending());
    }

    @Test
    void aBadEndingComesWithTheLastLinesOfThatGamesLog() {
        traces.logWrittenAt = STARTED + 5000;
        traces.log = "one\ntwo\n\nthree\n";
        assertEquals(Ending.CRASHED, ending(RAN, NATIVE_CRASH, 11));
        assertEquals(List.of("one", "two", "", "three"), LastGame.look(traces, false).log());
    }

    @Test
    void anEarlierGamesLogIsNotShown() {
        traces.logWrittenAt = STARTED - 2000;
        traces.log = "the game before\n";
        assertEquals(Ending.CRASHED, ending(RAN, NATIVE_CRASH, 11));
        assertEquals(List.of(), LastGame.look(traces, false).log());
        traces.logWrittenAt = STARTED - 999; // (a file's time can be a whole second, rounded down)
        assertEquals(List.of("the game before"), LastGame.look(traces, false).log());
    }

    @Test
    void aLongLogIsCutAtWholeLines() {
        traces.logWrittenAt = STARTED;
        traces.log = IntStream.range(0, 5000).mapToObj(i -> "line " + i + " é").collect(Collectors.joining("\n")) + "\n";
        assertEquals(Ending.CRASHED, ending(RAN, NATIVE_CRASH, 11));
        List<String> log = LastGame.look(traces, false).log();
        assertEquals(LastGame.LOG_LINES, log.size());
        assertEquals("line 4999 é", log.get(log.size() - 1));
        traces.log = "x".repeat(1_000_000) + "\nthe end\n"; // (one line longer than what is read)
        assertEquals(List.of("the end"), LastGame.look(traces, false).log());
    }

    @Test
    void aQuitBringsNoLog() {
        traces.logWrittenAt = STARTED + 5000;
        traces.log = "one\n";
        assertEquals(Ending.QUIT, ending(RAN + GameRun.FINISHED, EXIT_SELF, 0));
        assertEquals(List.of(), LastGame.look(traces, false).log());
    }
}
