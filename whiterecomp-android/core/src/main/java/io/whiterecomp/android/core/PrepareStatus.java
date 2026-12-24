// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * What the game's library says it has done, from the status file that game-hooks/prepare.c writes while it compiles.
 *
 * @param state "starting", "compiling", "done" or "failed"
 * @param why why it failed
 * @param batches how many batches are compiled, and {@code saved} how many of them are on the storage for good: the same where the library
 *     doesn't say, as one that saves the cache after each batch
 * @param made combinations the driver took since the process began, and {@code failed} those it refused
 */
public record PrepareStatus(String state, String why, long vertex, long pixel, long batches, long saved, long made, long failed) {
    public static PrepareStatus parse(String text) {
        RuntimeConfig lines = new RuntimeConfig(text);
        return new PrepareStatus(word(lines, "state"), word(lines, "why"), number(lines, "vertex"), number(lines, "pixel"), number(lines, "batches"),
                number(lines, lines.has("saved") ? "saved" : "batches"), number(lines, "made"), number(lines, "failed"));
    }

    private static String word(RuntimeConfig lines, String key) {
        String value = lines.get(key);
        return value == null ? "" : value;
    }

    private static long number(RuntimeConfig lines, String key) {
        try {
            return Long.parseLong(word(lines, key));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
