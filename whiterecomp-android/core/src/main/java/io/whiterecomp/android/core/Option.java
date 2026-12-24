// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.List;

/**
 * One launch option: a row of the options screen, and how it stands in the Runtime's {@code ff13.cfg}. All of them are
 * in OptionsTable, but for the two that a Build is made with, which have a file of their own (BuildOptions).
 *
 * @param group the heading it is under
 * @param advanced behind the Advanced button, not on the first screen (the owner's choice, ticket 12)
 * @param label its name for the Player, no two the same
 * @param note what it does, in a sentence
 * @param values what the Player can pick, in order
 * @param others more values, shown only when the Player asks for them; empty for most
 * @param standard the value it has while the file says nothing
 * @param needsRebuild a change takes a new Build; without it, a change applies the next time the game starts
 * @param line how it is read and written
 * @param takes which of its values a running game goes over to at once (PlayingOptions.java)
 * @param runningKey the key whose value only the running game knows, as a button may have changed it or the file never has
 *     it; null for most, where the file knows
 */
public record Option(Group group, boolean advanced, String label, String note, List<Value> values, List<Value> others,
        Value standard, boolean needsRebuild, Line line, Takes takes, String runningKey) {
    /** The headings, in the screen's order. */
    public enum Group {
        /** Only over the running game, and never in the file. */
        PLAYING("While you play"),
        GRAPHICS("Graphics"),
        BOOSTERS("Boosters"),
        LANGUAGE("Language"),
        /** The Metrics display's (MetricsDisplay.java): the App's own, which the running game isn't told of. */
        METRICS("Metrics on screen"),
        SCREEN("Screen"),
        SOUND("Sound"),
        CONTROLS("Controls"),
        GAMEPLAY("Gameplay"),
        CUTSCENES("Cutscenes"),
        /** How the game is Built (BuildOptions.java): not in ff13.cfg, and not over the running game. */
        BUILD("The Build");

        public final String label;

        Group(String label) {
            this.label = label;
        }
    }

    /**
     * A value: how the file has it, and the words for it. A file changed by hand, or an older one, can hold a value that
     * isn't among {@link Option#values} or {@link Option#others}.
     */
    public record Value(String id, String label) {}

    /** An option's place in the file: most have a key of their own (OptionLines.java). */
    interface Line {
        /** The value as the game's own menu would show it, in range; null when the file has none. */
        Value read(RuntimeConfig config);

        void write(RuntimeConfig config, String id);
    }

    /** What a running game does with a value set now; the other values wait for its next start. */
    interface Takes {
        Takes AT_ONCE = (started, id) -> true;
        Takes AT_THE_NEXT_START = (started, id) -> false;

        /** @param started the file as the game started with it */
        boolean atOnce(RuntimeConfig started, String id);
    }

    /** The value in that file. */
    Value in(RuntimeConfig config) {
        Value value = line.read(config);
        return value == null ? standard : value;
    }
}
