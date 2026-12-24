// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): what the Dock does with a controller's buttons and with touches, and what it asks of the
// running game.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ButtonPress.Key;
import io.whiterecomp.android.core.Dock.Item;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class DockTest {
    private static final int UP = 19, DOWN = 20, A = 96, B = 97, L1 = 102, START = 108, SELECT = 109, BACK = 4, VOLUME_UP = 24;

    private final List<String> asked = new ArrayList<>();
    private boolean held;
    private boolean takesOptions; // (false: a game Built without the hook for it)
    private Companion.DockEntry companion = Companion.DockEntry.NONE;
    private final Dock dock = new Dock(new Dock.Game() {
        @Override
        public boolean held() {
            return held;
        }

        @Override
        public void holdGame(boolean on) {
            held = on;
            asked.add(on ? "hold" : "go on");
        }

        @Override
        public boolean takesOptions() {
            return takesOptions;
        }

        @Override
        public void showMenu(boolean byController) {
            asked.add(byController ? "menu, controller" : "menu, touch");
        }

        @Override
        public Companion.DockEntry companionEntry() {
            return companion;
        }

        @Override
        public void showCompanion(boolean show) {
            asked.add(show ? "show the Companion" : "hide the Companion");
            companion = show ? Companion.DockEntry.HIDE : Companion.DockEntry.SHOW;
        }

        @Override
        public void quit() {
            asked.add("quit");
        }

        @Override
        public void takeInput(boolean axesHeld) {
            asked.add(axesHeld ? "input, axes held" : "input");
        }
    });

    private boolean down(int code) {
        return dock.key(new Key(code, 0, true, true, false, false));
    }

    private boolean repeat(int code) {
        return dock.key(new Key(code, 0, true, true, true, false));
    }

    private boolean up(int code) {
        return dock.key(new Key(code, 0, true, false, false, false));
    }

    private void press(int... codes) {
        for (int code : codes) {
            assertTrue(down(code));
            assertTrue(up(code));
        }
    }

    /** The drawer is off the screen. */
    private void gone() {
        assertFalse(dock.isOpen());
        dock.gone();
    }

    @Test
    void aControllerOpensItOnPause() {
        dock.open(false, false);
        assertEquals(List.of(Item.PAUSE, Item.OPTIONS, Item.QUIT), dock.items());
        assertEquals(Item.PAUSE, dock.focus());
        press(DOWN);
        assertEquals(Item.OPTIONS, dock.focus());
        press(DOWN, DOWN);
        assertEquals(Item.QUIT, dock.focus());
        press(UP, UP, UP);
        assertEquals(Item.PAUSE, dock.focus());
        assertEquals(List.of(), asked);
    }

    @Test
    void aGameThatTakesOptionsHasTheMetricsRightAfterPause() {
        takesOptions = true;
        dock.open(false, false);
        assertEquals(List.of(Item.PAUSE, Item.METRICS, Item.OPTIONS, Item.QUIT), dock.items());
        assertEquals("Metrics", dock.label(Item.METRICS));
        press(DOWN, A);
        assertEquals(Item.METRICS, dock.page());
        assertEquals(List.of(), dock.items());
        dock.leaveOptions(true);
        assertNull(dock.page());
        assertEquals(Item.METRICS, dock.focus());
        press(DOWN, A);
        assertEquals(Item.OPTIONS, dock.page());
        assertEquals(List.of(), asked);
    }

    @Test
    void withASecondScreenTheCompanionIsHiddenAndShownBetweenMetricsAndOptions() {
        takesOptions = true;
        companion = Companion.DockEntry.HIDE;
        dock.open(false, false);
        assertEquals(List.of(Item.PAUSE, Item.METRICS, Item.SECOND_SCREEN, Item.OPTIONS, Item.QUIT), dock.items());
        assertEquals("Hide second screen", dock.label(Item.SECOND_SCREEN));
        press(DOWN, DOWN, A);
        assertEquals("Show second screen", dock.label(Item.SECOND_SCREEN));
        assertEquals(Item.SECOND_SCREEN, dock.focus());
        assertTrue(dock.isOpen(), "the Dock stays, so the change is seen");
        dock.press(Item.SECOND_SCREEN);
        assertEquals(List.of("hide the Companion", "show the Companion"), asked);
    }

    @Test
    void withoutASecondScreenOrWithTheOptionOffItHasNoSuchItem() {
        takesOptions = true;
        dock.open(false, false);
        assertFalse(dock.items().contains(Item.SECOND_SCREEN));
        dock.press(Item.SECOND_SCREEN);
        assertEquals(List.of(), asked);
    }

    @Test
    void aPressOnItAfterItsScreenWentDoesNothing() {
        companion = Companion.DockEntry.HIDE;
        dock.open(false, false);
        press(DOWN);
        companion = Companion.DockEntry.NONE;
        press(A);
        assertEquals(List.of(), asked);
    }

    @Test
    void aGameWithoutOptionsHasTheCompanionBeforeOptionsToo() {
        companion = Companion.DockEntry.SHOW;
        dock.open(false, false);
        assertEquals(List.of(Item.PAUSE, Item.SECOND_SCREEN, Item.OPTIONS, Item.QUIT), dock.items());
    }

    @Test
    void aFingerOpensItWithNothingChosenAndTheFirstPressOnlyShowsTheFocus() {
        dock.open(true, false);
        assertNull(dock.focus());
        press(A);
        assertEquals(Item.PAUSE, dock.focus());
        assertEquals(List.of(), asked);
    }

    @Test
    void pauseHoldsTheGameAndTheDockStays() {
        dock.open(false, false);
        assertEquals("Pause", dock.label(Item.PAUSE));
        press(A);
        assertEquals("Resume", dock.label(Item.PAUSE));
        assertEquals(List.of("hold"), asked);
        assertTrue(dock.isOpen());
        press(A);
        assertEquals("Pause", dock.label(Item.PAUSE));
        assertEquals(List.of("hold", "go on"), asked);
    }

    @Test
    void aPausedGameGoesOnAsTheDockCloses() {
        dock.open(false, false);
        press(A, B);
        gone();
        assertEquals(List.of("hold", "go on", "input"), asked);
        dock.open(false, false);
        assertEquals("Pause", dock.label(Item.PAUSE));
    }

    @Test
    void bStartSelectAndAndroidsBackCloseIt() {
        for (int code : new int[] {B, START, SELECT, BACK}) {
            asked.clear();
            dock.open(false, false);
            down(code);
            assertTrue(dock.isOpen()); // (as it is let go: the game must not get the release of a press it never saw)
            up(code);
            gone();
            assertEquals(List.of("input"), asked);
        }
    }

    @Test
    void theMenuOpensOnceTheDockIsGone() {
        dock.open(false, false);
        press(DOWN, A);
        assertFalse(dock.isOpen());
        assertEquals(List.of(), asked);
        dock.gone();
        assertEquals(List.of("input", "menu, controller"), asked);
        asked.clear();
        dock.open(true, false);
        dock.press(Item.OPTIONS);
        dock.gone();
        assertEquals(List.of("input", "menu, touch"), asked);
    }

    @Test
    void theMenuOfAPausedGameHasTheGameGoOn() {
        dock.open(false, false);
        press(A, DOWN, A);
        gone();
        assertEquals(List.of("hold", "go on", "input", "menu, controller"), asked);
    }

    @Test
    void quitAsksFirstOnCancel() {
        dock.open(false, false);
        press(DOWN, DOWN, A);
        assertTrue(dock.asksToQuit());
        assertEquals(List.of(Item.STAY, Item.QUIT_NOW), dock.items());
        assertEquals(Item.STAY, dock.focus());
        press(A);
        assertFalse(dock.asksToQuit());
        assertEquals(Item.QUIT, dock.focus());
        press(A, DOWN, A);
        assertEquals(List.of("quit"), asked);
    }

    @Test
    void bLeavesTheQuestionAndNotTheDock() {
        dock.open(false, false);
        press(DOWN, DOWN, A, B);
        assertTrue(dock.isOpen());
        assertFalse(dock.asksToQuit());
        assertEquals(List.of(), asked);
    }

    @Test
    void nothingCountsOnceTheGameIsQuit() {
        dock.open(false, false);
        press(DOWN, DOWN, A, DOWN, A);
        assertTrue(dock.isQuitting());
        assertEquals(List.of(), dock.items());
        press(A, B, UP);
        dock.close();
        assertTrue(dock.isOpen()); // (it stays until the game is gone)
        assertEquals(List.of("quit"), asked);
    }

    @Test
    void theQuestionIsForgottenAsTheDockCloses() {
        dock.open(true, false);
        dock.press(Item.QUIT);
        dock.close(); // (a touch beside it)
        gone();
        dock.open(false, false);
        assertFalse(dock.asksToQuit());
        assertEquals(Item.PAUSE, dock.focus());
    }

    // ---- the options in the Dock

    private static final int LEFT = 21, C = 98;

    private Dock.Step step(int code, boolean down, boolean repeat) {
        return dock.optionsKey(new Key(code, 0, true, down, repeat, false));
    }

    private Dock.Step stepOf(int code) {
        assertEquals(Dock.Step.NONE, step(code, true, false)); // (as it is let go)
        return step(code, false, false);
    }

    private void openOptions() {
        takesOptions = true;
        dock.open(false, false);
        press(DOWN, DOWN, A);
        assertTrue(dock.showsOptions());
    }

    @Test
    void optionsOpenInTheDockAndThePausedGameStaysPaused() {
        takesOptions = true;
        dock.open(false, false);
        press(A, DOWN, DOWN, A);
        assertTrue(dock.isOpen());
        assertTrue(dock.showsOptions());
        assertEquals(List.of(), dock.items());
        dock.leaveOptions(true);
        assertFalse(dock.showsOptions());
        assertEquals(Item.OPTIONS, dock.focus());
        assertEquals("Resume", dock.label(Item.PAUSE));
        assertEquals(List.of("hold"), asked);
        press(B);
        gone();
        assertEquals(List.of("hold", "go on", "input"), asked);
    }

    @Test
    void theCompanionsOptionsGoesToTheOptionsFromAnywhereInTheDock() {
        takesOptions = true;
        dock.open(true, false);
        dock.press(Item.METRICS);
        dock.toOptions();
        assertEquals(Item.OPTIONS, dock.page());
        dock.leaveOptions(false);
        dock.press(Item.QUIT);
        dock.toOptions();
        assertFalse(dock.asksToQuit());
        assertEquals(Item.OPTIONS, dock.page());
    }

    @Test
    void closedFromTheOptionsTheDockOpensOnItsActionsAgain() {
        openOptions();
        dock.close(); // (a touch beside it)
        gone();
        assertEquals(List.of("input"), asked);
        dock.open(true, false);
        assertFalse(dock.showsOptions());
        dock.press(Item.OPTIONS);
        dock.leaveOptions(false);
        assertNull(dock.focus()); // (by touch)
    }

    @Test
    void whatTheButtonsDoOnTheOptionsPage() {
        openOptions();
        assertEquals(Dock.Step.PRESS, stepOf(A));
        assertEquals(Dock.Step.BACK, stepOf(B));
        assertEquals(Dock.Step.BACK, stepOf(BACK));
        assertEquals(Dock.Step.CLOSE, stepOf(START));
        assertEquals(Dock.Step.CLOSE, stepOf(SELECT));
        assertEquals(Dock.Step.NONE, stepOf(L1));
        assertEquals(Dock.Step.NONE, stepOf(C));
        assertEquals(Dock.Step.MOVE, step(DOWN, true, false));
        assertEquals(Dock.Step.MOVE, step(DOWN, true, true));
        assertEquals(Dock.Step.NONE, step(DOWN, false, false));
        assertEquals(Dock.Step.MOVE, step(LEFT, true, false));
        assertEquals(Dock.Step.ANDROIDS, dock.optionsKey(new Key(VOLUME_UP, 115, false, true, false, false)));
        assertEquals(Dock.Step.NONE, dock.optionsKey(new Key(A, 0, true, false, false, true)));
    }

    @Test
    void whatIsHeldAsTheOptionsOpenDoesNothingThere() {
        takesOptions = true;
        dock.open(true, false);
        repeat(B); // (since before the Dock)
        dock.press(Item.OPTIONS);
        assertEquals(Dock.Step.NONE, step(B, true, true));
        assertEquals(Dock.Step.NONE, step(B, false, false));
        assertEquals(Dock.Step.NONE, step(DOWN, true, true));
    }

    @Test
    void anAxisHeldAsTheOptionsOpenMovesNothingUntilItWasLetGo() {
        takesOptions = true;
        dock.open(false, false);
        dock.axes(0, 1, 0, 0, 0);
        press(A);
        assertTrue(dock.showsOptions());
        assertTrue(dock.optionsAxes(0, 1, 0, 0, 0));
        assertFalse(dock.optionsAxes(0, 0, 0, 0, 0));
        assertFalse(dock.optionsAxes(0, 1, 0, 0, 0)); // (Android's from here on)
        dock.leaveOptions(true);
        dock.axes(0, 1, 0, 0, 0); // (still held: back in the Dock it moves nothing)
        assertEquals(Item.METRICS, dock.focus());
        dock.close();
        gone();
        assertEquals(List.of("input, axes held"), asked);
    }

    // ---- what is held

    @Test
    void aButtonHeldAsItOpensPressesNothing() {
        dock.open(false, false);
        assertTrue(repeat(A));
        assertTrue(up(A));
        assertTrue(up(SELECT));
        assertTrue(repeat(DOWN));
        assertTrue(up(DOWN));
        assertEquals(Item.PAUSE, dock.focus());
        assertTrue(dock.isOpen());
        assertEquals(List.of(), asked);
    }

    @Test
    void aDPadHeldHereGoesOnMoving() {
        dock.open(false, false);
        down(DOWN);
        repeat(DOWN);
        assertEquals(Item.QUIT, dock.focus());
    }

    @Test
    void aReleaseThatAndroidMadeUpPressesNothing() {
        dock.open(false, false);
        down(A);
        assertTrue(dock.key(new Key(A, 0, true, false, false, true)));
        assertEquals(List.of(), asked);
    }

    @Test
    void whatIsPressedWhileItSlidesOutIsNobodys() {
        dock.open(false, false);
        down(A);
        press(B);
        assertFalse(dock.isOpen());
        assertTrue(up(A));
        assertTrue(down(A));
        dock.press(Item.QUIT);
        dock.gone();
        assertEquals(List.of("input"), asked);
    }

    @Test
    void whatIsPressedAsItClosesIsForgotten() {
        dock.open(false, false);
        down(A);
        dock.close();
        gone();
        dock.open(false, false);
        assertTrue(up(A));
        assertEquals(List.of("input"), asked);
    }

    // ---- axes

    @Test
    void aDPadThatIsAnAxisMovesOnceAPush() {
        dock.open(false, false);
        dock.axes(0, 1, 0, 0, 0);
        dock.axes(0, 1, 0, 0, 0);
        assertEquals(Item.OPTIONS, dock.focus());
        dock.axes(0, 0, 0, 0, 0);
        dock.axes(0, 1, 0, 0, 0);
        assertEquals(Item.QUIT, dock.focus());
    }

    @Test
    void soDoesTheLeftStick() {
        dock.open(false, false);
        dock.axes(0, 0, 0.1f, 0, 0);
        dock.axes(0, 0, 0.9f, 0, 0);
        dock.axes(0, 0, 0.5f, 0, 0); // (not back in the middle yet)
        dock.axes(0, 0, 0.9f, 0, 0);
        assertEquals(Item.OPTIONS, dock.focus());
    }

    @Test
    void anAxisHeldAsItOpensMovesNothingUntilItWasLetGo() {
        dock.open(false, true);
        dock.axes(0, 1, 0, 0, 0);
        assertEquals(Item.PAUSE, dock.focus());
        dock.axes(0, 0, 0, 0, 0);
        dock.axes(0, 1, 0, 0, 0);
        assertEquals(Item.OPTIONS, dock.focus());
    }

    @Test
    void aStickHeldAsItOpensMovesNothingEither() { // (the game runs on with it: nobody knows before its first event)
        dock.open(false, false);
        dock.axes(0, 0, 0.9f, 0, 0);
        assertEquals(Item.PAUSE, dock.focus());
    }

    @Test
    void theGameLearnsOfAxesHeldAsItGetsItsInputBack() {
        dock.open(false, true); // (no event since)
        dock.close();
        gone();
        dock.open(false, true);
        dock.axes(0, 0, 0, 0, 0);
        dock.close();
        gone();
        dock.open(false, false);
        dock.close();
        dock.axes(0, 0, 0, 0.9f, 0); // (a trigger, while it slides out)
        gone();
        dock.open(false, false);
        dock.axes(0, 0, 0.9f, 0, 0); // (a stick may go on at once: it only moves the character)
        dock.close();
        gone();
        assertEquals(List.of("input, axes held", "input", "input, axes held", "input"), asked);
    }

    // ---- the rest

    @Test
    void otherButtonsDoNothingAndGoNoFurther() {
        dock.open(false, false);
        press(L1);
        assertEquals(List.of(), asked);
        assertTrue(dock.isOpen());
    }

    @Test
    void androidsOwnKeysStayAndroids() {
        dock.open(false, false);
        assertFalse(dock.key(new Key(VOLUME_UP, 115, false, true, false, false)));
    }

    @Test
    void androidsBackWithoutAControllerClosesIt() {
        dock.open(true, false);
        dock.key(new Key(BACK, 0, false, true, false, false));
        dock.key(new Key(BACK, 0, false, false, false, false));
        gone();
        assertEquals(List.of("input"), asked);
    }

    @Test
    void openedTwiceItIsOpenOnce() {
        dock.open(false, false);
        press(DOWN);
        dock.open(true, false);
        assertEquals(Item.OPTIONS, dock.focus());
    }
}
