// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collections;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class ModTurnTest {
    @Test
    void nothingIsMadeBesideAGameABuildAPreparingAnUpdateOrAMoveOfTheGame() {
        assertNull(ModTurn.whyNot(new ModTurn.Busy(false, false, false, false, false, false)));
        assertEquals("the game is running", ModTurn.whyNot(new ModTurn.Busy(true, false, false, false, false, false)));
        assertNotNull(ModTurn.whyNot(new ModTurn.Busy(false, true, false, false, false, false)));
        assertNotNull(ModTurn.whyNot(new ModTurn.Busy(false, false, true, false, false, false)));
        assertNotNull(ModTurn.whyNot(new ModTurn.Busy(false, false, false, true, false, false)));
        assertNotNull(ModTurn.whyNot(new ModTurn.Busy(false, false, false, false, true, false)));
        assertEquals("a mod is being added", ModTurn.whyNot(new ModTurn.Busy(false, false, false, false, false, true)));
    }

    @Test
    void cutscenesFromAPcAreNotTakenBesideAnything() {
        assertNull(ModTurn.whyNotReceive(EnumSet.noneOf(ModTurn.Work.class)));
        for (ModTurn.Work other : ModTurn.Work.values()) assertNotNull(ModTurn.whyNotReceive(EnumSet.of(other)), "beside " + other);
        assertEquals("The handheld can\u2019t take cutscenes now: a Build is running. Try again after that.", ModTurn.whyNotReceive(EnumSet.of(ModTurn.Work.BUILD)));
    }

    @Test
    void anImportAndEachOtherWorkShutEachOtherOut() {
        assertFalse(ModTurn.waits(ModTurn.Work.IMPORT, EnumSet.noneOf(ModTurn.Work.class)));
        assertNull(ModTurn.whyNotImport(EnumSet.noneOf(ModTurn.Work.class)));
        for (ModTurn.Work other : ModTurn.Work.values()) {
            assertTrue(ModTurn.waits(ModTurn.Work.IMPORT, EnumSet.of(other)), "an import beside " + other);
            assertNotNull(ModTurn.whyNotImport(EnumSet.of(other)), "a sentence for " + other);
            assertTrue(ModTurn.waits(other, EnumSet.of(ModTurn.Work.IMPORT)), other + " beside an import");
            if (other != ModTurn.Work.IMPORT) assertFalse(ModTurn.waits(other, Collections.singleton(other)), "nothing of it without an import: " + other);
        }
    }
}
