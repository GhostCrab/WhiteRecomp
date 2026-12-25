// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * db/resident/shop.wdb. Shop Items: every item a shop sells mapped to another that is sold somewhere, the same in all of a
 * shop's versions, so that each version still sells what the one before did. Shop Passes: which pass opens which shop. The two
 * are one step, since the list of the shops is written once, after both.
 */
final class Shops implements RandoStep {
    static final RandoPart ITEMS = new RandoPart(RandoPart.SHOPS, "shopitems", "Shop Items",
            "What each shop sells: every item it sells becomes another shop item.");
    static final RandoPart PASSES = new RandoPart(RandoPart.SHOPS, "shoppasses", "Shop Passes", "Which pass opens which shop.");

    private static final String PATH = "db/resident/shop.wdb";
    private static final int SOLD = 32;

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(PATH) && (choices.does(ITEMS) || choices.does(PASSES));
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        String[] fields = new String[6 + SOLD];
        String[] first = {"sFlagItemId", "sUnlockEventID", "sShopNameLabel", "sSignId", "sExplanationLabel", "sUnkStringVal1"};
        System.arraycopy(first, 0, fields, 0, first.length);
        for (int k = 0; k < SOLD; k++) fields[first.length + k] = "sItemLabel" + (k + 1);
        Wpd.Field pass = w.field(fields, "sFlagItemId");
        List<Wpd.Field> items = new ArrayList<>();
        for (int k = 0; k < SOLD; k++) items.add(w.field(fields, "sItemLabel" + (k + 1)));
        if (pass == null || items.get(SOLD - 1) == null) return;
        if (choices.does(ITEMS)) permute(w, items, Rng.of(choices.seed(), "shop items"));
        if (choices.does(PASSES)) permute(w, Collections.singletonList(pass), Rng.of(choices.seed(), "shop passes"));
        moved.append("\n== Shops (shop version: pass: items)\n");
        for (Wpd.Record r : w.records) {
            moved.append(r.name).append(": ").append(w.text(w.get(r, pass))).append(':');
            for (Wpd.Field f : items) {
                String item = w.text(w.get(r, f));
                if (!item.isEmpty()) moved.append(' ').append(item);
            }
            moved.append('\n');
        }
    }

    /** One mapping of the texts' places onto themselves, by the values these fields have, made in every record. */
    private static void permute(Wpd w, List<Wpd.Field> fields, Rng rng) {
        Set<Long> seen = new LinkedHashSet<>();
        for (Wpd.Record r : w.records) {
            for (Wpd.Field f : fields) {
                long value = w.get(r, f);
                if (!w.text(value).isEmpty()) seen.add(value);
            }
        }
        Long[] from = seen.toArray(new Long[0]);
        Long[] to = from.clone();
        rng.shuffle(to);
        Map<Long, Long> map = new HashMap<>();
        for (int i = 0; i < from.length; i++) map.put(from[i], to[i]);
        for (Wpd.Record r : w.records) {
            for (Wpd.Field f : fields) {
                Long now = map.get(w.get(r, f));
                if (now != null) w.set(r, f, now);
            }
        }
    }
}
