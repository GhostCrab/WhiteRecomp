// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What an accessory does, traded between accessory families (acc_NNN_...) of as many tiers, tier for tier, so that an upgrade
 * still upgrades it.
 */
final class AccessoryEffects implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.EQUIPMENT, "accessories", "Accessory Effects",
            "What each accessory does, traded between accessory families (upgrades keep the effect).");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(WeaponTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        WeaponTable t = WeaponTable.of(w);
        if (t == null) return;
        Wpd.Field[] effect = {t.ability, t.ability2, t.ability3, t.help, t.kind0, t.kind1, t.modType, t.bonus, t.bonusPerLevel};
        Map<String, List<Wpd.Record>> families = new TreeMap<>();
        for (Wpd.Record r : w.records) {
            if (r.name.startsWith("acc_") && r.name.length() >= 7) families.computeIfAbsent(r.name.substring(0, 7), f -> new ArrayList<>()).add(r);
        }
        // (all read before any is written)
        Map<Wpd.Record, long[]> before = new java.util.HashMap<>();
        for (Wpd.Record r : w.records) {
            long[] values = new long[effect.length];
            for (int i = 0; i < values.length; i++) values[i] = w.get(r, effect[i]);
            before.put(r, values);
        }
        Map<Integer, List<String>> byTiers = new TreeMap<>();
        families.forEach((name, members) -> byTiers.computeIfAbsent(members.size(), n -> new ArrayList<>()).add(name));
        moved.append("\n== Accessory effects (family: now does what this family did)\n");
        for (Map.Entry<Integer, List<String>> tier : byTiers.entrySet()) {
            List<String> group = tier.getValue();
            String[] from = group.toArray(new String[0]);
            Rng.of(choices.seed(), "accessories " + tier.getKey()).shuffle(from);
            for (int k = 0; k < group.size(); k++) {
                String family = group.get(k);
                if (from[k].equals(family)) continue;
                for (int i = 0; i < families.get(family).size(); i++) {
                    long[] source = before.get(families.get(from[k]).get(i));
                    for (int j = 0; j < effect.length; j++) w.set(families.get(family).get(i), effect[j], source[j]);
                }
                moved.append(family).append(": ").append(from[k]).append('\n');
            }
        }
    }
}
