// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/** The abilities traded among a role's nodes, whatever their stage. */
final class CrystariumAbilities implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.CRYSTARIUM, "abilities", "Crystarium Abilities",
            "Each role's abilities move to other nodes of that role: earlier or later.");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return CrystalTable.is(path) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        CrystalTable t = CrystalTable.of(w, path);
        if (t == null) return;
        for (int role = 1; role <= 6; role++) {
            List<Wpd.Record> nodes = new ArrayList<>();
            for (Wpd.Record r : w.records) {
                if (w.get(r, t.type) == CrystalTable.ABILITY && w.get(r, t.cost) != 0 && w.get(r, t.role) == role && w.get(r, t.ability) != 0) {
                    nodes.add(r);
                }
            }
            Long[] abilities = new Long[nodes.size()];
            for (int i = 0; i < abilities.length; i++) abilities[i] = w.get(nodes.get(i), t.ability);
            Rng.of(choices.seed(), t.name + " abilities " + role).shuffle(abilities);
            for (int i = 0; i < abilities.length; i++) w.set(nodes.get(i), t.ability, abilities[i]);
        }
    }
}
