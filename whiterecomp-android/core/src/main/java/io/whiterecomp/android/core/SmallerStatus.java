// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * How far the converter is with a cutscene, as its status file says (game-hooks/smaller.c).
 *
 * @param state starting, making, done or failed; empty before there is a status
 * @param why it failed
 * @param frame of {@code frames} of the cutscene in work
 */
public record SmallerStatus(String state, String why, long frame, long frames) {
    public static SmallerStatus parse(String text) {
        return new SmallerStatus(value(text, "state="), value(text, "why="), number(value(text, "frame=")), number(value(text, "frames=")));
    }

    private static String value(String text, String key) {
        for (String line : text.split("\n")) {
            if (line.startsWith(key)) return line.substring(key.length()).trim();
        }
        return "";
    }

    private static long number(String digits) {
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
