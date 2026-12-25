// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/** What Prices and Synthesis Groups share: db/resident/item.wdb, with its fields found by the table's field list (ITEM_FIELDS). */
final class ItemTable {
    static final String PATH = "db/resident/item.wdb";
    private static final String[] FIELDS = {"sItemNameStringId", "sHelpStringId", "sScriptId", "uPurchasePrice", "uSellPrice", "u8MenuIcon",
        "u8ItemCategory", "i16ScriptArg0", "i16ScriptArg1", "u1IsUseBattleMenu", "u1IsUseMenu", "u1IsDisposable", "u1IsSellable", "u5Rank",
        "u6Genre", "u1IsIgnoreGenre", "u16SortAllByKCategory", "u16SortCategoryByCategory", "u16Experience", "i8Mulitplier",
        "u1IsUseItemChange"};

    final Wpd.Field buy, sell, group;

    private ItemTable(Wpd w) {
        buy = w.field(FIELDS, "uPurchasePrice");
        sell = w.field(FIELDS, "uSellPrice");
        group = w.field(FIELDS, "u6Genre");
    }

    static ItemTable of(Wpd w) {
        ItemTable t = new ItemTable(w);
        return t.buy == null || t.sell == null || t.group == null ? null : t;
    }
}
