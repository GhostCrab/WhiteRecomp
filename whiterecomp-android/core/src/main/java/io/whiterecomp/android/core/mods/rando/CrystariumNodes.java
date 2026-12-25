// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/** Each ATB segment and accessory slot node trades places with a stat node of its role, a stage away at most. */
final class CrystariumNodes implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.CRYSTARIUM, "nodes", "ATB & Accessory Nodes",
            "The ATB segment and accessory slot nodes move to a stat node of the same role, a stage earlier or later at most.");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return CrystalTable.is(path) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        CrystalTable t = CrystalTable.of(w, path);
        if (t == null) return;
        boolean[] used = new boolean[w.records.size()];
        Rng rng = Rng.of(choices.seed(), t.name + " nodes");
        for (int i = 0; i < w.records.size(); i++) {
            Wpd.Record node = w.records.get(i);
            long type = w.get(node, t.type);
            if ((type != CrystalTable.SLOT && type != CrystalTable.ATB) || w.get(node, t.cost) == 0 || used[i]) continue;
            long role = w.get(node, t.role), stage = w.get(node, t.stage);
            List<Integer> candidates = new ArrayList<>();
            for (int j = 0; j < w.records.size(); j++) {
                Wpd.Record other = w.records.get(j);
                if (used[j] || j == i || !t.isStat(other) || w.get(other, t.cost) == 0 || w.get(other, t.role) != role) continue;
                if (Math.abs(w.get(other, t.stage) - stage) <= 1) candidates.add(j);
            }
            if (candidates.isEmpty()) continue;
            int j = candidates.get(rng.below(candidates.size()));
            Wpd.Record other = w.records.get(j);
            long otherType = w.get(other, t.type), otherValue = w.get(other, t.value), value = w.get(node, t.value);
            w.set(other, t.type, type);
            w.set(other, t.value, value);
            w.set(node, t.type, otherType);
            w.set(node, t.value, otherValue);
            used[i] = true;
            used[j] = true;
        }
    }
}
