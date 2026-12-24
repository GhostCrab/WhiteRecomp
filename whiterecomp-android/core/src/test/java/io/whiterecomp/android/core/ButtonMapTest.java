// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the buttons' operations read from, and written to, an in-memory ff13.cfg.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ButtonMap.Answer;
import io.whiterecomp.android.core.ButtonMap.Button;
import io.whiterecomp.android.core.ButtonMap.Row;
import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ButtonMapTest {
    // Android's key codes (KeyEvent.KEYCODE_...)
    private static final Button A = Button.ofKey(96, 304);
    private static final Button X = Button.ofKey(99, 307);
    private static final Button Y = Button.ofKey(100, 308);
    private static final Button C = Button.ofKey(98, 306); // (the Nova's two extra ones)
    private static final Button Z = Button.ofKey(101, 309);

    private final FakeConfig file = new FakeConfig(null);
    private final ButtonMap map = new ButtonMap();

    private Row row(String operation) throws IOException {
        return map.read(file).stream().filter(r -> r.operation().label().equals(operation)).findFirst()
                .orElseThrow(() -> new AssertionError("no operation " + operation));
    }

    /** The button that operation has, by its name; "None" for none. */
    private String on(String operation) throws IOException {
        return row(operation).value();
    }

    private Answer give(String operation, Button button) throws IOException {
        return map.give(file, row(operation).operation(), button);
    }

    private Answer reset(String operation) throws IOException {
        return map.reset(file, row(operation).operation());
    }

    /** No button may ever have two operations. */
    private void eachButtonHasOneOperation() throws IOException {
        List<Button> given = map.read(file).stream().map(Row::button).filter(b -> b != null).collect(Collectors.toList());
        Set<Button> once = new HashSet<>(given);
        assertEquals(once.size(), given.size(), "a button with two operations: " + given);
    }

    // ---- what is there

    @Test
    void withNothingInTheFileTheGamesOwnOperationsHaveTheirUsualButtonsAndTheOthersNone() throws IOException {
        List<Row> rows = map.read(file);
        assertEquals(25, rows.size());
        assertEquals(16, rows.stream().filter(r -> r.button() != null).count());
        assertTrue(rows.stream().noneMatch(Row::changed));
        assertEquals("A", on("Accept"));
        assertEquals("None", on("Turbo accept"));
        assertEquals("None", on("Game speed on and off"));
        eachButtonHasOneOperation();
    }

    @Test
    void theMetricsDisplayHasAnOperationInAGroupOfTheAppsOwnWithNoButtonAtFirst() throws IOException {
        ButtonMap.Operation metrics = row("Metrics on screen").operation();
        assertEquals("The app", metrics.group().label);
        assertEquals("None", on("Metrics on screen"));
        assertEquals(1, map.read(file).stream().filter(r -> r.operation().group() == metrics.group()).count());
    }

    // ---- giving a button

    @Test
    void theMetricsDisplaysStepGoesOnAnyButtonAndTurnsNothingElseOn() throws IOException {
        assertEquals(Answer.DONE, give("Metrics on screen", Z));
        assertEquals("WHITERECOMP_BUTTONS=metrics=k101\n", file.text);
        assertEquals(Answer.DONE, give("Metrics on screen", Y)); // (a usual one: Main menu gets the other)
        assertEquals("Extra button 101", on("Main menu"));
        assertEquals("WHITERECOMP_BUTTONS=y=k101,metrics=y\n", file.text);
        eachButtonHasOneOperation();
    }

    @Test
    void anExtraButtonIsGivenToAnOperationThatHadNone() throws IOException {
        assertEquals(Answer.DONE, give("Turbo accept", C));
        assertEquals("Extra button 98", on("Turbo accept"));
        assertTrue(row("Turbo accept").changed());
        assertEquals("A", on("Accept"));
        assertEquals("WHITERECOMP_BUTTONS=turbo_a=k98\n", file.text);
    }

    @Test
    void aButtonInUseSwapsTheTwoOperations() throws IOException {
        give("Accept", Button.ofKey(97, 305));
        assertEquals("B", on("Accept"));
        assertEquals("A", on("Cancel"));
        assertEquals("WHITERECOMP_BUTTONS=a=b,b=a\n", file.text);
        eachButtonHasOneOperation();
    }

    @Test
    void theOperationThatLosesItsButtonToOneThatHadNoneHasNoneThen() throws IOException {
        assertEquals(Answer.DONE, give("Turbo accept", X));
        assertEquals("None", on("Map"));
        assertEquals("WHITERECOMP_BUTTONS=x=none,turbo_a=x\n", file.text);
        eachButtonHasOneOperation();
    }

    @Test
    void acceptingIsNeverLeftWithoutAButton() throws IOException {
        assertEquals(Answer.ACCEPT_NEEDS_ONE, give("Turbo accept", A));
        assertEquals("A", on("Accept"));
        assertEquals("None", on("Turbo accept"));
        assertEquals(0, file.writes);

        give("Turbo accept", C); // (one that has a button to give back may take it)
        assertEquals(Answer.DONE, give("Turbo accept", A));
        assertEquals("Extra button 98", on("Accept"));
    }

    @Test
    void theSameButtonAgainChangesNothing() throws IOException {
        assertEquals(Answer.DONE, give("Accept", A));
        assertEquals(0, file.writes);
    }

    @Test
    void aButtonLetGoWorksAsUsualAgainWhereItsOwnOperationHasNone() throws IOException {
        give("Turbo accept", X);
        give("Turbo accept", C);
        assertEquals("X", on("Map"));
        assertFalse(row("Map").changed());
    }

    @Test
    void everyOrderOfChangesKeepsOneOperationAButtonAndAcceptingPossible() throws IOException {
        Button[] buttons = {A, X, Y, C, Z, Button.ofKey(0, 194)};
        String[] operations = {"Accept", "Turbo accept", "Map", "Game speed on and off", "Main menu"};
        for (int step = 0; step < 2000; step++) {
            String operation = operations[(step * 7 + step / 13) % operations.length];
            if (step % 5 == 4) reset(operation);
            else if (step % 5 == 2) map.clear(file, row(operation).operation());
            else give(operation, buttons[(step * 11 + step / 7) % buttons.length]);
            eachButtonHasOneOperation();
            assertFalse(on("Accept").equals("None"), "step " + step);
        }
    }

    @Test
    void acceptTakesItsUsualButtonBackRatherThanStandInTheWay() throws IOException {
        give("Accept", X);
        map.clear(file, row("Map").operation()); // (which had A)
        assertEquals(Answer.DONE, reset("Map"));
        assertEquals("X", on("Map"));
        assertEquals("A", on("Accept"));
    }

    // ---- clearing

    @Test
    void aClearedOperationHasNoButtonAndTheButtonDoesNothing() throws IOException {
        assertTrue(row("Map").clearable());
        assertEquals(Answer.DONE, map.clear(file, row("Map").operation()));
        assertEquals("None", on("Map"));
        assertTrue(row("Map").changed());
        assertFalse(row("Map").clearable());
        assertEquals("WHITERECOMP_BUTTONS=x=none\n", file.text);
    }

    @Test
    void clearingAnotherOperationLetsTheButtonDoItsUsualThingAgain() throws IOException {
        give("Turbo accept", X);
        assertEquals(Answer.DONE, map.clear(file, row("Turbo accept").operation()));
        assertEquals("None", on("Turbo accept"));
        assertEquals("X", on("Map"));
    }

    @Test
    void acceptIsNeverCleared() throws IOException {
        assertFalse(row("Accept").clearable());
        assertEquals(Answer.ACCEPT_NEEDS_ONE, map.clear(file, row("Accept").operation()));
        assertEquals("A", on("Accept"));
        assertEquals(0, file.writes);
    }

    // ---- back to the default

    @Test
    void anOperationGoesBackToItsUsualButtonAndTheOtherSwapsWithIt() throws IOException {
        give("Accept", Button.ofKey(97, 305));
        assertEquals(Answer.DONE, reset("Accept"));
        assertEquals("A", on("Accept"));
        assertEquals("B", on("Cancel"));
        assertEquals("WHITERECOMP_BUTTONS=\n", file.text);
    }

    @Test
    void anOperationWithNoUsualButtonGoesBackToNoneAndItsButtonIsUsualAgain() throws IOException {
        give("Turbo accept", X);
        assertEquals(Answer.DONE, reset("Turbo accept"));
        assertEquals("None", on("Turbo accept"));
        assertEquals("X", on("Map"));
    }

    @Test
    void takingTheUsualButtonBackLeavesTheOtherOperationWithNone() throws IOException {
        give("Turbo accept", X);
        assertEquals(Answer.DONE, reset("Map"));
        assertEquals("X", on("Map"));
        assertEquals("None", on("Turbo accept"));
    }

    @Test
    void allGoBackAtOnce() throws IOException {
        give("Turbo accept", X);
        give("Accept", Z);
        assertEquals(Answer.DONE, map.resetAll(file));
        assertTrue(map.read(file).stream().noneMatch(Row::changed));
    }

    // ---- the file

    @Test
    void everyOtherLineStaysAsItIs() throws IOException {
        file.text = "# mine\r\nXRC_FPS=30\r\nWHITERECOMP_BUTTONS=a=k98\r\nXRC_UNKNOWN=x y";
        give("Accept", Z);
        assertEquals("# mine\r\nXRC_FPS=30\r\nWHITERECOMP_BUTTONS=a=k101\r\nXRC_UNKNOWN=x y", file.text);
    }

    @Test
    void whatTheFileSaysThatMakesNoSenseIsSkipped() throws IOException {
        file.text = "WHITERECOMP_BUTTONS=nonsense=a,,b,y=what,x=k,start=s194,turbo_a=k98\n";
        assertEquals("Y", on("Main menu"));
        assertEquals("X", on("Map"));
        assertEquals("Extra button S194", on("Pause"));
        assertEquals("Extra button 98", on("Turbo accept"));
    }

    @Test
    void nothingIsWrittenWhileTheGameRuns() throws IOException {
        file.gameRuns = true;
        assertEquals(Answer.GAME_RUNS, give("Accept", C));
        assertEquals(Answer.GAME_RUNS, reset("Accept"));
        assertEquals(Answer.GAME_RUNS, map.resetAll(file));
        assertEquals(0, file.writes);
    }

    /** The game would do both, one after the other: so the page shows Upstream's, and takes it over with the first change. */
    @Test
    void upstreamsInputMapIsTakenOver() throws IOException {
        file.text = "XRC_PAD_MAP=a=b,b=a\n";
        assertEquals("B", on("Accept"));
        assertEquals("A", on("Cancel"));
        give("Turbo accept", C);
        assertEquals("XRC_PAD_MAP=\nWHITERECOMP_BUTTONS=a=b,b=a,turbo_a=k98\n", file.text);
        assertEquals("B", on("Accept"));
    }

    @Test
    void aButtonThatAFileGivesTwiceKeepsItsFirstOperationWithTheFirstChange() throws IOException {
        file.text = "XRC_PAD_MAP=a=b\n"; // (Upstream's launcher only swaps, but its key can say this)
        assertEquals("B", on("Accept"));
        assertEquals("B", on("Cancel"));
        give("Turbo accept", C);
        assertEquals("B", on("Accept"));
        assertEquals("None", on("Cancel"));
        eachButtonHasOneOperation();
    }

    // ---- the boosters' switches

    @Test
    void aBoostersSwitchTurnsBoostersOnWithoutWhichItDoesNothing() throws IOException {
        give("Max stats on and off", C);
        assertEquals("WHITERECOMP_BUTTONS=stats=k98\nXRC_BOOST=1\n", file.text);
        give("Turbo accept", Z);
        reset("Max stats on and off");
        assertTrue(file.text.contains("XRC_BOOST=1\n"), "the boosters may be in use without a switch");
    }

    @Test
    void theSwitchesSayWhenBoostersAreOff() throws IOException {
        give("Game speed on and off", C);
        file.text = file.text.replace("XRC_BOOST=1", "XRC_BOOST=0");
        assertEquals("Does nothing now: Boosters are off in Options.", row("Game speed on and off").note());
        assertEquals("While you play, until the game closes.", row("Max stats on and off").note(), "one with no button");
        assertEquals("Its usual button is A.", row("Accept").note());
    }

    @Test
    void theGameSpeedSwitchSaysWhichSpeed() throws IOException {
        file.text = "XRC_BOOST=1\nXRC_BOOST_SPEED=4\n";
        assertEquals("Normal at first. A press turns 4x on, as picked in Options.", row("Game speed on and off").note());
        file.text = "XRC_BOOST=1\n";
        assertEquals("Normal at first. A press turns 2x on: pick another speed in Options.", row("Game speed on and off").note());
    }

    // ---- what was pressed

    @Test
    void theUsualButtonsAreTheSameHoweverAndroidReportsThem() {
        assertEquals("Select", Button.ofKey(109, 314).label());
        assertEquals(Button.ofKey(109, 314), Button.ofKey(4, 158)); // (BACK: some controllers' Select, as the Runtime takes it)
        assertEquals(Button.ofKey(108, 315), Button.ofKey(82, 139)); // (MENU: Start)
        assertEquals(Button.ofKey(104, 312), Button.ofAxes(0, 0, 0.8f, 0)); // (L2)
        assertEquals(Button.ofKey(105, 313), Button.ofAxes(0, 0, 0, 1));
        assertEquals(Button.ofKey(19, 544), Button.ofAxes(0, -1, 0, 0)); // (the D-pad)
        assertEquals(Button.ofKey(20, 545), Button.ofAxes(0, 1, 0, 0));
        assertEquals(Button.ofKey(21, 546), Button.ofAxes(-1, 0, 0, 0));
        assertEquals(Button.ofKey(22, 547), Button.ofAxes(1, 0, 0, 0));
        assertNull(Button.ofAxes(0.2f, 0, 0.4f, 0));
    }

    @Test
    void aButtonNobodyKnowsBeforehandCanBeGivenToo() throws IOException {
        give("Turbo accept", Button.ofKey(131, 59));
        assertEquals("Extra button 131", on("Turbo accept"));
        give("Turbo accept", Button.ofKey(0, 194)); // (Android has no key code for it, only the kernel's number)
        assertEquals("Extra button S194", on("Turbo accept"));
        assertNull(Button.ofKey(0, 0));
    }
}
