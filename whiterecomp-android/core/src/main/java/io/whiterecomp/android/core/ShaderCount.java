// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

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

    private static int together(ShaderList own, ShaderList starter) {
        ShaderList all = new ShaderList();
        all.add(own);
        all.add(starter);
        return all.size();
    }
}
