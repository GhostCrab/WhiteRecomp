// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/**
 * The resistances to the debuffs, a percent in a byte each, and to Death where an enemy isn't immune to it: a boss's immunity
 * to Death stays, and no enemy gets one.
 */
final class DebuffResistances implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.ENEMIES, "debuffs", "Debuff Resistances",
            "Resistances to Deprotect, Deshell, Poison, Slow, Imperil, Curse, Pain, Daze, Defaith, Debrave, Dispel and Death (an immunity to Death stays).",
            "Shuffle", "Random");

    private static final int DEATH = 0x13c;
    private static final int[] PLACES = {0x130, 0x131, 0x132, 0x133, 0x134, 0x136, 0x137, 0x13b, 0x13e, 0x13f, 0x140, DEATH};

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        for (Wpd.Record e : EnemyTable.enemies(w)) {
            Rng rng = Rng.of(choices.seed(), "enemy debuffs " + e.name);
            boolean mortal = w.byte8(e.at + DEATH) < 100;
            List<Integer> places = new ArrayList<>();
            for (int place : PLACES) if (place != DEATH || mortal) places.add(place);
            int[] values = new int[places.size()];
            for (int k = 0; k < values.length; k++) values[k] = w.byte8(e.at + places.get(k));
            if (choices.strength(PART) == 0) {
                rng.shuffle(values);
            } else {
                for (int k = 0; k < values.length; k++) values[k] = rng.below(10) < 3 ? 0 : 10 * (1 + rng.below(10));
            }
            // (Death is the last: an immunity that fell to it trades places with one that isn't)
            if (mortal && values.length > 0) {
                int last = values.length - 1;
                if (values[last] >= 100) {
                    for (int k = 0; k < last; k++) {
                        if (values[k] < 100) {
                            int held = values[k];
                            values[k] = values[last];
                            values[last] = held;
                            break;
                        }
                    }
                    values[last] = Math.min(values[last], 90);
                }
            }
            for (int k = 0; k < values.length; k++) w.put8(e.at + places.get(k), values[k]);
        }
    }
}
