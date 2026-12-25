// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.List;

/**
 * What the enemies' parts share: db/resident/bt_chara_spec.wdb, whose records named m... are the enemies, 360 bytes each,
 * with their numbers at fixed places (rando.odin, EN_*).
 */
final class EnemyTable {
    static final String PATH = "db/resident/bt_chara_spec.wdb";
    private static final int SIZE = 0x164;

    private EnemyTable() {}

    static List<Wpd.Record> enemies(Wpd w) {
        List<Wpd.Record> enemies = new ArrayList<>();
        for (Wpd.Record r : w.records) if (r.name.startsWith("m") && r.size >= SIZE) enemies.add(r);
        return enemies;
    }
}
