// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/** Weapons' Strength and Magic and their gains per level, and accessories' bonuses and their gains. */
final class EquipmentStats implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.EQUIPMENT, "equipment", "Equipment Stats",
            "Weapons' Strength and Magic, accessories' bonuses, and their growth per level.", "±10%", "±25%", "±50%");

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
            Rng rng = Rng.of(choices.seed(), "equip " + r.name);
            if (r.name.startsWith("wea_")) {
                t.vary(r, t.strength, rng, range, false);
                t.vary(r, t.magic, rng, range, false);
                t.vary(r, t.strengthPerLevel, rng, range, true);
                t.vary(r, t.magicPerLevel, rng, range, true);
            } else if (r.name.startsWith("acc_")) {
                t.vary(r, t.bonus, rng, range, false);
                t.vary(r, t.bonusPerLevel, rng, range, true);
            }
        }
    }
}
