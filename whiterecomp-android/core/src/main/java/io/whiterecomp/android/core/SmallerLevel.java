// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Locale;

/**
 * The qualities that a smaller cutscene can have, each with what the converter is told (the request's lines, game-hooks/smaller.c) and how large
 * it comes out. This table is the one place to change them: with a single line left, no page names a quality any more. The values are those of
 * ticket 81's clips, of which the owner picks the final ones. An average alone let fast scenes fall apart in the smaller sizes, so each has a
 * bound on how coarse a picture may get as well. On a PC, Upstream's converter looks like Good with --crf 20 and like Smallest with --crf 25.
 */
public enum SmallerLevel {
    GOOD("Good", 640_000, 1_100_000, "rate=4500000\ncoarsest=26\nsound=384000\n"),
    SMALLEST("Smallest", 370_000, 700_000, "rate=2000000\ncoarsest=30\nsound=384000\n");

    /** Its name for the Player. */
    public final String label;
    /** The lines of the converter's request that make it. */
    public final String request;
    private final long usual;
    private final long most;

    /**
     * @param usual bytes for a second, as they came out, and {@code most} what has to be free for one
     */
    SmallerLevel(String label, long usual, long most, String request) {
        this.label = label;
        this.usual = usual;
        this.most = most;
        this.request = request;
    }

    /** How large so many frames come out, about. */
    long usualBytes(long frames) {
        return (long) (seconds(frames) * usual);
    }

    /** How much room so many frames need at most. */
    long mostBytes(long frames) {
        return (long) (seconds(frames) * most);
    }

    /** All of the game's cutscenes have 29.97 frames a second. */
    static double seconds(long frames) {
        return frames * 166_833 / 5_000_000.0;
    }

    /** Its word in a record. */
    String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The one with that word; the first for a word of another App's, so that what the Player began goes on. */
    static SmallerLevel of(String word) {
        for (SmallerLevel level : values()) {
            if (level.word().equals(word)) return level;
        }
        return values()[0];
    }
}
