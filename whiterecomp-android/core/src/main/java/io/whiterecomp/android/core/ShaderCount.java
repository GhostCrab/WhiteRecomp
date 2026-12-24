// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;

/**
 * How many shader combinations a game knew as it started, and how many it met that were on neither list. Those popped in, or
 * the game waited for them; a known one can too, when an area is drawn as soon as it is loaded, and nothing counts those. For the shared log (LogReport.java), as the Runtime says neither in a Player's Build. The Launcher counts at Play
 * and keeps that count ({@link #PATH}) until the next.
 */
public final class ShaderCount {
    /** The count's place inside the App's private folder. */
    public static final String PATH = "shaders-at-play.txt";

    private ShaderCount() {}

    /**
     * The count to keep, {@code KEY=value} lines.
     *
     * @param own the Runtime's own list, and {@code starter} the one the App gives it
     */
    public static String atPlay(ShaderList own, ShaderList starter) {
        return "known=" + together(own, starter) + "\nown=" + own.size() + "\nstarter=" + starter.size() + "\n";
    }

    /**
     * What the shared log says of the last game.
     *
     * @param kept what {@link #atPlay} gave when it started, and both lists as they are now
     */
    public static String sentence(String kept, ShaderList own, ShaderList starter) {
        RuntimeConfig count = new RuntimeConfig(kept);
        try {
            int known = Integer.parseInt(String.valueOf(count.get("known")));
            int hadOwn = Integer.parseInt(String.valueOf(count.get("own")));
            int hadStarter = Integer.parseInt(String.valueOf(count.get("starter")));
            // (the Runtime adds only what is on neither list. Fewer than before: somebody took a list away)
            int fresh = Math.max(0, together(own, starter) - known);
            return "Shader combinations known when the last game started: " + known + " (this device's own list has " + hadOwn + ", the App's starter list "
                    + hadStarter + "). New in that game: " + fresh + ". Known ones can come late too.";
        } catch (NumberFormatException e) {
            return "Shader combinations: not counted for the last game.";
        }
    }

    /**
     * What the shared log says of one driver's pack: which it is for, how much of what is known is ready, and when it was made.
     *
     * @param version the driver's, as the Player reads it
     * @param madeAt in milliseconds since 1970; 0 when nothing was made
     */
    public static String pack(String driver, String version, ShaderPack.Standing now, long madeAt, ZoneId zone) {
        return String.format(Locale.US, "Shader pack, %s (%s): %,d of %,d known ready, %,d left out, %s.",
                driver.equals(ShaderPack.TURNIP) ? "Turnip" : "the device's own driver", version, now.ready(), now.known(), now.leftOut() + now.refused(),
                madeAt == 0 ? "not made" : "made " + Instant.ofEpochMilli(madeAt).atZone(zone).toLocalDate());
    }

    private static int together(ShaderList own, ShaderList starter) {
        ShaderList all = new ShaderList();
        all.add(own);
        all.add(starter);
        return all.size();
    }
}
