// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.Optional;

/**
 * The last game that ended badly, with its log, kept in the App's private folder ({@link #PATH}) until another one does: the
 * Runtime starts {@code ff13.log} over with each game, and Home shows only its end. The Launcher keeps it as soon as it knows
 * the ending (LastGame.java), before the next game may start; the shared log carries it (LogReport.java).
 *
 * @param startedAt when that game started, in milliseconds since 1970
 * @param logWrittenAt when {@code ff13.log} was last written then; -1 when that game left none
 * @param sentence how it ended, as Home said it
 * @param log the game's log, or why it couldn't be loaded; empty when it left neither
 */
public record BadGame(long startedAt, long logWrittenAt, String sentence, String log) {
    /** Its place inside the App's private folder. */
    public static final String PATH = "last-bad-game.txt";

    /** The file: one line with the two times and the sentence, then the log as it is. */
    public interface Store {
        /** Empty when there is none. */
        String read();

        /** The first line alone, of a file that can have 1 MB; empty when there is none. */
        String firstLine();

        /** All of it anew. */
        void write(String text) throws IOException;
    }

    /** Keeps the last game if it ended badly and isn't kept yet. Nothing changes otherwise. */
    public static void keep(LastGame.Traces traces, LastGame last, LogText.File log, Store store) throws IOException {
        if (!last.ending().bad()) return;
        GameRun run = GameRun.parse(traces.marks());
        // (the Launcher asks at every look, on the thread that draws)
        if (parse(store.firstLine(), "").filter(k -> k.startedAt() == run.startedAt()).isPresent()) return;
        long writtenAt = log.writtenAt();
        boolean own = LastGame.wroteLog(run, writtenAt);
        String text = run.loadFailure().isPresent() ? run.loadFailure().get() + "\n" : own ? LogText.of(log) : "";
        store.write(run.startedAt() + " " + (own ? writtenAt : -1) + " " + last.ending().sentence + "\n" + text);
    }

    /** The one that is kept; empty when there is none, or none that can be read. */
    public static Optional<BadGame> kept(Store store) {
        String text = store.read();
        int end = text.indexOf('\n');
        return parse(text.substring(0, Math.max(0, end)), text.substring(end + 1));
    }

    private static Optional<BadGame> parse(String firstLine, String log) {
        String[] first = firstLine.split(" ", 3);
        if (first.length < 3) return Optional.empty();
        try {
            return Optional.of(new BadGame(Long.parseLong(first[0]), Long.parseLong(first[1]), first[2], log));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** Whether {@code log} is still this game's own: no other has started since. */
    boolean isStill(LogText.File log) {
        return logWrittenAt >= 0 && log.writtenAt() == logWrittenAt;
    }
}
