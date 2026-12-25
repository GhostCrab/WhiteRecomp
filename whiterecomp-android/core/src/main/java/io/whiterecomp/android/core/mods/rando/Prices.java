// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

/** Buying and selling prices, each item's by one factor. */
final class Prices implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.SHOPS, "prices", "Prices", "Buying and selling prices changed by up to this much.",
            "±25%", "±50%");

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(ItemTable.PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        ItemTable t = ItemTable.of(w);
        if (t == null) return;
        double range = choices.range(PART);
        for (Wpd.Record r : w.records) {
            long buy = w.get(r, t.buy), sell = w.get(r, t.sell);
            if (buy == 0 && sell == 0) continue;
            double factor = Rng.of(choices.seed(), "price " + r.name).factor(range);
            w.set(r, t.buy, Wpd.scaled(buy, factor, 1));
            w.set(r, t.sell, Wpd.scaled(sell, factor, 1));
        }
    }
}
