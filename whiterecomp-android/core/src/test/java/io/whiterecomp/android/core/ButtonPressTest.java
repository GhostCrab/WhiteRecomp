// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): which button a Player chose, from the presses and releases Android reports.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ButtonPress.Key;
import org.junit.jupiter.api.Test;

class ButtonPressTest {
    // Android's key codes, and the kernel's scan codes
    private static final int[] A = {96, 304};
    private static final int[] B = {97, 305};
    private static final int[] VOLUME_UP = {24, 115};
    private static final int[] BACK = {4, 158};

    private final ButtonPress press = new ButtonPress();

    private ButtonPress.Result down(int[] key) {
        return press.key(new Key(key[0], key[1], true, true, false, false));
    }

    private ButtonPress.Result up(int[] key) {
        return press.key(new Key(key[0], key[1], true, false, false, false));
    }

    private static void nothing(boolean taken, ButtonPress.Result result) {
        assertEquals(taken, result.taken());
        assertNull(result.chosen());
    }

    @Test
    void aButtonIsChosenAsItIsLetGo() {
        press.start();
        nothing(true, down(A));
        ButtonPress.Result result = up(A);
        assertTrue(result.taken());
        assertEquals("A", result.chosen().label());
        nothing(false, down(A)); // (it asks no more: the page's own again)
    }

    @Test
    void nothingIsTakenBeforeItAsks() {
        nothing(false, down(A));
        nothing(false, up(A));
        nothing(false, press.axes(0, -1, 0, 0));
    }

    @Test
    void aSecondButtonStillHeldIsKeptFromThePageUntilItIsLetGo() {
        press.start();
        down(A);
        nothing(true, down(B));
        assertEquals("A", up(A).chosen().label());
        nothing(true, press.key(new Key(97, 305, true, true, true, false))); // (its repeats too)
        nothing(true, up(B));
        nothing(false, down(B));
        nothing(false, up(B));
    }

    @Test
    void aButtonHeldAsTheAskingIsLeftIsKeptFromThePage() {
        press.start();
        down(B);
        press.stop();
        nothing(true, up(B));
        nothing(false, up(B));
    }

    @Test
    void aButtonHeldSinceBeforeIsNotChosen() {
        press.start();
        nothing(true, press.key(new Key(96, 304, true, true, true, false)));
        nothing(true, up(A));
        down(B);
        assertEquals("B", up(B).chosen().label());
    }

    @Test
    void aPressThatAndroidCancelsIsNoChoice() {
        press.start();
        down(A);
        nothing(true, press.key(new Key(96, 304, true, false, false, true)));
        down(B);
        assertEquals("B", up(B).chosen().label());
    }

    @Test
    void aThumbThatRollsOnTheDpadChoosesTheFirstOnceAllIsLetGo() {
        press.start();
        nothing(true, press.axes(0, -1, 0, 0));
        nothing(true, press.axes(-1, 0, 0, 0));
        assertEquals("D-pad up", press.axes(0, 0, 0, 0).chosen().label());
    }

    @Test
    void anAxisHeldAsTheAskingIsLeftIsKeptFromThePage() {
        press.start();
        press.axes(0, -1, 0, 0);
        press.stop();
        nothing(true, press.axes(0, -1, 0, 0));
        nothing(true, press.axes(0, 0, 0, 0));
        nothing(false, press.axes(0, -1, 0, 0));
    }

    @Test
    void aTriggerThatIsAKeyAndAnAxisIsChosenOnce() {
        press.start();
        press.axes(0, 0, 1, 0);
        nothing(true, press.key(new Key(104, 312, true, true, false, false)));
        assertEquals("L2", press.key(new Key(104, 312, true, false, false, false)).chosen().label());
        nothing(true, press.axes(0, 0, 0, 0));
    }

    @Test
    void androidsOwnKeysAreNeverTaken() {
        press.start();
        nothing(false, down(VOLUME_UP));
        nothing(false, press.key(new Key(BACK[0], BACK[1], false, true, false, false))); // (the way out)
        nothing(true, down(BACK)); // (a controller's: its Select)
        assertEquals("Select", up(BACK).chosen().label());
    }

    @Test
    void aKeyWithNoNumberIsTakenAndNoChoice() {
        press.start();
        nothing(true, down(new int[] {0, 0}));
        nothing(true, up(new int[] {0, 0}));
        assertFalse(new ButtonPress().key(new Key(0, 0, true, true, false, false)).taken());
    }
}
