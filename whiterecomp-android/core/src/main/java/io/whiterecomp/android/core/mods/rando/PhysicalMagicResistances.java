// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * Physical resistance (bits 3 to 5 of byte 0x100, whose other bits are flags and stay) and magic resistance (the low half of
 * 0x128). Shuffle swaps the two, Random draws them anew; never is an enemy immune to both.
 */
final class PhysicalMagicResistances implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.ENEMIES, "physmag", "Physical & Magic Resistance",
            "Shuffle: an enemy's physical and magic resistances trade places. Random: drawn anew (never immune to both).", "Shuffle", "Random");

    private static final int PHYSICAL_AT = 0x100, MAGIC_AT = 0x128;
    private static final int[] WEIGHTS = {50, 15, 15, 12, 8};

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        for (Wpd.Record e : EnemyTable.enemies(w)) {
            int physical = w.byte8(e.at + PHYSICAL_AT) >> 3 & 7, magic = w.byte8(e.at + MAGIC_AT) & 15;
            if (physical > 4 || magic > 5 || (physical >= 4 && magic >= 4)) continue;
            Rng rng = Rng.of(choices.seed(), "enemy physmag " + e.name);
            if (choices.strength(PART) == 0) {
                if (magic <= 4 && rng.below(2) == 1) {
                    int held = physical;
                    physical = magic;
                    magic = held;
                }
            } else {
                physical = rng.weighted(WEIGHTS);
                magic = rng.weighted(WEIGHTS);
                if (physical >= 4 && magic >= 4) {
                    if (rng.below(2) == 0) physical = 0;
                    else magic = 0;
                }
            }
            w.put8(e.at + PHYSICAL_AT, w.byte8(e.at + PHYSICAL_AT) & ~0x38 | physical << 3);
            w.put8(e.at + MAGIC_AT, w.byte8(e.at + MAGIC_AT) & ~15 | magic);
        }
    }
}
