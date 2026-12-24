// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import java.util.Optional;

/**
 * How far a Build is. The Build runs in a process of its own and the Launcher shows it from another, so it goes there as a line
 * of text in a file (GameBuild.java).
 *
 * @param compiled how many of the game's {@code units} are compiled, those of an earlier run among them
 * @param percent of the whole Build's time, as far as sizes tell it; never less than it was
 * @param secondsLeft -1 while nobody can say
 * @param paused it waits for a charger, with nothing running
 */
public record BuildProgress(Step step, int compiled, int units, int percent, long secondsLeft, boolean paused) {
    public enum Step {
        /** Looking at what is there, and whether the compiler can read the Bundle's profile. */
        PREPARE("Prepare"),
        COMPILE("Compile"),
        LINK("Link");

        /** The step's name in the history. */
        public final String label;

        Step(String label) {
            this.label = label;
        }
    }

    public static final BuildProgress BEGINNING = new BuildProgress(Step.PREPARE, 0, 0, 0, -1, false);

    String text() {
        return step + " " + compiled + " " + units + " " + percent + " " + secondsLeft + " " + paused + "\n";
    }

    static Optional<BuildProgress> parse(String text) {
        String[] words = text.trim().split(" ");
        try {
            return words.length != 6 ? Optional.empty() : Optional.of(new BuildProgress(Step.valueOf(words[0]), Integer.parseInt(words[1]), Integer.parseInt(words[2]),
                    Integer.parseInt(words[3]), Long.parseLong(words[4]), Boolean.parseBoolean(words[5])));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** In a line for the Player, on the page and in the notification. */
    public String line() {
        if (paused) return "Paused: the battery is low. It goes on once a charger is plugged in.";
        switch (step) {
            case PREPARE: return "Getting ready\u2026";
            case LINK: return percent + (percent < 90 ? " %, putting the game together. This is the longest step." : " %, putting the game together\u2026");
            default: return percent + " %, " + compiled + " of " + units + " files" + (timeLeft().isEmpty() ? "" : ", " + timeLeft());
        }
    }

    /** What is being done, for the page, which has the share and the time left in places of their own. */
    public String work() {
        if (paused || step == Step.PREPARE) return line();
        if (step == Step.LINK) return percent < 90 ? "Putting the game together. This is the longest step." : "Putting the game together\u2026";
        return compiled + " of " + units + " files";
    }

    /** Empty while nothing can be said. */
    public String timeLeft() {
        if (paused || step != Step.COMPILE || secondsLeft < 0) return "";
        return secondsLeft < 60 ? "less than a minute left" : "about " + (secondsLeft + 30) / 60 + " min left";
    }
}
