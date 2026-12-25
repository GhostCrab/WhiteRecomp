// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The weapons' special abilities, with their help texts, traded among each character's weapons (wea_who_...). */
final class WeaponPassives implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.EQUIPMENT, "wpassives", "Weapon Passives",
            "The weapons' special abilities, traded among each character's weapons.");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(WeaponTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        WeaponTable t = WeaponTable.of(w);
        if (t == null) return;
        Map<String, List<Wpd.Record>> groups = new TreeMap<>();
        for (Wpd.Record r : w.records) {
            if (!r.name.startsWith("wea_") || r.name.length() < 8 || w.text(w.get(r, t.ability)).isEmpty()) continue;
            groups.computeIfAbsent(r.name.substring(0, 8), who -> new ArrayList<>()).add(r);
        }
        moved.append("\n== Weapon passives (weapon: ability)\n");
        for (Map.Entry<String, List<Wpd.Record>> group : groups.entrySet()) {
            List<Wpd.Record> weapons = group.getValue();
            long[][] passives = new long[weapons.size()][];
            for (int i = 0; i < passives.length; i++) passives[i] = new long[] {w.get(weapons.get(i), t.ability), w.get(weapons.get(i), t.help)};
            Rng.of(choices.seed(), "weapon passives " + group.getKey()).shuffle(passives);
            for (int i = 0; i < passives.length; i++) {
                Wpd.Record r = weapons.get(i);
                w.set(r, t.ability, passives[i][0]);
                w.set(r, t.help, passives[i][1]);
                moved.append(r.name).append(": ").append(w.text(passives[i][0])).append('\n');
            }
        }
    }
}
