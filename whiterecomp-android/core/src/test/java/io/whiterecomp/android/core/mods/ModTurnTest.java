// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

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
        assertNotNull(ModTurn.whyNot(new ModTurn.Busy(false, false, false, false, false, true)));
    }
}
