// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/** The HP, Strength and Magic bonuses traded among a character's nodes of one stage, whatever their role. */
final class CrystariumStats implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.CRYSTARIUM, "stats", "Crystarium Stats",
            "The HP, Strength and Magic nodes trade places within each Crystarium stage.");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return CrystalTable.is(path) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        CrystalTable t = CrystalTable.of(w, path);
        if (t == null) return;
        for (int stage = 1; stage <= 15; stage++) {
            List<Wpd.Record> nodes = new ArrayList<>();
            for (Wpd.Record r : w.records) {
                if (t.isStat(r) && w.get(r, t.cost) != 0 && w.get(r, t.stage) == stage) nodes.add(r);
            }
            long[][] bonus = new long[nodes.size()][];
            for (int i = 0; i < bonus.length; i++) bonus[i] = new long[] {w.get(nodes.get(i), t.type), w.get(nodes.get(i), t.value)};
            Rng.of(choices.seed(), t.name + " stats " + stage).shuffle(bonus);
            for (int i = 0; i < bonus.length; i++) {
                w.set(nodes.get(i), t.type, bonus[i][0]);
                w.set(nodes.get(i), t.value, bonus[i][1]);
            }
        }
    }
}
