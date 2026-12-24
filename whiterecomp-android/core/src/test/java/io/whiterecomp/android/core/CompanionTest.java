// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): when the Companion is up, what its bar shows and what its taps do, and every way turbo and
// the game speed go on and off.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Companion.Bar;
import io.whiterecomp.android.core.Companion.DockEntry;
import io.whiterecomp.android.core.Companion.Page;
import io.whiterecomp.android.core.Companion.Screen;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class CompanionTest {
    /** The running game: what it was asked, and the speed it runs at (hundredths); null as a Build from before this. */
    private static final class Game implements Companion.Game {
        final List<String> asked = new ArrayList<>();
        Integer speed = 100;
        int picked = 200;

        @Override
        public Integer speed() {
            return speed;
        }

        @Override
        public void turbo(boolean on) {
            asked.add(on ? "turbo on" : "turbo off");
        }

        @Override
        public void switchSpeed() {
            asked.add("switch speed");
            speed = speed == 100 ? picked : 100;
        }

        boolean held;
        boolean film;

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
        public void openOptions() {
            asked.add("open options");
        }

        @Override
        public boolean film() {
            return film;
        }

        boolean battle;
        String pin = "";

        @Override
        public boolean battle() {
            return battle;
        }

        @Override
        public String keptPin() {
            return pin;
        }

        @Override
        public void keepPin(String page) {
            pin = page;
        }

        /** What the metrics page was told, each time. */
        final List<Boolean> metrics = new ArrayList<>();

        @Override
        public void metricsPage(boolean upAndLit) {
            metrics.add(upAndLit);
        }
    }

    private final Game game = new Game();

    /** On a device with a second screen, the option on, the game in front and drawing. */
    private Companion up() {
        Companion companion = new Companion(game, true);
        companion.screen(true);
        companion.front(true);
        companion.drawn();
        return companion;
    }

    // ---- when it is up

    @Test
    void comesUpByItselfOnceTheGameDraws() {
        Companion companion = new Companion(game, true);
        companion.screen(true);
        companion.front(true);
        assertFalse(companion.up());
        companion.drawn();
        assertTrue(companion.up());
    }

    @Test
    void hasNoneOfItOnADeviceWithOneScreen() {
        Companion companion = new Companion(game, true);
        companion.front(true);
        companion.drawn();
        assertFalse(companion.up());
        assertEquals(DockEntry.NONE, companion.dockEntry());
    }

    @Test
    void isGoneOnHomeAndBackWithTheGame() {
        Companion companion = up();
        companion.front(false);
        assertFalse(companion.up());
        companion.front(true);
        assertTrue(companion.up());
    }

    @Test
    void goesAndComesWithItsScreen() {
        Companion companion = up();
        companion.screen(false);
        assertFalse(companion.up());
        assertEquals(DockEntry.NONE, companion.dockEntry());
        companion.screen(true);
        assertTrue(companion.up());
    }

    @Test
    void isHiddenByItsButtonAndShownFromTheDock() {
        Companion companion = up();
        assertEquals(DockEntry.HIDE, companion.dockEntry());
        companion.hide();
        assertFalse(companion.up());
        assertEquals(DockEntry.SHOW, companion.dockEntry());
        companion.front(false);
        companion.front(true);
        assertFalse(companion.up(), "still hidden after Home");
        companion.show();
        assertTrue(companion.up());
    }

    @Test
    void theNextGameBeginsWithItShown() {
        up().hide();
        assertTrue(up().up());
    }

    @Test
    void isNotThereWithTheOptionOff() {
        Companion companion = new Companion(game, false);
        companion.screen(true);
        companion.front(true);
        companion.drawn();
        assertFalse(companion.up());
        assertEquals(DockEntry.NONE, companion.dockEntry());
        companion.option(true);
        assertTrue(companion.up());
        companion.option(false);
        assertFalse(companion.up());
    }

    @Test
    void switchingTheOptionOnAgainShowsItAlsoAfterHide() {
        Companion companion = up();
        companion.hide();
        companion.option(false);
        companion.option(true);
        assertTrue(companion.up());
    }

    // ---- turbo

    @Test
    void aTapHasTurboOnUntilTheNext() {
        Companion companion = up();
        assertFalse(companion.bar().turbo());
        companion.tapTurbo();
        assertTrue(companion.bar().turbo());
        companion.tapTurbo();
        assertFalse(companion.bar().turbo());
        assertEquals(List.of("turbo on", "turbo off"), game.asked);
    }

    @Test
    void turboWaitsWhileTheDockIsOpenAndStaysLit() {
        Companion companion = up();
        companion.tapTurbo();
        companion.dock(true);
        assertTrue(companion.bar().turbo());
        companion.dock(false);
        assertEquals(List.of("turbo on", "turbo off", "turbo on"), game.asked);
    }

    @Test
    void turboTappedWhileTheDockIsOpenPressesOnlyAfterwards() {
        Companion companion = up();
        companion.dock(true);
        companion.tapTurbo();
        assertEquals(List.of(), game.asked);
        companion.dock(false);
        assertEquals(List.of("turbo on"), game.asked);
    }

    @Test
    void turboGoesOffOnHomeWhenHiddenWhenTheScreenGoesAndWithTheOption() {
        List<Consumer<Companion>> ways = List.of(c -> c.front(false), Companion::hide, c -> c.screen(false), c -> c.option(false));
        for (Consumer<Companion> way : ways) {
            Companion companion = up();
            companion.tapTurbo();
            game.asked.clear();
            way.accept(companion);
            assertFalse(companion.bar().turbo());
            assertEquals(List.of("turbo off"), game.asked);
            companion.front(true);
            companion.screen(true);
            companion.option(true);
            companion.show();
            assertFalse(companion.bar().turbo(), "not on again by itself");
            assertEquals(List.of("turbo off"), game.asked);
        }
    }

    @Test
    void turboIsOffAtAGamesStart() {
        assertFalse(up().bar().turbo());
        assertEquals(List.of(), game.asked);
    }

    @Test
    void aTapDoesNothingWhileItIsNotUp() {
        Companion companion = up();
        companion.hide();
        companion.tapTurbo();
        companion.tapSpeed();
        assertFalse(companion.bar().turbo());
        assertEquals(List.of(), game.asked);
    }

    // ---- speed

    @Test
    void aTapGoesBetweenNormalAndThePickedSpeed() {
        game.picked = 400;
        Companion companion = up();
        assertEquals("1x", companion.bar().speed());
        assertFalse(companion.bar().fast());
        companion.tapSpeed();
        assertEquals("4x", companion.bar().speed());
        assertTrue(companion.bar().fast());
        companion.tapSpeed();
        assertEquals("1x", companion.bar().speed());
    }

    @Test
    void theSwitchShowsTheSpeedTheGameRunsAtAlsoWhenChangedElsewhere() {
        Companion companion = up();
        game.speed = 125; // (a button, or the Dock)
        assertEquals("1.25x", companion.bar().speed());
        game.speed = 250;
        assertEquals("2.5x", companion.bar().speed());
        assertTrue(companion.bar().fast());
    }

    @Test
    void theSpeedStaysWhenTheCompanionIsHidden() {
        Companion companion = up();
        companion.tapSpeed();
        companion.hide();
        assertEquals(200, (int) game.speed);
    }

    @Test
    void aBuildFromBeforeThisHasNeitherSwitch() {
        game.speed = null;
        Companion companion = up();
        Bar bar = companion.bar();
        assertFalse(bar.switches());
        companion.tapTurbo();
        companion.tapSpeed();
        assertFalse(companion.bar().turbo());
        assertEquals(List.of(), game.asked);
    }

    // ---- pause and options

    @Test
    void pauseHoldsTheGameUntilTheNextTapAndTurboWaits() {
        Companion companion = up();
        companion.tapTurbo();
        companion.tapPause();
        assertTrue(companion.paused());
        assertTrue(companion.bar().turbo(), "still lit");
        companion.tapPause();
        assertFalse(companion.paused());
        assertEquals(List.of("turbo on", "hold", "turbo off", "go on", "turbo on"), game.asked);
    }

    @Test
    void whileTheGameIsHeldTheBarOffersToResumeOnEveryPageButActions() {
        Companion companion = up();
        companion.pages(List.of(Page.values()));
        assertFalse(companion.bar().held());
        companion.tapPause();
        for (Page page : Page.values()) {
            companion.pick(page);
            assertEquals(page != Page.ACTIONS, companion.bar().held(), page.name()); // (Actions has its own button)
        }
        game.held = false;
        companion.pick(Page.PARTY);
        assertFalse(companion.bar().held());
        game.held = true; // (the Dock's Pause)
        assertTrue(companion.bar().held());
    }

    @Test
    void aTapOnTheBarsResumeGoesOnAndTurboIsAsItWas() {
        Companion companion = up();
        companion.tapTurbo();
        companion.tapPause();
        companion.tapResume();
        assertFalse(companion.paused());
        assertTrue(companion.bar().turbo());
        assertEquals(List.of("turbo on", "hold", "turbo off", "go on", "turbo on"), game.asked);
        companion.tapResume(); // (one that comes late never pauses)
        assertFalse(companion.paused());
    }

    @Test
    void theDockOpenedAndClosedTakesThePauseBack() {
        Companion companion = up();
        Dock dock = dockOver();
        companion.tapTurbo();
        companion.tapPause();
        game.asked.clear();
        companion.dock(true);
        dock.open(false, false);
        assertEquals("Resume", dock.label(Dock.Item.PAUSE));
        dock.close();
        companion.dock(false);
        assertFalse(companion.paused());
        assertEquals(List.of("go on", "turbo on"), game.asked);
    }

    @Test
    void aPauseGoesWithWhateverTakesTheCompanionAwayButNotWithHome() {
        List<Consumer<Companion>> ways = List.of(Companion::hide, c -> c.screen(false), c -> c.option(false));
        for (Consumer<Companion> way : ways) {
            Companion companion = up();
            companion.tapPause();
            way.accept(companion);
            assertFalse(game.held);
        }
        Companion companion = up();
        companion.tapPause();
        companion.front(false);
        companion.front(true);
        assertTrue(companion.paused());
    }

    @Test
    void whileTheDockIsOpenTheHoldIsItsToTakeBack() {
        Companion companion = up();
        companion.dock(true);
        game.held = true; // (the Dock's Pause)
        companion.hide(); // ("Hide second screen", there)
        assertTrue(game.held);
    }

    @Test
    void optionsOpensTheDocksOptions() {
        Companion companion = up();
        companion.tapOptions();
        assertEquals(List.of("open options"), game.asked);
    }

    @Test
    void aBuildFromBeforeThisTakesNoTapAndIsNeverDimmed() {
        game.speed = null;
        game.film = true;
        Companion companion = up();
        companion.tapPause();
        companion.tapOptions();
        assertEquals(List.of(), game.asked);
        assertFalse(companion.dimmed());
    }

    /** A Dock over the same running game, as far as its Pause goes. */
    private Dock dockOver() {
        return new Dock(new Dock.Game() {
            @Override
            public boolean held() {
                return game.held();
            }

            @Override
            public void holdGame(boolean on) {
                game.holdGame(on);
            }

            @Override
            public boolean takesOptions() {
                return true;
            }

            @Override
            public void showMenu(boolean byController) {}

            @Override
            public void quit() {}

            @Override
            public void takeInput(boolean axesHeld) {}

            @Override
            public DockEntry companionEntry() {
                return DockEntry.NONE;
            }

            @Override
            public void showCompanion(boolean show) {}
        });
    }

    // ---- dimming

    private long now = 1000;

    private Companion clocked() {
        Companion companion = new Companion(game, true, () -> now);
        companion.screen(true);
        companion.front(true);
        companion.drawn();
        return companion;
    }

    @Test
    void isDimmedWhileAFilmPlaysAndOnlyThen() {
        Companion companion = clocked();
        assertFalse(companion.dimmed());
        game.film = true;
        assertTrue(companion.dimmed());
        game.film = false;
        assertFalse(companion.dimmed());
    }

    @Test
    void aTapWakesItAndDoesNothingElseAndItDimsAgain() {
        Companion companion = clocked();
        game.film = true;
        assertTrue(companion.touched());
        assertFalse(companion.dimmed());
        now += 3000;
        assertFalse(companion.touched(), "awake: this one counts");
        now += 3999;
        assertFalse(companion.dimmed(), "a few seconds from the last tap");
        now += 1;
        assertTrue(companion.dimmed());
    }

    @Test
    void aTapWhileNothingPlaysWakesNothing() {
        assertFalse(clocked().touched());
    }

    // ---- which page is up

    private Companion with(Companion.Page... pages) {
        Companion companion = up();
        companion.pages(List.of(pages));
        return companion;
    }

    @Test
    void thePartyPageIsUpByItselfElseTheFirstThereIs() {
        assertEquals(Page.PARTY, with(Page.PARTY, Page.ACTIONS).page());
        assertEquals(Page.ACTIONS, with(Page.METRICS, Page.ACTIONS).page(), "the first in the tabs' order");
        assertEquals(null, with().page());
    }

    @Test
    void aPagePickedByHandStaysOverHomeAndHide() {
        Companion companion = with(Page.PARTY, Page.ACTIONS);
        companion.pick(Page.ACTIONS);
        companion.front(false);
        companion.front(true);
        companion.hide();
        companion.show();
        assertEquals(Page.ACTIONS, companion.page());
    }

    @Test
    void aPageThatIsNotThereCannotBePicked() {
        Companion companion = with(Page.PARTY, Page.ACTIONS);
        companion.pick(Page.METRICS);
        assertEquals(Page.PARTY, companion.page());
    }

    @Test
    void aPageIsShownOnlyWhileTheCompanionIsUp() {
        Companion companion = with(Page.METRICS);
        assertTrue(companion.shows(Page.METRICS));
        companion.hide();
        assertFalse(companion.shows(Page.METRICS));
    }

    // ---- the metrics page, which hides the Metrics display (MetricsPage)

    private Companion onMetrics() {
        Companion companion = new Companion(game, true);
        companion.pages(List.of(Companion.Page.ACTIONS, Companion.Page.METRICS));
        companion.screen(true);
        companion.front(true);
        companion.drawn();
        companion.pick(Companion.Page.METRICS);
        return companion;
    }

    @Test
    void theGameIsToldWhenTheMetricsPageComesUpAndWhenAnotherPageDoes() {
        Companion companion = onMetrics();
        assertEquals(List.of(true), game.metrics);
        companion.pick(Companion.Page.ACTIONS);
        assertEquals(List.of(true, false), game.metrics);
    }

    @Test
    void theMetricsPageIsGoneWithAHiddenOrAbsentCompanionAndBackWithIt() {
        List<Consumer<Companion>> ways = List.of(c -> c.front(false), Companion::hide, c -> c.screen(false), c -> c.option(false));
        List<Consumer<Companion>> back = List.of(c -> c.front(true), Companion::show, c -> c.screen(true), c -> c.option(true));
        for (int i = 0; i < ways.size(); i++) {
            game.metrics.clear();
            Companion companion = onMetrics();
            ways.get(i).accept(companion);
            back.get(i).accept(companion);
            assertEquals(List.of(true, false, true), game.metrics);
        }
    }

    @Test
    void aDimmedMetricsPageCountsAsNotThereUntilATapOrTheFilmsEnd() {
        Companion companion = clocked();
        companion.pages(List.of(Companion.Page.METRICS));
        game.film = true;
        assertTrue(companion.dimmed());
        companion.touched();
        now += 4000;
        companion.dimmed();
        game.film = false;
        companion.dimmed();
        assertEquals(List.of(true, false, true, false, true), game.metrics);
    }

    // ---- which screen is the second one

    private static final int INTERNAL = Companion.INTERNAL, EXTERNAL = 2, WIFI = 3, OVERLAY = 4;

    // ---- battles and the pin

    private Companion fighting() {
        Companion companion = up();
        companion.pages(List.of(Page.BATTLE, Page.PARTY, Page.ACTIONS, Page.METRICS));
        return companion;
    }

    @Test
    void theBattlePageComesWithABattleAndThePartyPageAfterIt() {
        Companion companion = fighting();
        assertEquals(Page.PARTY, companion.page());
        game.battle = true;
        assertEquals(Page.BATTLE, companion.page());
        game.battle = false; // (the results screen too)
        assertEquals(Page.PARTY, companion.page());
    }

    @Test
    void aPagePickedOutsideABattleGivesWayToOneAndThePartyPageFollows() {
        Companion companion = fighting();
        companion.pick(Page.METRICS);
        assertEquals(Page.METRICS, companion.page());
        game.battle = true;
        assertEquals(Page.BATTLE, companion.page());
        game.battle = false;
        assertEquals(Page.PARTY, companion.page());
    }

    @Test
    void aPagePickedInABattleStaysUntilThatBattleEnds() {
        Companion companion = fighting();
        game.battle = true;
        companion.pick(Page.ACTIONS); // (also as the first thing that looks: the battle doesn't undo the tap)
        assertEquals(Page.ACTIONS, companion.page());
        companion.front(false);
        companion.front(true);
        companion.hide();
        companion.show();
        assertEquals(Page.ACTIONS, companion.page());
        game.battle = false;
        assertEquals(Page.PARTY, companion.page());
        game.battle = true; // (Retry, or the next one)
        assertEquals(Page.BATTLE, companion.page());
    }

    @Test
    void thePinHoldsThePageThroughBattlesAndIsKept() {
        Companion companion = fighting();
        companion.pick(Page.METRICS);
        companion.tapPin();
        assertTrue(companion.pinned());
        assertEquals("METRICS", game.pin);
        game.battle = true;
        assertEquals(Page.METRICS, companion.page());
        game.battle = false;
        assertEquals(Page.METRICS, companion.page());
    }

    @Test
    void theNextGameBeginsWithTheKeptPin() {
        game.pin = "ACTIONS";
        Companion companion = fighting();
        assertTrue(companion.pinned());
        game.battle = true;
        assertEquals(Page.ACTIONS, companion.page());
    }

    @Test
    void aTabWhilePinnedMovesThePin() {
        Companion companion = fighting();
        companion.tapPin();
        companion.pick(Page.ACTIONS);
        assertTrue(companion.pinned());
        assertEquals("ACTIONS", game.pin);
        assertEquals(Page.ACTIONS, companion.page());
    }

    @Test
    void takingThePinOffLeavesThePageUpUntilABattleBeginsOrEnds() {
        game.pin = "METRICS";
        Companion companion = fighting();
        game.battle = true;
        companion.tapPin();
        assertFalse(companion.pinned());
        assertEquals("", game.pin);
        assertEquals(Page.METRICS, companion.page());
        game.battle = false;
        assertEquals(Page.PARTY, companion.page());
    }

    @Test
    void aKeptPinThatNamesNoPageThereIsIsNone() {
        game.pin = "GUIDE";
        assertFalse(fighting().pinned());
        game.pin = "BATTLE";
        Companion companion = up();
        companion.pages(List.of(Page.PARTY));
        assertFalse(companion.pinned());
        assertEquals(Page.PARTY, companion.page());
    }

    @Test
    void thePinTakesNoTapWhileTheCompanionIsNotUp() {
        Companion companion = fighting();
        companion.hide();
        companion.tapPin();
        assertFalse(companion.pinned());
    }

    @Test
    void theMetricsPageGivesWayToABattleAndIsToldSo() {
        Companion companion = fighting();
        companion.pick(Page.METRICS);
        game.battle = true;
        companion.dimmed(); // (the tick's look)
        assertEquals(List.of(true, false), game.metrics);
    }

    @Test
    void theDevicesOwnSecondScreenIsTheOne() {
        assertEquals(Optional.of(4), Companion.secondScreen(0, List.of(new Screen(0, false, INTERNAL), new Screen(4, true, INTERNAL))));
    }

    @Test
    void televisionsAndCastAndSimulatedDisplaysAreNone() {
        for (int type : new int[] {0, EXTERNAL, WIFI, OVERLAY, 5}) {
            assertEquals(Optional.empty(), Companion.secondScreen(0, List.of(new Screen(0, false, INTERNAL), new Screen(2, true, type))));
        }
    }

    @Test
    void theGamesOwnScreenIsNeverTheSecondAndAGameElsewhereHasNone() {
        assertEquals(Optional.empty(), Companion.secondScreen(0, List.of(new Screen(0, true, INTERNAL))));
        // (Android allows such a window on a display that isn't the first alone)
        assertEquals(Optional.empty(), Companion.secondScreen(4, List.of(new Screen(0, true, INTERNAL), new Screen(4, true, INTERNAL))));
    }

    @Test
    void aDisplayNotNamedForPresentationsIsNone() {
        assertEquals(Optional.empty(), Companion.secondScreen(0, List.of(new Screen(0, false, INTERNAL), new Screen(4, false, INTERNAL))));
    }
}
