// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: each part on made-up tables, over many seeds; that the same seed gives the same, and what must never change.
package io.whiterecomp.android.core.mods.rando;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.mods.ChangeSource;
import io.whiterecomp.android.core.mods.rando.MadeUpTables.Node;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class RandomizerTest {
    private static final String CRYSTAL = "db/crystal/crystal_lightning.wdb";

    private static RandoChoices on(int seed, String parts) {
        return RandoChoices.parse("1 " + String.format("%08X", seed) + " " + parts);
    }

    private static byte[] apply(RandoStep step, byte[] table, String path, RandoChoices choices) {
        byte[] copy = table.clone();
        step.apply(Wpd.open(copy), path, choices, new StringBuilder());
        return copy;
    }

    private static <T> List<T> sorted(List<T> list) {
        return list.stream().sorted((a, b) -> a.toString().compareTo(b.toString())).collect(Collectors.toList());
    }

    @Test
    void theStatsTradeWithinTheirStageAndNothingElseMoves() {
        List<Node> before = MadeUpTables.someNodes();
        byte[] table = MadeUpTables.crystal(before);
        for (int seed = 1; seed <= 40; seed++) {
            List<Node> after = MadeUpTables.nodes(apply(new CrystariumStats(), table, CRYSTAL, on(seed, "stats=1")));
            for (int stage = 1; stage <= 3; stage++) {
                assertEquals(sorted(bonuses(before, stage)), sorted(bonuses(after, stage)), "seed " + seed);
            }
            for (int i = 0; i < before.size(); i++) {
                Node a = before.get(i), b = after.get(i);
                assertEquals(List.of(a.cost(), a.ability(), a.role(), a.stage()), List.of(b.cost(), b.ability(), b.role(), b.stage()));
                if (a.cost() == 0 || a.type() > 3) assertEquals(a, b, "a start, a role level and other nodes stay");
            }
        }
    }

    private static List<String> bonuses(List<Node> nodes, int stage) {
        return nodes.stream().filter(n -> n.stage() == stage && n.type() <= 3 && n.cost() != 0).map(n -> n.type() + ":" + n.value())
                .collect(Collectors.toList());
    }

    @Test
    void theAbilitiesTradeWithinTheirRole() {
        List<Node> before = MadeUpTables.someNodes();
        byte[] table = MadeUpTables.crystal(before);
        boolean moved = false;
        for (int seed = 1; seed <= 40; seed++) {
            List<Node> after = MadeUpTables.nodes(apply(new CrystariumAbilities(), table, CRYSTAL, on(seed, "abilities=1")));
            for (int role = 1; role <= 3; role++) {
                int r = role;
                assertEquals(before.stream().filter(n -> n.role() == r && n.type() == 6).map(Node::ability).sorted().collect(Collectors.toList()),
                        after.stream().filter(n -> n.role() == r && n.type() == 6).map(Node::ability).sorted().collect(Collectors.toList()));
            }
            moved |= !after.equals(before);
        }
        assertTrue(moved);
    }

    @Test
    void theSlotsAndSegmentsMoveAStageAwayAtMostAndOnlyWithAStatNode() {
        List<Node> before = MadeUpTables.someNodes();
        byte[] table = MadeUpTables.crystal(before);
        for (int seed = 1; seed <= 40; seed++) {
            List<Node> after = MadeUpTables.nodes(apply(new CrystariumNodes(), table, CRYSTAL, on(seed, "nodes=1")));
            assertEquals(sorted(before.stream().map(n -> n.type() + ":" + n.value() + " role " + n.role()).collect(Collectors.toList())),
                    sorted(after.stream().map(n -> n.type() + ":" + n.value() + " role " + n.role()).collect(Collectors.toList())));
            for (int i = 0; i < before.size(); i++) {
                if (before.get(i).cost() == 0 || before.get(i).type() == 7) assertEquals(before.get(i), after.get(i));
            }
        }
    }

    @Test
    void theCostsStayWithinTheirRangeAndTheStartFree() {
        List<Node> before = MadeUpTables.someNodes();
        byte[] table = MadeUpTables.crystal(before);
        for (int seed = 1; seed <= 40; seed++) {
            List<Node> after = MadeUpTables.nodes(apply(new CrystariumCosts(), table, CRYSTAL, on(seed, "cp=1")));
            assertEquals(0, after.get(0).cost());
            for (int i = 1; i < before.size(); i++) {
                int was = before.get(i).cost();
                assertTrue(after.get(i).cost() >= was * 0.75 - 1 && after.get(i).cost() <= was * 1.25 + 1, was + " " + after.get(i).cost());
            }
        }
    }

    private static Map<String, byte[]> theEnemies() {
        Map<String, byte[]> records = new LinkedHashMap<>();
        for (int i = 0; i < 30; i++) records.put(String.format("m%03d", i), MadeUpTables.enemy(i, 500 + 100 * i));
        records.put("m900", MadeUpTables.enemy(900, 100)); // (a scripted target)
        byte[] boss = MadeUpTables.enemy(901, 90000); // (immune to Death and to every element)
        boss[0x13c] = 100;
        for (int at : new int[] {0x128, 0x12f, 0x12e}) boss[at] = 0x44;
        boss[0x12d] = 4;
        records.put("m901", boss);
        records.put("xx01", MadeUpTables.enemy(5, 4000)); // (no enemy)
        return records;
    }

    @Test
    void theEnemiesNumbersStayInRangeAndScriptedOnesStay() {
        byte[] table = MadeUpTables.enemies(theEnemies());
        for (int seed = 1; seed <= 20; seed++) {
            byte[] after = apply(new EnemyStats(), table, EnemyTable.PATH, on(seed, "enemyhp=3,enemystr=2,enemymag=1"));
            for (String name : new String[] {"m900", "xx01"}) {
                assertArrayEquals(MadeUpTables.record(table, name), MadeUpTables.record(after, name), name);
            }
            byte[] was = MadeUpTables.record(table, "m005"), now = MadeUpTables.record(after, "m005");
            assertTrue(Math.abs(word(now, 0x10) - word(was, 0x10)) <= word(was, 0x10) / 2 + 1);
            assertTrue(Math.abs(half(now, 0x10e) - half(was, 0x10e)) <= half(was, 0x10e) / 4 + 1);
            assertTrue(Math.abs(half(now, 0x10c) - half(was, 0x10c)) <= half(was, 0x10c) / 10 + 1);
        }
    }

    /** One stat's result doesn't depend on whether the others are on. */
    @Test
    void eachStatGivesTheSameWithOrWithoutTheOthers() {
        byte[] table = MadeUpTables.enemies(theEnemies());
        byte[] all = apply(new EnemyStats(), table, EnemyTable.PATH, on(9, "enemyhp=2,enemystr=2,enemymag=2"));
        byte[] one = apply(new EnemyStats(), table, EnemyTable.PATH, on(9, "enemymag=2"));
        assertEquals(half(MadeUpTables.record(all, "m007"), 0x10c), half(MadeUpTables.record(one, "m007"), 0x10c));
        assertEquals(word(MadeUpTables.record(table, "m007"), 0x10), word(MadeUpTables.record(one, "m007"), 0x10));
    }

    @Test
    void theElementsShuffleAnEnemysOwnAndRandomLeavesOneThatHurts() {
        byte[] table = MadeUpTables.enemies(theEnemies());
        for (int seed = 1; seed <= 40; seed++) {
            byte[] shuffled = apply(new ElementalResistances(), table, EnemyTable.PATH, on(seed, "elements=1"));
            byte[] drawn = apply(new ElementalResistances(), table, EnemyTable.PATH, on(seed, "elements=2"));
            for (int i = 0; i < 30; i++) {
                String name = String.format("m%03d", i);
                int[] was = elements(MadeUpTables.record(table, name));
                int[] now = elements(MadeUpTables.record(shuffled, name));
                if (Arrays.stream(was).allMatch(e -> e >= 4)) continue;
                Arrays.sort(was);
                Arrays.sort(now);
                assertArrayEquals(was, now);
                assertTrue(Arrays.stream(elements(MadeUpTables.record(drawn, name))).anyMatch(e -> e <= 3));
            }
            assertArrayEquals(MadeUpTables.record(table, "m901"), MadeUpTables.record(drawn, "m901"), "immune to all six stays");
        }
    }

    @Test
    void noEnemyIsImmuneToBothKindsOfAttackAndTheFlagsStay() {
        byte[] table = MadeUpTables.enemies(theEnemies());
        for (int seed = 1; seed <= 100; seed++) {
            for (String mode : new String[] {"physmag=1", "physmag=2"}) {
                byte[] after = apply(new PhysicalMagicResistances(), table, EnemyTable.PATH, on(seed, mode));
                for (int i = 0; i < 30; i++) {
                    String name = String.format("m%03d", i);
                    byte[] now = MadeUpTables.record(after, name);
                    int physical = now[0x100] >> 3 & 7, magic = now[0x128] & 15;
                    assertFalse(physical >= 4 && magic >= 4, name);
                    assertEquals(MadeUpTables.record(table, name)[0x100] & 0xc7, now[0x100] & 0xc7);
                }
            }
        }
    }

    @Test
    void aBossStaysImmuneToDeathAndNoOneBecomesSo() {
        byte[] table = MadeUpTables.enemies(theEnemies());
        for (int seed = 1; seed <= 200; seed++) {
            for (String mode : new String[] {"debuffs=1", "debuffs=2"}) {
                byte[] after = apply(new DebuffResistances(), table, EnemyTable.PATH, on(seed, mode));
                assertEquals(100, MadeUpTables.record(after, "m901")[0x13c]);
                assertEquals(MadeUpTables.record(table, "m901")[0x138], MadeUpTables.record(after, "m901")[0x138], "Provoke stays");
                for (int i = 0; i < 30; i++) {
                    assertTrue((MadeUpTables.record(after, String.format("m%03d", i))[0x13c] & 0xff) < 100, "seed " + seed);
                }
            }
        }
    }

    @Test
    void staggerAndChainStayWithinTheirBounds() {
        byte[] table = MadeUpTables.enemies(theEnemies());
        for (int seed = 1; seed <= 40; seed++) {
            byte[] after = apply(new StaggerChain(), table, EnemyTable.PATH, on(seed, "stagger=3"));
            for (int i = 0; i < 30; i++) {
                byte[] now = MadeUpTables.record(after, String.format("m%03d", i));
                assertTrue(half(now, 0x126) >= 101 && half(now, 0x126) <= 998);
                assertTrue(word(now, 0x24) >= 1 && word(now, 0x24) <= 99);
            }
        }
    }

    /** What the changes of one table came to with these choices, through the source as ModFiles asks it. */
    private static byte[] through(RandoChoices choices, String path, byte[] table) throws IOException {
        Randomizer randomizer = new Randomizer(() -> choices);
        List<byte[]> made = new ArrayList<>();
        Map<String, byte[]> entries = Map.of(path, table);
        Archives.ask(randomizer, entries, (p, change) -> made.add(change.make(() -> entries.get(p).clone())));
        return made.isEmpty() ? null : made.get(0);
    }

    @Test
    void theSameSeedAndChoicesGiveTheSameGameAndAnotherSeedAnother() throws IOException {
        byte[] table = MadeUpTables.enemies(theEnemies());
        String parts = "enemyhp=2,enemystr=2,enemymag=2,stagger=2,elements=2,physmag=2,debuffs=2";
        assertArrayEquals(through(on(7, parts), EnemyTable.PATH, table), through(on(7, parts), EnemyTable.PATH, table));
        assertFalse(Arrays.equals(through(on(7, parts), EnemyTable.PATH, table), through(on(8, parts), EnemyTable.PATH, table)));
        byte[] crystal = MadeUpTables.crystal(MadeUpTables.someNodes());
        String all = "stats=1,abilities=1,nodes=1,cp=2";
        assertArrayEquals(through(on(7, all), CRYSTAL, crystal), through(on(7, all), CRYSTAL, crystal));
        assertNotEquals(MadeUpTables.nodes(through(on(7, all), CRYSTAL, crystal)), MadeUpTables.nodes(crystal));
    }

    @Test
    void onlyTheTablesOfTheChosenPartsAreChanged() throws IOException {
        byte[] enemies = MadeUpTables.enemies(theEnemies()), crystal = MadeUpTables.crystal(MadeUpTables.someNodes());
        assertEquals(null, through(on(1, "cp=1"), EnemyTable.PATH, enemies));
        assertEquals(null, through(on(1, "enemyhp=1"), CRYSTAL, crystal));
        assertEquals(null, through(on(1, "enemyhp=1"), "db/resident/shop.wdb", enemies));
        assertFalse(new Randomizer(() -> on(1, "enemyhp=-1")).wanted());
        assertFalse(new Randomizer(() -> RandoChoices.parse("0 00000001 enemyhp=1")).wanted());
        assertEquals(null, through(on(1, "enemyhp=1"), EnemyTable.PATH, new byte[] {1, 2, 3}));
    }

    @Test
    void thePlayerIsWarnedOfTheSaves() {
        assertEquals("If you have begun a randomized game, don't go on in its saves without the Randomizer.", new Randomizer(() -> on(1, "cp=1")).withoutIt());
    }

    private static long word(byte[] b, int at) {
        return java.nio.ByteBuffer.wrap(b).getInt(at) & 0xffffffffL;
    }

    private static int half(byte[] b, int at) {
        return java.nio.ByteBuffer.wrap(b).getShort(at) & 0xffff;
    }

    private static int[] elements(byte[] enemy) {
        int[][] places = {{0x128, 4}, {0x12f, 0}, {0x12f, 4}, {0x12e, 0}, {0x12e, 4}, {0x12d, 0}};
        return Arrays.stream(places).mapToInt(p -> enemy[p[0]] >> p[1] & 15).toArray();
    }

    /** A made-up archive with these entries, for a source to be asked about. */
    private static final class Archives {
        interface Made {
            void change(String path, ChangeSource.Change change) throws IOException;
        }

        static void ask(ChangeSource source, Map<String, byte[]> entries, Made made) throws IOException {
            java.nio.file.Path data = java.nio.file.Files.createTempFile("archive", ".bin");
            try {
                io.whiterecomp.android.core.mods.MadeUpArchives.Archive archive = io.whiterecomp.android.core.mods.MadeUpArchives.archive(entries, 8);
                java.nio.file.Files.write(data, archive.data());
                List<Map.Entry<String, ChangeSource.Change>> claimed = new ArrayList<>();
                try (io.whiterecomp.android.core.archive.GameArchive read = io.whiterecomp.android.core.archive.GameArchive.open(archive.list(), data)) {
                    source.changes(new ChangeSource.Archive(ChangeSource.Archive.Kind.MAIN, "u", null), read, new ChangeSource.Changes() {
                        @Override
                        public void change(String path, ChangeSource.Change change) {
                            claimed.add(Map.entry(path, change));
                        }

                        @Override
                        public void point(String path, String at) {
                            throw new AssertionError(path);
                        }
                    });
                }
                for (Map.Entry<String, ChangeSource.Change> c : claimed) made.change(c.getKey(), c.getValue());
            } finally {
                java.nio.file.Files.delete(data);
            }
        }
    }
}
