// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * What the equipment's parts share: db/resident/item_weapon.wdb, whose records named wea_... are weapons and acc_... are
 * accessories, with their fields found by the table's field list (rando.odin, WEAPON_FIELDS). A table that hasn't got them all
 * where they belong is left alone by every one of these parts.
 */
final class WeaponTable {
    static final String PATH = "db/resident/item_weapon.wdb";
    private static final String[] FIELDS = {
        "sWeaponCharaSpecId", "sWeaponCharaSpecId2", "sAbility", "sAbility2", "sAbility3", "sUpgradeAbility", "sAbilityHelpStringId",
        "uBuyPriceIncrement", "uSellPriceIncrement", "sDisasItem1", "sDisasItem2", "sDisasItem3", "sDisasItem4", "sDisasItem5",
        "u8UnkVal1", "u8UnkVal2", "u2UnkVal3", "u7MaxLvl", "u4UnkVal4", "u1IsLightningUse", "u1IsSazzUse", "u1IsSnowUse",
        "i10ExpRate1", "i10ExpRate2", "i10ExpRate3", "u1IsVaniraUse", "u1IsHopeUse", "u8StatusModKind0", "u8StatusModKind1",
        "u4StatusModType", "u1IsFangUse", "u1UnkBool1", "u16UnkVal5", "i16StatusModVal", "u16UnkVal6", "i16AttackModVal",
        "u16UnkVal7", "i16MagicModVal"};

    final Wpd table;
    final Wpd.Field strength, magic, strengthPerLevel, magicPerLevel, bonus, bonusPerLevel, ability, ability2, ability3, help, kind0, kind1,
            modType, expRate1, expRate2;

    private WeaponTable(Wpd table) {
        this.table = table;
        strength = field("u16UnkVal6");
        magic = field("u16UnkVal7");
        strengthPerLevel = field("i16AttackModVal");
        magicPerLevel = field("i16MagicModVal");
        bonus = field("u16UnkVal5");
        bonusPerLevel = field("i16StatusModVal");
        ability = field("sAbility");
        ability2 = field("sAbility2");
        ability3 = field("sAbility3");
        help = field("sAbilityHelpStringId");
        kind0 = field("u8StatusModKind0");
        kind1 = field("u8StatusModKind1");
        modType = field("u4StatusModType");
        expRate1 = field("i10ExpRate1");
        expRate2 = field("i10ExpRate2");
    }

    private Wpd.Field field(String name) {
        return table.field(FIELDS, name);
    }

    static WeaponTable of(Wpd table) {
        WeaponTable t = new WeaponTable(table);
        for (Wpd.Field f : new Wpd.Field[] {t.strength, t.magic, t.strengthPerLevel, t.magicPerLevel, t.bonus, t.bonusPerLevel, t.ability,
                t.ability2, t.ability3, t.help, t.kind0, t.kind1, t.modType, t.expRate1, t.expRate2}) {
            if (f == null) return null;
        }
        return t;
    }

    /**
     * A field varied by a factor of this range, drawn even where there is nothing to vary. A signed one keeps its sign and is
     * at least 1 away from 0; 0 stays 0.
     */
    void vary(Wpd.Record r, Wpd.Field f, Rng rng, double range, boolean signed) {
        double factor = rng.factor(range);
        if (!signed) {
            table.set(r, f, Math.min(Wpd.scaled(table.get(r, f), factor, 1), f.max()));
            return;
        }
        long x = table.get(r, f);
        if (f.width < 32 && x >>> (f.width - 1) != 0) x -= 1L << f.width;
        if (x == 0) return;
        double exact = x * factor;
        long y = (long) (exact >= 0 ? Math.floor(exact + 0.5) : -Math.floor(-exact + 0.5));
        long top = (1L << (f.width - 1)) - 1;
        y = x > 0 ? Math.max(1, Math.min(top, y)) : Math.max(-top, Math.min(-1, y));
        table.set(r, f, y);
    }
}
