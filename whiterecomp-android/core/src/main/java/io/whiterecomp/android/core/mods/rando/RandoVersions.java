// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The versions of the Randomizer's rules that the App can play by: what a seed gives. A run keeps the version it began with,
 * so that a later App, whose rules may give another game from the same seed, doesn't change it under the Player; where that
 * App no longer has the old rules, the run isn't made and the Player says what becomes of it.
 *
 * <p>The numbers are Upstream's RANDO_VERSION. A new one adds its rules here, keeping the older ones for the runs that go on.
 */
public final class RandoVersions {
    /** The rules of the first runs, which noted none. */
    public static final int FIRST = 2;

    /** One version's steps. */
    static final class Rules {
        final List<RandoStep> steps;
        final List<RandoRemap> remaps;

        Rules(List<RandoStep> steps, List<RandoRemap> remaps) {
            this.steps = steps;
            this.remaps = remaps;
        }
    }

    /** The App's own. */
    public static final RandoVersions APP = new RandoVersions(2, Collections.singletonMap(2, new Rules(Randomizer.STEPS, Randomizer.REMAPS)));

    private final int newest;
    private final Map<Integer, Rules> known;

    RandoVersions(int newest, Map<Integer, Rules> known) {
        this.newest = newest;
        this.known = known;
    }

    /** What a run that begins now goes by. */
    public int newest() {
        return newest;
    }

    public boolean has(int version) {
        return known.containsKey(version);
    }

    Rules rules(int version) {
        return known.get(version);
    }
}
