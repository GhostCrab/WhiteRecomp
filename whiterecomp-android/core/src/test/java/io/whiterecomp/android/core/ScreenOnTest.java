// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the screen while a Build and the shaders run.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ScreenOnTest {
    @Test
    void onWhileTheBuildOrWhatBelongsToItWorks() {
        assertTrue(ScreenOn.stays(true, false, false, false, false));
        assertTrue(ScreenOn.stays(false, true, false, false, false));
        assertTrue(ScreenOn.stays(false, false, false, true, false));
    }

    @Test
    void notWithNothingAtWorkNorWhileItWaitsForACharger() {
        assertFalse(ScreenOn.stays(false, false, false, false, false));
        assertFalse(ScreenOn.stays(false, true, true, false, false));
        assertFalse(ScreenOn.stays(false, false, false, true, true));
        assertFalse(ScreenOn.stays(false, false, true, false, true)); // (what an earlier run left says nothing)
    }
}
