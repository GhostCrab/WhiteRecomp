// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/** The experience that weapons and accessories take for their levels. */
final class UpgradeExp implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.EQUIPMENT, "exp", "Upgrade EXP",
            "The experience weapons and accessories need to level up.", "±25%", "±50%");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(WeaponTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        WeaponTable t = WeaponTable.of(w);
        if (t == null) return;
        double range = choices.range(PART);
        for (Wpd.Record r : w.records) {
            if (!r.name.startsWith("wea_") && !r.name.startsWith("acc_")) continue;
            Rng rng = Rng.of(choices.seed(), "exp " + r.name);
            t.vary(r, t.expRate1, rng, range, true);
            t.vary(r, t.expRate2, rng, range, true);
        }
    }
}
