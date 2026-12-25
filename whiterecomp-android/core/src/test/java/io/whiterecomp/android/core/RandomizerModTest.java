// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the Randomizer's choices, and that each change of them goes through the Backup first.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPart;
import io.whiterecomp.android.core.mods.rando.RandoPresets;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RandomizerModTest {
    private String record = "button_icons.off=1\n";
    private final List<String> backedUp = new ArrayList<>();
    private String refuses = "";

    private final Mods.Store store = new Mods.Store() {
        @Override
        public String read() {
            return record;
        }

        @Override
        public void write(String text) {
            record = text;
        }
    };

    private final RandomizerMod mod = new RandomizerMod(store, change -> {
        if (!refuses.isEmpty()) return refuses;
        backedUp.add(record);
        change.make();
        return "";
    });

    @Test
    void switchedOnForTheFirstTimeItHasASeedAndStandard() throws IOException {
        assertEquals("", mod.setOn(true));
        RandoChoices now = mod.choices();
        assertTrue(now.on());
        assertNotEquals(0, now.seed());
        assertTrue(now.seedText().matches("[0-9A-F]{8}"));
        assertEquals(1, now.strength(Randomizer.part("enemyhp")));
        assertEquals(-1, now.strength(Randomizer.part("nodes")));
        assertTrue(record.contains("button_icons.off=1"), "the other Mods' choices stay");

        mod.setOn(false);
        mod.setOn(true);
        assertEquals(now.seed(), mod.choices().seed(), "the seed stays until another is asked for");
    }

    @Test
    void aSeedTypedBeforeTheFirstSwitchingOnStaysAndStandardIsStillChosen() throws IOException {
        mod.setSeed(0xabcd);
        mod.setOn(true);
        assertEquals(0xabcd, mod.choices().seed());
        assertEquals(1, mod.choices().strength(Randomizer.part("enemyhp")));
    }

    @Test
    void everyChangeGoesThroughTheBackupAndWhatChangesNothingDoesNot() throws IOException {
        mod.setOn(true);
        mod.setOn(true);
        mod.setSeed(0x1234abcd);
        mod.setSeed(0x1234abcd);
        RandoPart hp = Randomizer.part("enemyhp");
        mod.setPart(hp, 1); // (as it is)
        mod.setPart(hp, 2);
        mod.setPart(hp, -1);
        mod.setOn(false);
        assertEquals(5, backedUp.size());
        assertEquals(-1, mod.choices().strength(hp));
        assertTrue(record.contains("enemyhp=-3"), "a part switched off keeps its strength: " + record);
    }

    /** Switched off together with the Sync: the Sync first, so that a cut between the two leaves the randomized saves here. */
    @Test
    void switchedOffAfterSomethingElseThatComesFirst() throws IOException {
        mod.setOn(true);
        List<Boolean> stillOn = new ArrayList<>();
        refuses = "no room";
        assertEquals("no room", mod.switchOffAfter(() -> stillOn.add(mod.on())));
        assertEquals(List.of(), stillOn, "without the Backup neither is done");
        assertTrue(mod.on());

        refuses = "";
        assertThrows(IOException.class, () -> mod.switchOffAfter(() -> {
            throw new IOException("the storage is full");
        }));
        assertTrue(mod.on(), "it stays on where the first can't be done");

        assertEquals("", mod.switchOffAfter(() -> stillOn.add(mod.on())));
        assertEquals(List.of(true), stillOn);
        assertFalse(mod.on());
    }

    @Test
    void whenTheBackupCantBeMadeNothingChanges() throws IOException {
        mod.setOn(true);
        String before = record;
        refuses = "no room";
        assertEquals("no room", mod.setOn(false));
        assertEquals("no room", mod.setSeed(5));
        assertEquals("no room", mod.setPart(Randomizer.part("cp"), 1));
        assertEquals(before, record);
    }

    @Test
    void theFirstTimeItIsStandardAndAReadyMadeChoiceGoesThroughTheBackupToo() throws IOException {
        mod.setOn(true);
        assertEquals("Standard", RandoPresets.of(mod.choices()));
        int before = backedUp.size();
        assertEquals("", mod.setPreset("Chaos"));
        assertEquals("Chaos", RandoPresets.of(mod.choices()));
        assertEquals(before + 1, backedUp.size());
        mod.setPreset("Chaos");
        mod.setPreset("Custom");
        assertEquals(before + 1, backedUp.size());
        mod.setPart(Randomizer.part("music"), -1);
        assertEquals("Custom", RandoPresets.of(mod.choices()));
        refuses = "no";
        assertEquals("no", mod.setPreset("Light"));
        assertEquals("Custom", RandoPresets.of(mod.choices()));
    }

    @Test
    void aPartChangedBeforeTheFirstSwitchingOnLeavesTheOthersAtStandardAsThePageShowsThem() throws IOException {
        assertEquals("Standard", RandoPresets.of(mod.shown()));
        assertEquals("", record.contains("randomizer=") ? record : "", "to look writes nothing");
        mod.setPart(Randomizer.part("music"), -1);
        assertEquals(-1, mod.choices().strength(Randomizer.part("music")));
        assertEquals(1, mod.choices().strength(Randomizer.part("enemyhp")));
        assertFalse(mod.choices().on());
        mod.setOn(true);
        assertEquals(-1, mod.choices().strength(Randomizer.part("music")), "the choice stays at switching on");
    }

    private RandomizerMod later(int newest, java.util.function.IntPredicate has) {
        return new RandomizerMod(store, change -> {
            backedUp.add(record);
            change.make();
            return "";
        }, newest, has);
    }

    /** A made-up second version: an App that has newer rules and still has the old ones. */
    @Test
    void aRunKeepsItsRulesUntilItEnds() throws IOException {
        mod.setOn(true);
        assertEquals(2, mod.choices().rules());
        RandomizerMod newer = later(3, v -> v == 2 || v == 3);
        assertFalse(newer.runsByUnknownRules());
        newer.setPart(Randomizer.part("cp"), 1);
        assertEquals(2, newer.choices().rules(), "a part changed is the same run");
        newer.setSeed(77);
        assertEquals(3, newer.choices().rules(), "another seed is another run");
        newer.setOn(false);
        assertFalse(record.contains("randomizer.rules"), record);
        newer.setOn(true);
        assertEquals(3, newer.choices().rules());
    }

    @Test
    void anAppWithoutARunsRulesSaysSoAndLeavesItToThePlayer() throws IOException {
        mod.setOn(true);
        String before = record;
        RandomizerMod newest = later(3, v -> v == 3);
        assertTrue(newest.runsByUnknownRules());
        newest.setPart(Randomizer.part("cp"), 1);
        assertEquals(2, newest.choices().rules(), "nothing moves the run to other rules by itself");
        assertTrue(newest.runsByUnknownRules());
        int backups = backedUp.size();
        assertEquals("", newest.startOver());
        assertEquals(3, newest.choices().rules());
        assertEquals(backups + 1, backedUp.size(), "starting over is backed up first");
        assertFalse(newest.runsByUnknownRules());
        assertTrue(before.contains("randomizer.rules=2"), before);
    }

    @Test
    void aRunBegunBeforeRulesWereNotedGoesByTheFirst() throws IOException {
        record = "randomizer=1 00000005 cp=1\n";
        assertEquals(2, mod.choices().rules());
        assertTrue(later(3, v -> v == 3).runsByUnknownRules());
    }

    @Test
    void aSeedIsReadAsItIsTypedOrPasted() {
        assertEquals(0x1234abcd, RandoChoices.seed(" #1234abcd "));
        assertEquals(0xABCD, RandoChoices.seed("0x0000ABCD"));
        assertEquals(0xffffffff, RandoChoices.seed("FFFFFFFF"));
        for (String no : new String[] {"", "0", "123456789", "12g4", "-1", "1 2"}) assertEquals(0, RandoChoices.seed(no), no);
        for (int i = 0; i < 50; i++) assertNotEquals(0, RandoChoices.newSeed());
    }

    @Test
    void theChoicesReadBackAsWritten() {
        RandoChoices choices = RandoChoices.parse("1 0000ABCD stats=1,cp=-2,enemyhp=3");
        assertEquals("1 0000ABCD stats=1,cp=-2,enemyhp=3", choices.text());
        assertEquals(2, choices.strength(Randomizer.part("enemyhp")));
        assertEquals(-1, choices.strength(Randomizer.part("cp")));
        assertEquals("0 00000000", RandoChoices.parse(null).text());
        assertEquals("0 00000000", RandoChoices.parse("garbage").text());
    }

    @Test
    void anUnreadableRecordCountsAsOn() {
        assertTrue(RandomizerMod.isOn(new Mods.Store() {
            @Override
            public String read() throws IOException {
                throw new IOException("gone");
            }

            @Override
            public void write(String text) {}
        }));
    }
}
