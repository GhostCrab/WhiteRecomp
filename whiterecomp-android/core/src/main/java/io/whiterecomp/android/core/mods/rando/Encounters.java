// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * A battle may come with the formation of another battle of its arena whose enemies are all among its own, so that only models
 * the area already has are drawn: its entry btscene/wdb/entry/btscNNNNN.wdb points at the other's data. Not: bosses and
 * scripted battles (an enemy met in no other battle, or the words 6, 7, 8, 11 or 12 of bt_scene set), chapters 1 and 2, and the
 * Cie'th Stone missions' battles.
 */
final class Encounters implements RandoRemap {
    static final RandoPart PART = new RandoPart(RandoPart.BATTLES, "encounters", "Encounters",
            "A battle may come with another formation of its area (its own kinds of enemies only; not bosses, missions or chapters 1 and 2).");

    private static final String ENTRY = "btscene/wdb/entry/";
    private static final String[] MISSION_FIELDS = {"sMissionTitleStringId", "sMissionExplanationStringId", "sMissionTargetStringId",
        "sMissionPosStringId", "sMissionMarkPosStringId", "sPosMarkerName", "sTreasureBoxId0", "sTreasureBoxId1", "sTreasureBoxId2",
        "sCharasetId0", "sCharasetId1", "sCharasetId2", "sCharasetId3", "sCharaspecId0", "sCharaspecId1", "sCharaspecId2",
        "sCharaspecId3", "sCharaspecId4", "sAreaActivationName", "iBattleSceneNum"};
    private static final int ARENA = 3;
    private static final int[] SCRIPTED = {6, 7, 8, 11, 12};

    private static final class Battle {
        final String name, arena;
        final Set<String> enemies;

        Battle(String name, String arena, Set<String> enemies) {
            this.name = name;
            this.arena = arena;
            this.enemies = enemies;
        }
    }

    @Override
    public boolean wanted(RandoChoices choices) {
        return choices.does(PART);
    }

    @Override
    public void remap(Entries entries, RandoChoices choices, Map<String, String> points, StringBuilder moved) throws IOException {
        Wpd scene = entries.table("db/resident/bt_scene.wdb"), missions = entries.table("db/resident/mission.wdb");
        if (scene == null || missions == null) return;
        Wpd.Field battleOf = missions.field(MISSION_FIELDS, "iBattleSceneNum");
        if (battleOf == null) return;
        Set<String> mission = new HashSet<>();
        for (Wpd.Record r : missions.records) {
            long n = missions.get(r, battleOf);
            if (n != 0) mission.add(String.format("btsc%05d", n));
        }
        List<Battle> battles = new ArrayList<>();
        Map<String, Integer> met = new HashMap<>();
        for (Wpd.Record r : scene.records) {
            if (!r.name.startsWith("btsc") || r.name.length() != 9) continue;
            Wpd entry = entries.table(ENTRY + r.name + ".wdb");
            if (entry == null) continue;
            Set<String> enemies = new TreeSet<>();
            for (String s : entry.texts()) {
                if (s.length() >= 2 && s.charAt(0) == 'm' && s.charAt(1) >= '0' && s.charAt(1) <= '9') enemies.add(s);
            }
            for (String e : enemies) met.merge(e, 1, Integer::sum);
            boolean scripted = false;
            for (int k : SCRIPTED) if (!scene.text(scene.word(r, k)).isEmpty()) scripted = true;
            String arena = scene.text(scene.word(r, ARENA));
            int chapter = chapter(r.name.substring(4, 6));
            if (scripted || enemies.isEmpty() || arena.isEmpty() || arena.equals("mset_test_btl") || chapter < 3 || chapter >= 20
                    || mission.contains(r.name)) continue;
            battles.add(new Battle(r.name, arena + "|" + scene.text(scene.word(r, ARENA + 1)), enemies));
        }
        moved.append("\n== Encounters (battle: now has the formation of)\n");
        for (Battle b : battles) {
            // (an enemy of this battle alone: a boss)
            if (b.enemies.stream().anyMatch(e -> met.get(e) < 2)) continue;
            List<String> candidates = new ArrayList<>();
            for (Battle c : battles) if (c.arena.equals(b.arena) && b.enemies.containsAll(c.enemies)) candidates.add(c.name);
            if (candidates.size() < 2) continue;
            String pick = candidates.get(Rng.of(choices.seed(), "encounter " + b.name).below(candidates.size()));
            if (pick.equals(b.name)) continue;
            points.put(ENTRY + b.name + ".wdb", ENTRY + pick + ".wdb");
            moved.append(b.name).append(": ").append(pick).append('\n');
        }
    }

    private static int chapter(String digits) {
        return digits.matches("[0-9]+") ? Integer.parseInt(digits) : 0;
    }
}
