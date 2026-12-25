// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * What the Crystarium's parts share: one table for each character, db/crystal/crystal_*.wdb, whose records are its nodes.
 * A node that costs nothing is a character's start and always stays, as do the role levels (rando.odin, rando_crystal).
 */
final class CrystalTable {
    static final int HP = 1, MAGIC = 3, ATB = 5, SLOT = 4, ABILITY = 6;
    private static final String[] FIELDS = {"uCPCost", "sAbilityID", "u4Role", "u4CrystalStage", "u8NodeType", "u16NodeVal"};

    final Wpd table;
    /** The table's name, such as "crystal_lightning": each character's numbers are its own. */
    final String name;
    final Wpd.Field cost, ability, role, stage, type, value;

    private CrystalTable(Wpd table, String name) {
        this.table = table;
        this.name = name;
        cost = table.field(FIELDS, "uCPCost");
        ability = table.field(FIELDS, "sAbilityID");
        role = table.field(FIELDS, "u4Role");
        stage = table.field(FIELDS, "u4CrystalStage");
        type = table.field(FIELDS, "u8NodeType");
        value = table.field(FIELDS, "u16NodeVal");
    }

    static boolean is(String path) {
        return path.startsWith("db/crystal/crystal_") && path.endsWith(".wdb");
    }

    /** @return null when a field isn't where it should be: the table is left as it is */
    static CrystalTable of(Wpd table, String path) {
        String name = path.substring(path.lastIndexOf('/') + 1, path.length() - ".wdb".length());
        CrystalTable t = new CrystalTable(table, name);
        return t.cost == null || t.ability == null || t.role == null || t.stage == null || t.type == null || t.value == null ? null : t;
    }

    /** A node that gives HP, Strength or Magic. */
    boolean isStat(Wpd.Record node) {
        long t = table.get(node, type);
        return t >= HP && t <= MAGIC;
    }
}
