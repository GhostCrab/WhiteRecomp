// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * db/resident/treasurebox.wdb: what the treasure spheres and the Cie'th Stone missions give, traded among the boxes, and with
 * "Contents & Amounts" how many too. The shop passes and other key items, the tutorial's Phoenix Down and a box that leads to
 * another, or is led to, stay.
 */
final class Treasures implements RandoStep {
    static final RandoPart PART = new RandoPart(RandoPart.SHOPS, "treasures", "Treasures",
            "What the treasure spheres and Cie'th Stone missions give, traded among them (key items stay). With amounts: how many too.",
            "Contents", "Contents & Amounts");

    private static final String PATH = "db/resident/treasurebox.wdb";
    private static final String[] FIELDS = {"sItemResourceId", "iItemCount", "sNextTreasureBoxResourceId"};

    @Override
    public boolean changes(String path, RandoChoices choices) {
        return path.equals(PATH) && choices.does(PART);
    }

    @Override
    public void apply(Wpd w, String path, RandoChoices choices, StringBuilder moved) {
        Wpd.Field item = w.field(FIELDS, "sItemResourceId"), count = w.field(FIELDS, "iItemCount"),
                next = w.field(FIELDS, "sNextTreasureBoxResourceId");
        if (item == null || count == null || next == null) return;
        Set<String> led = new HashSet<>();
        for (Wpd.Record r : w.records) {
            String to = w.text(w.get(r, next));
            if (!to.isEmpty()) led.add(to);
        }
        List<Wpd.Record> boxes = new ArrayList<>();
        for (Wpd.Record r : w.records) {
            String what = w.text(w.get(r, item));
            if (what.startsWith("key_") || what.equals("phoenix") || !w.text(w.get(r, next)).isEmpty() || led.contains(r.name)) continue;
            if (what.isEmpty() && w.get(r, count) == 0) continue;
            boxes.add(r);
        }
        long[][] contents = new long[boxes.size()][];
        for (int i = 0; i < contents.length; i++) contents[i] = new long[] {w.get(boxes.get(i), item), w.get(boxes.get(i), count)};
        Rng.of(choices.seed(), "treasures").shuffle(contents);
        if (choices.strength(PART) == 1) {
            Rng amounts = Rng.of(choices.seed(), "treasure amounts");
            for (long[] content : contents) {
                int now = (int) content[1];
                if (now <= 0) continue;
                String what = w.text(content[0]);
                if (what.isEmpty()) { // (gil, in whole tens)
                    content[1] = Math.max(10, (int) Math.round(now * amounts.factor(0.5) / 10) * 10) & 0xffffffffL;
                } else if (what.startsWith("it_") || what.startsWith("material_")) {
                    content[1] = Math.max(1, (int) Math.round(now * (0.5 + amounts.unit() * 1.5))) & 0xffffffffL;
                }
            }
        }
        moved.append("\n== Treasures (box: item x count; no item: gil)\n");
        for (int i = 0; i < contents.length; i++) {
            w.set(boxes.get(i), item, contents[i][0]);
            w.set(boxes.get(i), count, contents[i][1]);
            String what = w.text(contents[i][0]);
            moved.append(boxes.get(i).name).append(": ").append(what.isEmpty() ? "gil" : what).append(" x ").append(contents[i][1]).append('\n');
        }
    }
}
