// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/**
 * db/resident/bt_scene.wdb's word 13 of each battle: the shroud it can leave, or a story battle's fixed reward. The shrouds are
 * traded among the battles that have one; the rewards stay.
 */
final class BattleShrouds implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.BATTLES, "shrouds", "Battle Shrouds",
            "The shroud a battle can leave behind, traded among the battles.");

    private static final String PATH = "db/resident/bt_scene.wdb";
    private static final int WORD = 13;

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        List<Wpd.Record> battles = new ArrayList<>();
        for (Wpd.Record r : w.records) {
            if (!r.name.startsWith("btsc") || 4 * WORD + 4 > r.size) continue;
            String item = w.text(w.word(r, WORD));
            if (item.startsWith("it_") && item.endsWith("smoke")) battles.add(r);
        }
        long[] shrouds = new long[battles.size()];
        for (int i = 0; i < shrouds.length; i++) shrouds[i] = w.word(battles.get(i), WORD);
        Rng.of(choices.seed(), "battle shrouds").shuffle(shrouds);
        moved.append("\n== Battle shrouds (battle: item)\n");
        for (int i = 0; i < shrouds.length; i++) {
            w.put32(battles.get(i).at + 4 * WORD, shrouds[i]);
            moved.append(battles.get(i).name).append(": ").append(w.text(shrouds[i])).append('\n');
        }
    }
}
