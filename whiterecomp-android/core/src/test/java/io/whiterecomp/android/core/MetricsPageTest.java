// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): what the Companion's metrics page shows, when the Metrics display is hidden over the
// game and when it is back, and when the page reads.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.MetricsDisplay.Choice;
import io.whiterecomp.android.core.MetricsDisplay.Item;
import io.whiterecomp.android.core.MetricsDisplay.Level;
import io.whiterecomp.android.core.MetricsDisplay.Place;
import io.whiterecomp.android.core.MetricsDisplay.Style;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class MetricsPageTest {
    /** What the display over the game was last told, each time it was told something. */
    private final List<Choice> told = new ArrayList<>();
    private final MetricsPage page = new MetricsPage(told::add);

    private final Choice pill = new Choice(Style.PILL, Level.NORMAL, Place.BOTTOM_LEFT, 150, EnumSet.of(Item.FPS));
    private final Choice off = new Choice(Style.TABLE, Level.OFF);

    private Choice onTheGame() {
        return told.get(told.size() - 1);
    }

    @Test
    void showsWhatTheDisplayShowsAtFull() {
        assertEquals(Level.FULL, MetricsPage.SHOWS.level());
        assertEquals(List.of(Item.values()), MetricsPage.SHOWS.items());
    }

    @Test
    void theDisplayShowsThePickedChoiceWhileThePageIsNotThere() {
        page.picked(pill);
        assertEquals(List.of(pill), told);
        assertFalse(page.reads());
    }

    @Test
    void theDisplayIsHiddenWhileThePageIsUp() {
        page.picked(pill);
        page.upAndLit(true);
        assertFalse(onTheGame().shown());
        assertTrue(page.reads());
    }

    @Test
    void theDisplayIsBackAsPickedWithAnotherPageADimmedOrAHiddenCompanion() {
        page.picked(pill);
        page.upAndLit(true);
        page.upAndLit(false);
        assertEquals(pill, onTheGame());
        assertFalse(page.reads());
    }

    @Test
    void aChoiceMadeWhileThePageIsUpIsKeptForAfterwards() {
        page.picked(pill);
        page.upAndLit(true);
        Choice full = new Choice(Style.TABLE, Level.FULL); // (the button, the Dock or the options)
        page.picked(full);
        assertFalse(onTheGame().shown());
        page.upAndLit(false);
        assertEquals(full, onTheGame());
    }

    @Test
    void thePageReadsAlsoWithTheDisplayOffWhichStaysOff() {
        page.picked(off);
        page.upAndLit(true);
        assertTrue(page.reads());
        page.upAndLit(false);
        assertFalse(page.reads());
        assertEquals(List.of(off), told, "nothing to hide, nothing to bring back");
    }

    @Test
    void theDisplayIsToldNothingBeforeAChoiceWasMadeAndIsHiddenFromTheStartThen() {
        page.upAndLit(true);
        assertEquals(List.of(), told);
        page.picked(pill);
        assertFalse(onTheGame().shown());
    }

    @Test
    void theSameAnswerAgainTellsTheDisplayNothing() {
        page.picked(pill);
        page.upAndLit(true);
        page.upAndLit(true);
        assertEquals(2, told.size());
    }
}
