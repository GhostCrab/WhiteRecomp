// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * How the last game ended, and what there is to read about it. Home (Home.java) shows both after a bad ending, until
 * the game is started again, or the App is closed and opened afresh (app/.../LauncherActivity.java).
 *
 * <p>Decided from the marks the game left (GameRun.java) and Android's own record of the ended process
 * ({@code ApplicationExitInfo}, Android 11 and newer). Neither is enough alone: only the marks know a library that failed to load,
 * and only Android knows whether it was a crash or Android itself.
 *
 * @param log lines to read, oldest first: the loader's reason, or the end of that game's own log; none after a quit
 */
public record LastGame(Ending ending, List<String> log) {
    /** What the ending was, each with its sentence for the Player; none for those that need no words. */
    public enum Ending {
        /** The game still runs, or Android's record of its end isn't written yet: look again shortly. */
        NOT_KNOWN_YET(""),
        QUIT(""),
        CANNOT_LOAD("The game couldn't start: this device can't load it."),
        CRASHED("The game crashed."),
        ERROR("The game stopped because of an error."),
        FROZE("The game stopped responding, so Android closed it."),
        NO_MEMORY("Android closed the game to free up memory."),
        /** Killed outright, which on a device that doesn't report low memory is nearly always that. */
        PROBABLY_NO_MEMORY("Android closed the game, probably to free up memory."),
        CLOSED("Android closed the game."),
        /** Nobody says why: Android 10, or a device that lost power. */
        UNEXPECTED("The game ended unexpectedly.");

        public final String sentence;

        Ending(String sentence) {
            this.sentence = sentence;
        }

        /** Whether there is something to tell the Player. */
        public boolean bad() {
            return !sentence.isEmpty();
        }
    }

    /**
     * Android's record of an ended process: {@code ApplicationExitInfo}'s reason, status and timestamp.
     *
     * @param status the exit code of a process that ended itself, or the signal that ended it
     * @param endedAt in milliseconds since 1970
     */
    public record AndroidsRecord(int reason, int status, long endedAt) {}

    /** What the last game left on the device; the shell adapts files and Android's ActivityManager. */
    public interface Traces {
        /** GameRun's text; empty when there is none. */
        String marks();

        /** Whether the game's process is there now. */
        boolean gameRuns();

        /** Whether this Android keeps records of ended processes at all. */
        boolean androidKeepsRecords();

        /** The record of the game's ended process {@code pid}, once Android has written it. */
        Optional<AndroidsRecord> androidsRecord(int pid);

        /** When the Runtime last wrote its log, in milliseconds since 1970; -1 when there is none. */
        long logWrittenAt();

        /** The log's last bytes, {@code most} at the most. */
        byte[] logEnd(int most);
    }

    /** No game yet, or nothing to say about it. */
    public static final LastGame NOTHING = new LastGame(Ending.QUIT, Collections.emptyList());

    /** How much of the log Home shows: about ten screens of its small box. */
    static final int LOG_LINES = 60;
    private static final int LOG_BYTES = 16 * 1024;

    // ApplicationExitInfo's reasons, by their documented numbers
    private static final int UNKNOWN = 0;
    private static final int EXIT_SELF = 1;
    private static final int SIGNALED = 2;
    private static final int LOW_MEMORY = 3;
    private static final int CRASH = 4;
    private static final int CRASH_NATIVE = 5;
    private static final int ANR = 6;
    private static final int INITIALIZATION_FAILURE = 7;
    private static final int USER_REQUESTED = 10;
    private static final int USER_STOPPED = 11;
    private static final int PACKAGE_STATE_CHANGE = 15;
    private static final int PACKAGE_UPDATED = 16;
    private static final int SIGKILL = 9;
    /** What the Runtime exits with after a crash that its own handler caught, and which Android then doesn't see as one. */
    private static final int RUNTIME_CRASH = 3;

    /**
     * @param lookAgain whether the caller will ask again shortly: then an ending Android hasn't recorded yet is {@link
     *     Ending#NOT_KNOWN_YET}. Otherwise the marks alone decide it
     */
    public static LastGame look(Traces traces, boolean lookAgain) {
        GameRun run = GameRun.parse(traces.marks());
        if (run.pid() == 0) {
            return NOTHING;
        }
        if (traces.gameRuns()) {
            return new LastGame(Ending.NOT_KNOWN_YET, Collections.emptyList());
        }
        if (run.newLibrary()) {
            return NOTHING;
        }
        if (run.loadFailure().isPresent()) {
            return new LastGame(Ending.CANNOT_LOAD, Collections.singletonList(run.loadFailure().get()));
        }
        Optional<AndroidsRecord> record = traces.androidsRecord(run.pid())
                // (Android gives process numbers out again: an older one is another game's)
                .filter(r -> r.reason() != UNKNOWN && r.endedAt() >= run.startedAt());
        Ending ending;
        if (record.isPresent()) {
            ending = ending(run, record.get());
        } else if (lookAgain && traces.androidKeepsRecords()) {
            ending = Ending.NOT_KNOWN_YET;
        } else {
            ending = run.finished() ? Ending.QUIT : run.broughtBack() ? Ending.CLOSED : Ending.UNEXPECTED;
        }
        return new LastGame(ending, ending.bad() ? logOf(run, traces) : Collections.emptyList());
    }

    private static Ending ending(GameRun run, AndroidsRecord record) {
        int status = record.status();
        boolean endedItself = record.reason() == EXIT_SELF;
        if (endedItself && status != 0 && status != RUNTIME_CRASH) {
            return Ending.ERROR; // (the Runtime closes the Activity before some of these too, so before "finished")
        }
        if (run.finished()) {
            return Ending.QUIT; // (even a crash then: the Player had already left the game)
        }
        if (endedItself && status == RUNTIME_CRASH) {
            return Ending.CRASHED;
        }
        switch (record.reason()) {
            case CRASH:
            case CRASH_NATIVE:
            case INITIALIZATION_FAILURE:
                return Ending.CRASHED;
            case SIGNALED:
                return status == SIGKILL ? Ending.PROBABLY_NO_MEMORY : Ending.CRASHED; // (the App's own SIGKILL comes after "finished")
            case ANR:
                return Ending.FROZE;
            case LOW_MEMORY:
                return Ending.NO_MEMORY;
            case EXIT_SELF:
            case USER_REQUESTED:
            case USER_STOPPED:
            case PACKAGE_STATE_CHANGE:
            case PACKAGE_UPDATED:
                // (a Player who closes the App takes its screens away too, so Android has none to bring back)
                return run.broughtBack() ? Ending.CLOSED : Ending.QUIT;
            default:
                return Ending.CLOSED;
        }
    }

    /** Whether a log last written at {@code writtenAt} is this run's: a game that ends early leaves the one before's. */
    static boolean wroteLog(GameRun run, long writtenAt) {
        return writtenAt + 1000 > run.startedAt(); // (a file's time can be a whole second, rounded down)
    }

    /** The end of the Runtime's log, if this run wrote it. */
    private static List<String> logOf(GameRun run, Traces traces) {
        if (!wroteLog(run, traces.logWrittenAt())) {
            return Collections.emptyList();
        }
        byte[] end = traces.logEnd(LOG_BYTES);
        String text = new String(end, StandardCharsets.UTF_8);
        if (end.length == LOG_BYTES) {
            text = text.substring(text.indexOf('\n') + 1); // (its first line is most likely cut)
        }
        if (text.isEmpty()) {
            return Collections.emptyList();
        }
        String[] lines = text.split("\n");
        return Arrays.asList(Arrays.copyOfRange(lines, Math.max(0, lines.length - LOG_LINES), lines.length));
    }
}
