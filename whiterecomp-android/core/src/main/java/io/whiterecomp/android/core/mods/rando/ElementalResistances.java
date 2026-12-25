// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * Fire, ice, thunder, water, wind and earth, four bits each (0 normal, 1 weak, 2 halved, 3 resistant, 4 immune, 5 absorbs).
 * Shuffle trades an enemy's own six among its elements; Random draws them anew, one at least that hurts. An enemy immune to
 * all six is scripted and stays.
 */
final class ElementalResistances implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.ENEMIES, "elements", "Elemental Resistances",
            "Shuffle: an enemy's own weaknesses and resistances move to other elements. Random: drawn anew (one element always hurts).",
            "Shuffle", "Random");

    /** Each element's byte and the shift within it. */
    private static final int[][] PLACES = {{0x128, 4}, {0x12f, 0}, {0x12f, 4}, {0x12e, 0}, {0x12e, 4}, {0x12d, 0}};
    private static final int[] WEIGHTS = {45, 20, 15, 10, 6, 4};

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        for (Wpd.Record e : EnemyTable.enemies(w)) {
            int[] now = new int[PLACES.length];
            boolean allImmune = true;
            for (int k = 0; k < now.length; k++) {
                now[k] = w.byte8(e.at + PLACES[k][0]) >> PLACES[k][1] & 15;
                if (now[k] < 4) allImmune = false;
            }
            if (allImmune) continue;
            Rng rng = Rng.of(choices.seed(), "enemy elements " + e.name);
            if (choices.strength(PART) == 0) {
                rng.shuffle(now);
            } else {
                boolean hurts = false;
                for (int k = 0; k < now.length; k++) {
                    now[k] = rng.weighted(WEIGHTS);
                    if (now[k] <= 3) hurts = true;
                }
                if (!hurts) now[rng.below(now.length)] = 0;
            }
            for (int k = 0; k < now.length; k++) {
                int at = e.at + PLACES[k][0], shift = PLACES[k][1];
                w.put8(at, w.byte8(at) & ~(15 << shift) | now[k] << shift);
            }
        }
    }
}
