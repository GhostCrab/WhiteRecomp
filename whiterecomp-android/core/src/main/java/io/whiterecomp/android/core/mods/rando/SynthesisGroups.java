// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/** Which synthesis group each accessory belongs to, traded among the accessories. */
final class SynthesisGroups implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.EQUIPMENT, "synthesis", "Synthesis Groups",
            "Which synthesis group each accessory belongs to (synthesized abilities).");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(ItemTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        ItemTable t = ItemTable.of(w);
        if (t == null) return;
        List<Wpd.Record> accessories = new ArrayList<>();
        for (Wpd.Record r : w.records) if (r.name.startsWith("acc_")) accessories.add(r);
        long[] groups = new long[accessories.size()];
        for (int i = 0; i < groups.length; i++) groups[i] = w.get(accessories.get(i), t.group);
        Rng.of(choices.seed(), "synthesis groups").shuffle(groups);
        moved.append("\n== Synthesis groups (accessory: group)\n");
        for (int i = 0; i < groups.length; i++) {
            w.set(accessories.get(i), t.group, groups[i]);
            moved.append(accessories.get(i).name).append(": ").append(groups[i]).append('\n');
        }
    }
}
