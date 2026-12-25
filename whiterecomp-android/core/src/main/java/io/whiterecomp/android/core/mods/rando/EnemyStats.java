// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/**
 * HP, Strength and Magic, each with its own strength. The three draws for an enemy are always made, in this order, so that
 * one's result never depends on whether the others are on. Records of 100 HP or less are scripted targets and stay, which
 * is why the three are one step: a changed HP mustn't decide what happens to the other two.
 */
final class EnemyStats implements RandoStep {
    static final RandoPart HP = new RandoPart(RandoPart.ENEMIES, "enemyhp", "Enemy HP", "Each enemy's HP changed by up to this much.", "±10%", "±25%", "±50%");
    static final RandoPart STRENGTH = new RandoPart(RandoPart.ENEMIES, "enemystr", "Enemy Strength", "Each enemy's Strength changed by up to this much.",
            "±10%", "±25%", "±50%");
    static final RandoPart MAGIC = new RandoPart(RandoPart.ENEMIES, "enemymag", "Enemy Magic", "Each enemy's Magic changed by up to this much.",
            "±10%", "±25%", "±50%");

    private static final int HP_AT = 0x10, MAGIC_AT = 0x10c, STRENGTH_AT = 0x10e;

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(EnemyTable.PATH) && (choices.does(HP) || choices.does(STRENGTH) || choices.does(MAGIC));
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        double hp = choices.range(HP), strength = choices.range(STRENGTH), magic = choices.range(MAGIC);
        for (Wpd.Record e : EnemyTable.enemies(w)) {
            if (w.word32(e.at + HP_AT) <= 100) continue;
            Rng rng = Rng.of(choices.seed(), "enemy stats " + e.name);
            double forHp = rng.unit(), forStrength = rng.unit(), forMagic = rng.unit();
            if (hp > 0) w.put32(e.at + HP_AT, Wpd.scaled(w.word32(e.at + HP_AT), Rng.factor(forHp, hp), 1));
            if (strength > 0) {
                w.put16(e.at + STRENGTH_AT, (int) Math.min(0xffff, Wpd.scaled(w.word16(e.at + STRENGTH_AT), Rng.factor(forStrength, strength), 0)));
            }
            if (magic > 0) w.put16(e.at + MAGIC_AT, (int) Math.min(0xffff, Wpd.scaled(w.word16(e.at + MAGIC_AT), Rng.factor(forMagic, magic), 0)));
        }
    }
}
