// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the parts of ticket 64 on made-up tables with texts, over many seeds; what must never change, the ready-made
// choices, the rules a run keeps and the list of what moved.
package io.whiterecomp.android.core.mods.rando;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.mods.ChangeSource;
import io.whiterecomp.android.core.mods.MadeUpArchives;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RandomizerRestTest {
    @TempDir Path temp;

    private static RandoChoices on(int seed, String parts) {
        return RandoChoices.parse("1 " + String.format("%08X", seed) + " " + parts);
    }

    /** The texts of a made-up table: each has its place, and the empty one is at 0. */
    private static final class Texts {
        private final StringBuilder all = new StringBuilder("\0");
        private final Map<String, Integer> places = new LinkedHashMap<>();

        int of(String text) {
            if (text.isEmpty()) return 0;
            return places.computeIfAbsent(text, t -> {
                int at = all.length();
                all.append(t).append('\0');
                return at;
            });
        }
    }

    private static byte[] words(int... words) {
        ByteBuffer b = ByteBuffer.allocate(4 * words.length);
        for (int w : words) b.putInt(w);
        return b.array();
    }

    private static int word(byte[] table, String record, int k) {
        return ByteBuffer.wrap(MadeUpTables.record(table, record)).getInt(4 * k);
    }

    private static String text(byte[] table, int at) {
        byte[] strings = MadeUpTables.record(table, "!!string");
        int end = at;
        while (strings[end] != 0) end++;
        return new String(strings, at, end - at, StandardCharsets.US_ASCII);
    }

    private static byte[] apply(RandoStep step, byte[] table, String path, RandoChoices choices) {
        byte[] copy = table.clone();
        step.apply(Wpd.open(copy), path, choices, new StringBuilder());
        return copy;
    }

    // ---- treasures

    private static final String TREASURES = "db/resident/treasurebox.wdb";

    private static byte[] boxes() {
        Texts t = new Texts();
        String[] items = {"", "it_made_a", "it_made_b", "material_made", "key_made_a", "phoenix", "it_made_c", "it_made_d", "other_made"};
        Map<String, byte[]> records = new LinkedHashMap<>();
        for (int i = 0; i < items.length; i++) records.put("tre_" + i, words(t.of(items[i]), items[i].isEmpty() ? 100 + 10 * i : i + 1, 0));
        records.put("tre_led", words(t.of("it_made_a"), 1, 0)); // (the box another leads to)
        records.put("tre_chain", words(t.of("it_made_b"), 2, t.of("tre_led")));
        records.put("tre_none", words(0, 0, 0));
        return MadeUpTables.table(records, t.all.toString(), 2, 3, 2);
    }

    @Test
    void keyItemsThePhoenixDownAndChainedBoxesStayAndTheRestTrade() {
        byte[] table = boxes();
        List<String> stay = List.of("tre_4", "tre_5", "tre_led", "tre_chain", "tre_none");
        for (int seed = 1; seed <= 60; seed++) {
            byte[] after = apply(new Treasures(), table, TREASURES, on(seed, "treasures=1"));
            for (String name : stay) assertArrayEquals(MadeUpTables.record(table, name), MadeUpTables.record(after, name), name + " seed " + seed);
            assertEquals(contents(table), contents(after), "traded, not invented");
        }
    }

    private static List<String> contents(byte[] table) {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < 9; i++) all.add(text(table, word(table, "tre_" + i, 0)) + " x " + word(table, "tre_" + i, 1));
        Collections.sort(all);
        return all;
    }

    @Test
    void amountsVaryOnlyWithContentsAndAmounts() {
        byte[] table = boxes();
        boolean varied = false;
        for (int seed = 1; seed <= 60; seed++) {
            byte[] after = apply(new Treasures(), table, TREASURES, on(seed, "treasures=2"));
            for (int i = 0; i < 9; i++) {
                int count = word(after, "tre_" + i, 1);
                assertTrue(count >= 1, "seed " + seed);
                if (text(after, word(after, "tre_" + i, 0)).isEmpty()) assertEquals(0, count % 10, "gil in whole tens");
            }
            varied |= !contents(table).equals(contents(after));
        }
        assertTrue(varied);
    }

    // ---- shrouds, shops

    @Test
    void onlyTheShroudsTradeAndAStorysRewardStays() {
        Texts t = new Texts();
        String[] held = {"it_made1smoke", "it_made2smoke", "", "key_made_b", "it_made3smoke", "it_made_a"};
        Map<String, byte[]> records = new LinkedHashMap<>();
        for (int i = 0; i < held.length; i++) {
            int[] w = new int[14];
            w[13] = t.of(held[i]);
            records.put("btsc0300" + i, words(w));
        }
        byte[] table = MadeUpTables.table(records, t.all.toString(), 2);
        for (int seed = 1; seed <= 30; seed++) {
            byte[] after = apply(new BattleShrouds(), table, "db/resident/bt_scene.wdb", on(seed, "shrouds=1"));
            for (int i : new int[] {2, 3, 5}) assertEquals(word(table, "btsc0300" + i, 13), word(after, "btsc0300" + i, 13));
            List<Integer> was = new ArrayList<>(), now = new ArrayList<>();
            for (int i : new int[] {0, 1, 4}) {
                was.add(word(table, "btsc0300" + i, 13));
                now.add(word(after, "btsc0300" + i, 13));
            }
            Collections.sort(was);
            Collections.sort(now);
            assertEquals(was, now);
        }
    }

    private static byte[] shops() {
        Texts t = new Texts();
        Map<String, byte[]> records = new LinkedHashMap<>();
        String[][] sold = {{"key_made_shop_a", "it_made_a", "it_made_b"}, {"key_made_shop_a", "it_made_a", "it_made_b", "it_made_c"}, {"key_made_shop_b", "material_made"}};
        for (int i = 0; i < sold.length; i++) {
            int[] w = new int[38];
            w[0] = t.of(sold[i][0]);
            for (int k = 1; k < sold[i].length; k++) w[5 + k] = t.of(sold[i][k]);
            records.put("shop_" + i, words(w));
        }
        return MadeUpTables.table(records, t.all.toString(), 2);
    }

    @Test
    void everyShopsItemsAreMappedTheSameInAllItsVersionsAndPassesTradeAmongThemselves() {
        byte[] table = shops();
        for (int seed = 1; seed <= 30; seed++) {
            byte[] after = apply(new Shops(), table, "db/resident/shop.wdb", on(seed, "shopitems=1,shoppasses=1"));
            for (int k = 1; k <= 2; k++) assertEquals(word(after, "shop_0", 5 + k), word(after, "shop_1", 5 + k), "seed " + seed);
            assertEquals(word(after, "shop_0", 0), word(after, "shop_1", 0));
            assertTrue(Arrays.asList(word(table, "shop_0", 0), word(table, "shop_2", 0)).contains(word(after, "shop_2", 0)));
        }
    }

    // ---- items, equipment, drops

    private static byte[] items() {
        // (name, help, script: three texts; buy, sell; 12 bytes of small fields, the genre among them)
        Map<String, byte[]> records = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) records.put((i < 4 ? "acc_00" : "it_00") + i, words(0, 0, 0, i == 2 ? 0 : 100 * (i + 1), i == 2 ? 0 : 50 * (i + 1), 0, 0, (i + 1) << 14, 0));
        return MadeUpTables.table(records, "\0", 2, 2, 2, 3, 3, 0, 0, 0, 0);
    }

    @Test
    void pricesVaryTogetherAndNothingFreeGetsAPriceAndSynthesisGroupsTradeAmongAccessories() {
        byte[] table = items();
        for (int seed = 1; seed <= 30; seed++) {
            byte[] priced = apply(new Prices(), table, ItemTable.PATH, on(seed, "prices=1"));
            assertEquals(0, word(priced, "acc_002", 3));
            int buy = word(priced, "acc_001", 3), sell = word(priced, "acc_001", 4);
            assertTrue(buy >= 150 && buy <= 250);
            assertEquals(buy / 2.0, sell, 1.0);
            byte[] grouped = apply(new SynthesisGroups(), table, ItemTable.PATH, on(seed, "synthesis=1"));
            for (int i = 4; i < 6; i++) assertArrayEquals(MadeUpTables.record(table, "it_00" + i), MadeUpTables.record(grouped, "it_00" + i));
        }
    }

    @Test
    void dropsTradeByKindAndKeyItemsStay() {
        Texts t = new Texts();
        Map<String, byte[]> records = new LinkedHashMap<>();
        String[][] drops = {{"it_a", "it_b"}, {"it_c", ""}, {"key_made_c", "it_d"}, {"", ""}, {"it_e", "it_f"}};
        for (int i = 0; i < drops.length; i++) {
            byte[] enemy = MadeUpTables.enemy(i, 500);
            ByteBuffer.wrap(enemy).putInt(0xf0, t.of(drops[i][0])).putInt(0xf4, t.of(drops[i][1]));
            records.put("m00" + i, enemy);
        }
        byte[] table = MadeUpTables.table(records, t.all.toString(), 0);
        for (int seed = 1; seed <= 40; seed++) {
            byte[] after = apply(new EnemyDrops(), table, EnemyTable.PATH, on(seed, "drops=1"));
            assertEquals(text(table, word(table, "m002", 0xf0 / 4)), text(after, word(after, "m002", 0xf0 / 4)), "a key item stays");
            assertEquals(word(table, "m003", 0xf0 / 4), word(after, "m003", 0xf0 / 4));
            for (int at : new int[] {0xf0, 0xf4}) {
                List<Integer> was = new ArrayList<>(), now = new ArrayList<>();
                for (int i = 0; i < drops.length; i++) {
                    was.add(word(table, "m00" + i, at / 4));
                    now.add(word(after, "m00" + i, at / 4));
                }
                Collections.sort(was);
                Collections.sort(now);
                assertEquals(was, now);
            }
        }
    }

    /** The weapon table's record: its fields up to the last one used, 14 words of texts and prices and the packed rest. */
    private static byte[] weapons() {
        Texts t = new Texts();
        Map<String, byte[]> records = new LinkedHashMap<>();
        String[] names = {"wea_lig_001", "wea_lig_002", "wea_lig_003", "wea_fan_001", "wea_fan_002", "acc_001_1", "acc_001_2", "acc_002_1",
                "acc_002_2", "acc_003_1"};
        for (int i = 0; i < names.length; i++) {
            int[] w = new int[24];
            w[2] = t.of("ab_" + i);
            w[6] = t.of("help_" + i);
            // (the numbers after the text words, small enough to vary either way)
            for (int k = 14; k < w.length; k++) w[k] = 0x00280028 + i;
            records.put(names[i], words(w));
        }
        return MadeUpTables.table(records, t.all.toString(), 2, 2, 2, 2, 2, 2, 2, 3, 3, 2, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    @Test
    void passivesStayWithTheirCharacterAndAccessoryEffectsStayTierForTier() {
        byte[] table = weapons();
        for (int seed = 1; seed <= 40; seed++) {
            byte[] after = apply(new WeaponPassives(), table, WeaponTable.PATH, on(seed, "wpassives=1"));
            for (String who : new String[] {"lig", "fan"}) {
                List<String> was = new ArrayList<>(), now = new ArrayList<>();
                for (int i = 1; i <= (who.equals("lig") ? 3 : 2); i++) {
                    String name = "wea_" + who + "_00" + i;
                    was.add(text(table, word(table, name, 2)) + text(table, word(table, name, 6)));
                    now.add(text(after, word(after, name, 2)) + text(after, word(after, name, 6)));
                }
                Collections.sort(was);
                Collections.sort(now);
                assertEquals(was.stream().map(s -> s.substring(0, 2)).collect(Collectors.toList()).size(), now.size());
                assertEquals(was, now, "an ability goes with its help text");
            }
            byte[] traded = apply(new AccessoryEffects(), table, WeaponTable.PATH, on(seed, "accessories=1"));
            // (two tiers trade with two tiers; the family of one tier has nobody to trade with)
            assertArrayEquals(MadeUpTables.record(table, "acc_003_1"), MadeUpTables.record(traded, "acc_003_1"));
            String first = text(traded, word(traded, "acc_001_1", 2)), second = text(traded, word(traded, "acc_001_2", 2));
            assertTrue(first.equals("ab_5") && second.equals("ab_6") || first.equals("ab_7") && second.equals("ab_8"), first + " " + second);
        }
    }

    // ---- music, encounters

    private static RandoRemap.Entries entries(Map<String, byte[]> tables) {
        return new RandoRemap.Entries() {
            @Override
            public java.util.Set<String> paths() {
                return tables.keySet();
            }

            @Override
            public Wpd table(String path) {
                byte[] t = tables.get(path);
                return t == null ? null : Wpd.open(t);
            }
        };
    }

    @Test
    void theMusicTradesAndTheFanfareAndJinglesStay() throws IOException {
        Map<String, byte[]> tracks = new LinkedHashMap<>();
        for (String name : new String[] {"a", "b", "c", "d"}) tracks.put("sound/pack/8000/us/music_" + name + ".win32.scd", null);
        for (String name : new String[] {"music_fanfare", "music_result", "music_6gameover", "voice_x"}) tracks.put("sound/pack/8000/us/" + name + ".win32.scd", null);
        tracks.put("sound/other/music_e.win32.scd", null);
        boolean moved = false;
        for (int seed = 1; seed <= 30; seed++) {
            Map<String, String> points = new TreeMap<>();
            new Music().remap(entries(tracks), on(seed, "music=1"), points, new StringBuilder());
            for (Map.Entry<String, String> p : points.entrySet()) {
                assertTrue(p.getKey().contains("/music_") && !p.getKey().contains("fanfare") && !p.getKey().contains("result") && !p.getKey().contains("gameover"));
                assertTrue(p.getKey().startsWith("sound/pack/8000/") && p.getValue().startsWith("sound/pack/8000/"));
            }
            assertTrue(points.values().stream().distinct().count() == points.size(), "traded, not doubled");
            moved |= !points.isEmpty();
        }
        assertTrue(moved);
    }

    private static final Map<String, byte[]> BATTLES = battles();

    /**
     * Battles of one arena: two of chapter 3 with the same enemies, a smaller one, a boss's (its enemy is met nowhere else),
     * one of chapter 1, a scripted one and a mission's.
     */
    private static Map<String, byte[]> battles() {
        Texts t = new Texts();
        Map<String, byte[]> scene = new LinkedHashMap<>(), missions = new LinkedHashMap<>(), all = new LinkedHashMap<>();
        String[][] found = {{"03001", "m001 m002"}, {"03002", "m001 m002"}, {"03003", "m001"}, {"03004", "m666"}, {"01001", "m001 m002"},
                {"03005", "m001 m002"}, {"03006", "m001 m002"}};
        for (String[] b : found) {
            int[] w = new int[14];
            w[3] = t.of("arena");
            w[4] = t.of("map");
            if (b[0].equals("03005")) w[6] = t.of("event");
            scene.put("btsc" + b[0], words(w));
            Texts names = new Texts();
            for (String m : b[1].split(" ")) names.of(m);
            all.put("btscene/wdb/entry/btsc" + b[0] + ".wdb", MadeUpTables.table(Map.of("x", words(0)), names.all.toString(), 0));
        }
        int[] mission = new int[20];
        mission[19] = 3006;
        missions.put("mission_1", words(mission));
        all.put("db/resident/bt_scene.wdb", MadeUpTables.table(scene, t.all.toString(), 2));
        all.put("db/resident/mission.wdb", MadeUpTables.table(missions, "\0", 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3));
        return all;
    }

    @Test
    void bossesScriptedBattlesMissionsAndTheFirstChaptersKeepTheirFormations() throws IOException {
        boolean changed = false;
        for (int seed = 1; seed <= 60; seed++) {
            Map<String, String> points = new TreeMap<>();
            new Encounters().remap(entries(BATTLES), on(seed, "encounters=1"), points, new StringBuilder());
            for (Map.Entry<String, String> p : points.entrySet()) {
                String battle = p.getKey().substring(18, 27), other = p.getValue().substring(18, 27);
                assertTrue(List.of("btsc03001", "btsc03002").contains(battle) || battle.equals("btsc03003"), battle);
                assertTrue(List.of("btsc03001", "btsc03002", "btsc03003").contains(other), other);
                if (battle.equals("btsc03003")) assertEquals("btsc03003", other, "only enemies it already has");
                changed = true;
            }
        }
        assertTrue(changed);
    }

    // ---- the ready-made choices and the rules

    @Test
    void theReadyMadeChoicesAreToldApartAndAChangeByHandIsCustom() {
        for (String name : RandoPresets.NAMES) {
            RandoChoices choices = RandoPresets.apply(RandoChoices.none(), name);
            assertEquals(name, RandoPresets.of(choices));
            assertEquals(RandoPresets.CUSTOM, RandoPresets.of(choices.withPart(Randomizer.part("music"), choices.has(Randomizer.part("music")) ? -1 : 0)));
        }
        assertEquals(24, Randomizer.PARTS.size());
        for (int[] values : RandoPresets.values()) assertEquals(24, values.length);
    }

    private static List<ChangeSource.Change> asked(Randomizer randomizer, Map<String, byte[]> entries, Path temp, List<String> points)
            throws IOException {
        MadeUpArchives.Archive archive = MadeUpArchives.archive(entries, 8);
        Path data = Files.createTempFile(temp, "archive", ".bin");
        Files.write(data, archive.data());
        List<ChangeSource.Change> changes = new ArrayList<>();
        try (GameArchive read = GameArchive.open(archive.list(), data)) {
            randomizer.changes(new ChangeSource.Archive(ChangeSource.Archive.Kind.MAIN, "u", null), read, new ChangeSource.Changes() {
                @Override
                public void change(String path, ChangeSource.Change change) {
                    changes.add(o -> change.make(() -> entries.get(path).clone()));
                }

                @Override
                public void point(String path, String at) {
                    points.add(path + " <- " + at);
                }
            });
        }
        return changes;
    }

    /** A made-up second version of the rules: its treasures are traded by Upstream's, and the drops too. */
    private static RandoVersions twoVersions() {
        return new RandoVersions(3, Map.of(2, new RandoVersions.Rules(Randomizer.STEPS, Randomizer.REMAPS),
                3, new RandoVersions.Rules(List.of(new BattleShrouds()), List.of())));
    }

    @Test
    void aRunKeepsTheRulesItBeganWithInAnAppThatHasNewerOnes() throws IOException {
        Map<String, byte[]> entries = Map.of(TREASURES, boxes());
        RandoChoices begunOnTwo = on(5, "treasures=1").withRules(2);
        List<String> points = new ArrayList<>();
        assertEquals(1, asked(new Randomizer(() -> begunOnTwo, twoVersions()), entries, temp, points).size(), "version 2 changes it");
        assertEquals(0, asked(new Randomizer(() -> begunOnTwo.withRules(3), twoVersions()), entries, temp, points).size(), "version 3 doesn't");
        assertEquals(1, asked(new Randomizer(() -> begunOnTwo.withRules(0), twoVersions()), entries, temp, points).size(), "a run noted none: the first");
        assertNotEquals(new Randomizer(() -> begunOnTwo, twoVersions()).madeFrom(), new Randomizer(() -> begunOnTwo.withRules(3), twoVersions()).madeFrom());
    }

    @Test
    void aRunWhoseRulesTheAppHasNotIsNotMadeByOthers() {
        RandoChoices begunOnOne = on(5, "treasures=1").withRules(1);
        IllegalStateException said = assertThrows(IllegalStateException.class,
                () -> asked(new Randomizer(() -> begunOnOne, twoVersions()), Map.of(TREASURES, boxes()), temp, new ArrayList<>()));
        assertTrue(said.getMessage().contains("doesn't have"), said.getMessage());
    }

    @Test
    void theListHasTheSeedThePartsAndWhatMoved() throws IOException {
        RandoChoices choices = on(0xabcd, "treasures=2,music=1");
        Randomizer randomizer = new Randomizer(() -> choices);
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(TREASURES, boxes());
        entries.put("sound/pack/8000/us/music_a.win32.scd", new byte[] {1});
        entries.put("sound/pack/8000/us/music_b.win32.scd", new byte[] {2});
        List<String> points = new ArrayList<>();
        for (ChangeSource.Change change : asked(randomizer, entries, temp, points)) change.make(null);
        String list = new String(randomizer.files().get(Randomizer.LIST), StandardCharsets.UTF_8);
        assertTrue(list.startsWith("WhiteRecomp randomizer 2: seed 0000ABCD\nTreasures: Contents & Amounts\nMusic: On\n\n== Music"), list);
        assertTrue(list.contains("\n== Treasures (box: item x count; no item: gil)\ntre_0: "), list);
        assertEquals(points.isEmpty(), !list.contains("music_a.win32.scd: music_b"));
    }
}
