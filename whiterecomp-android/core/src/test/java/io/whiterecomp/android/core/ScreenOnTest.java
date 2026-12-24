// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the screen while a Build and the shaders run.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ScreenOnTest {
    @Test
    void onWhileTheBuildOrWhatBelongsToItWorks() {
        assertTrue(ScreenOn.stays(true, false, false, false, null));
        assertTrue(ScreenOn.stays(false, true, false, false, null));
        assertTrue(ScreenOn.stays(false, false, false, true, null)); // (before it has anything to say)
        assertTrue(ScreenOn.stays(false, false, false, true, ShaderPreparation.Stage.COMPILING));
    }

    @Test
    void notWithNothingAtWorkNorWhileItWaits() {
        assertFalse(ScreenOn.stays(false, false, false, false, null));
        assertFalse(ScreenOn.stays(false, true, true, false, null));
        assertFalse(ScreenOn.stays(false, false, false, true, ShaderPreparation.Stage.PAUSED));
        assertFalse(ScreenOn.stays(false, false, false, true, ShaderPreparation.Stage.WAITING)); // (for the Player to come back)
        assertFalse(ScreenOn.stays(false, false, false, false, ShaderPreparation.Stage.COMPILING)); // (what an earlier run left says nothing)
    }
}
