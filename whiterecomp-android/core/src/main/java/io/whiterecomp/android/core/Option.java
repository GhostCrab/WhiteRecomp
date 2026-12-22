// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.List;

/**
 * One launch option: a row of the options screen, and how it stands in the Runtime's {@code ff13.cfg}. All of them are
 * in OptionsTable.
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
 */
public record Option(Group group, boolean advanced, String label, String note, List<Value> values, List<Value> others,
        Value standard, boolean needsRebuild, Line line) {
    /** The headings, in the screen's order. */
    public enum Group {
        GRAPHICS("Graphics"),
        BOOSTERS("Boosters"),
        LANGUAGE("Language"),
        SCREEN("Screen"),
        SOUND("Sound"),
        CONTROLS("Controls"),
        GAMEPLAY("Gameplay"),
        CUTSCENES("Cutscenes");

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

    /** The value in that file. */
    Value in(RuntimeConfig config) {
        Value value = line.read(config);
        return value == null ? standard : value;
    }
}
