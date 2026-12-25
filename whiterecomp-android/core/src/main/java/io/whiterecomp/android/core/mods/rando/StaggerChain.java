// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/** How far each enemy's chain gauge must go to stagger, and how much its chain resists. */
final class StaggerChain implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.ENEMIES, "stagger", "Stagger & Chain",
            "How far each enemy's chain gauge must go to stagger, and how much its chain resists.", "±10%", "±25%", "±50%");

    private static final int POINT_AT = 0x126, CHAIN_AT = 0x24;

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        double range = choices.range(PART);
        for (Wpd.Record e : EnemyTable.enemies(w)) {
            Rng rng = Rng.of(choices.seed(), "enemy stagger " + e.name);
            int point = w.word16(e.at + POINT_AT);
            long chain = w.word32(e.at + CHAIN_AT);
            double forPoint = rng.factor(range), forChain = rng.factor(range);
            if (point > 100 && point < 999) w.put16(e.at + POINT_AT, (int) Math.max(101, Math.min(998, Math.round(point * forPoint))));
            if (chain > 0 && chain < 100) w.put32(e.at + CHAIN_AT, Math.max(1, Math.min(99, Math.round(chain * forChain))));
        }
    }
}
