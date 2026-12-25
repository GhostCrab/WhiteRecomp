// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/** The common and rare drops of the enemies, each kind traded among those that drop something; key items stay. */
final class EnemyDrops implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.ENEMIES, "drops", "Enemy Drops",
            "The common and rare items enemies drop, traded among the enemies.");

    private static final int COMMON_AT = 0xf0; // (the rare one 4 bytes on)

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        List<Wpd.Record> enemies = EnemyTable.enemies(w);
        for (int kind = 0; kind < 2; kind++) {
            List<Wpd.Record> with = new ArrayList<>();
            for (Wpd.Record e : enemies) {
                String item = w.text(w.word32(e.at + COMMON_AT + 4 * kind));
                if (!item.isEmpty() && !item.startsWith("key_")) with.add(e);
            }
            long[] drops = new long[with.size()];
            for (int i = 0; i < drops.length; i++) drops[i] = w.word32(with.get(i).at + COMMON_AT + 4 * kind);
            Rng.of(choices.seed(), kind == 0 ? "enemy drops common" : "enemy drops rare").shuffle(drops);
            for (int i = 0; i < drops.length; i++) w.put32(with.get(i).at + COMMON_AT + 4 * kind, drops[i]);
        }
        moved.append("\n== Enemy drops (enemy: common / rare)\n");
        for (Wpd.Record e : enemies) {
            String common = w.text(w.word32(e.at + COMMON_AT)), rare = w.text(w.word32(e.at + COMMON_AT + 4));
            if (!common.isEmpty() || !rare.isEmpty()) moved.append(e.name).append(": ").append(common).append(" / ").append(rare).append('\n');
        }
    }
}
