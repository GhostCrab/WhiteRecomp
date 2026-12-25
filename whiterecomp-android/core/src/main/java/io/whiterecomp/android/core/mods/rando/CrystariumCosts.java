// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/** Each node's CP cost by a factor of its own; a node that costs nothing stays. */
final class CrystariumCosts implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.CRYSTARIUM, "cp", "CP Costs", "Each Crystarium node's CP cost changed by up to this much.", "±25%", "±50%");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return CrystalTable.is(path) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        CrystalTable t = CrystalTable.of(w, path);
        if (t == null) return;
        double range = choices.range(PART);
        Rng rng = Rng.of(choices.seed(), t.name + " cp");
        for (Wpd.Record r : w.records) {
            long cost = w.get(r, t.cost);
            if (cost != 0) w.set(r, t.cost, Math.min(Wpd.scaled(cost, rng.factor(range), 1), t.cost.max()));
        }
    }
}
