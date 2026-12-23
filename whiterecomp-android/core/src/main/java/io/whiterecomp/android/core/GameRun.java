// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Optional;

/**
 * The marks the last game run left in the App's private folder ({@link #PATH}), {@code KEY=value} lines added as things
 * happen, so that the Launcher can tell afterwards how it ended (LastGame.java). Android's own record of an ended
 * process isn't enough: it can't tell a library that failed to load from a kill by Android, and Android 10 has none.
 *
 * <p>Play deletes the last run's marks. The game's Activity (app/.../GameActivity.java), in its
 * own process, adds {@link #started} and then what it sees of the end. Android may make that Activity again by itself, after it
 * ended the process of a game left in the background: then the marks already name a process, nobody pressed Play, and
 * the game may not start ({@link #mayStart}); the Player comes to Home and reads there what happened.
 *
 * @param pid the game's process, by Android's number for it; 0 when none started since Play
 * @param startedAt when it started, in milliseconds since 1970
 * @param finished the game closed its Activity itself, as every orderly end does
 * @param broughtBack Android made the Activity again after the process was gone
 * @param seen Home has shown the Player how it ended: the App, once closed and opened afresh, says no more about it
 * @param newLibrary a Build made another game library since the game ended: what there is to tell was about the one before. The
 *     game still may not start without Play
 * @param loadFailure why the game library couldn't be loaded, in the loader's words
 */
public record GameRun(int pid, long startedAt, boolean finished, boolean broughtBack, boolean seen, boolean newLibrary,
        Optional<String> loadFailure) {
    /** The marks' place inside the App's private folder. */
    public static final String PATH = "last-game.txt";

    public static final String FINISHED = "finished=1\n";
    public static final String BROUGHT_BACK = "brought-back=1\n";
    public static final String SEEN = "seen=1\n";
    public static final String NEW_LIBRARY = "new-library=1\n";

    public static String started(int pid, long now) {
        return "pid=" + pid + "\nstarted=" + now + "\n";
    }

    public static String cannotLoad(String reason) {
        return "cannot-load=" + reason.replaceAll("\\s+", " ").trim() + "\n";
    }

    /** The marks in {@code text}; lines it doesn't know, or that were cut short, are skipped. */
    public static GameRun parse(String text) {
        int pid = 0;
        long startedAt = 0;
        boolean finished = false;
        boolean broughtBack = false;
        boolean seen = false;
        boolean newLibrary = false;
        Optional<String> loadFailure = Optional.empty();
        for (String line : text.split("\n")) {
            int equals = line.indexOf('=');
            if (equals < 0) {
                continue;
            }
            String value = line.substring(equals + 1);
            switch (line.substring(0, equals)) {
                case "pid": pid = (int) number(value); break;
                case "started": startedAt = number(value); break;
                case "finished": finished = true; break;
                case "brought-back": broughtBack = true; break;
                case "seen": seen = true; break;
                case "new-library": newLibrary = true; break;
                case "cannot-load": loadFailure = Optional.of(value); break;
                default: break;
            }
        }
        return new GameRun(pid, startedAt, finished, broughtBack, seen, newLibrary, loadFailure);
    }

    private static long number(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Whether a game may start now: none has since Play deleted the marks. */
    public boolean mayStart() {
        return pid == 0;
    }

    /** Whether the game's process, if it is still there, is only on its way out: no game to go back to. */
    public boolean leaving() {
        return finished || broughtBack;
    }
}
