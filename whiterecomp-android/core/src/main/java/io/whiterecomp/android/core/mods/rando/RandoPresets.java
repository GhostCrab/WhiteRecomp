// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.Arrays;
import java.util.List;

/**
 * The ready-made choices, Upstream's (rando.odin, RANDO_PRESETS): for each part, in the order of {@link Randomizer#PARTS},
 * 0 for off and else its strength counted from 1. A set of choices that none of them has is Custom.
 */
public final class RandoPresets {
    /** The word for choices that no ready-made one has; it isn't one that can be chosen. */
    public static final String CUSTOM = "Custom";
    public static final String STANDARD = "Standard";
    public static final List<String> NAMES = Arrays.asList("Light", STANDARD, "Chaos");

    /** What each comes to, for the page, in the order of {@link #NAMES}. */
    private static final List<String> NOTES = Arrays.asList("11 of the 24 parts. Numbers change by up to 10%, prices and costs by up to 25%.",
            "All but one of the 24 parts. Numbers change by up to 25%.", "All 24 parts at their strongest. Numbers change by up to 50%.");

    private static final int[][] VALUES = {
        {1, 0, 0, 1, 1, 1, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0, 1, 1, 0, 0, 0, 0, 1},
        {1, 1, 0, 1, 2, 2, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 1, 1, 1, 1, 1},
        {1, 1, 1, 2, 3, 3, 3, 3, 2, 2, 2, 1, 1, 1, 2, 1, 1, 2, 3, 2, 1, 1, 1, 1},
    };

    private RandoPresets() {}

    /** The name of the ready-made choice that has these parts, or {@link #CUSTOM}. */
    public static String of(RandoChoices choices) {
        for (int i = 0; i < VALUES.length; i++) {
            if (matches(choices, VALUES[i])) return NAMES.get(i);
        }
        return CUSTOM;
    }

    public static String note(String name) {
        return NOTES.get(NAMES.indexOf(name));
    }

    private static boolean matches(RandoChoices choices, int[] values) {
        for (int k = 0; k < values.length; k++) {
            if (choices.strength(Randomizer.PARTS.get(k)) != values[k] - 1) return false;
        }
        return true;
    }

    /** The choices with that ready-made choice's parts: a part it leaves off keeps the strength it had. */
    public static RandoChoices apply(RandoChoices choices, String name) {
        int[] values = VALUES[NAMES.indexOf(name)];
        RandoChoices now = choices;
        for (int k = 0; k < values.length; k++) now = now.withPart(Randomizer.PARTS.get(k), values[k] - 1);
        return now;
    }

    static int[][] values() {
        return Arrays.stream(VALUES).map(int[]::clone).toArray(int[][]::new);
    }
}
