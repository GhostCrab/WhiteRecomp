// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core): what the Companion's party page shows for what the game's hook (game-hooks/game_state.c) read of the game.
// The lines are the hook's own, as its test has them (device-checks/game_state_hook_test.c), with the values of a running game.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class PartyPageTest {
    private final PartyPage page = new PartyPage();

    /** A byte for each character below 256, as the game's own lines are bytes. */
    private PartyPage.Shown shows(String bytes) {
        return page.show(GameState.of(bytes.getBytes(StandardCharsets.ISO_8859_1)));
    }

    private static PartyPage.Shown notice(String words) {
        return new PartyPage.Shown(words, "", "", List.of(), null);
    }

    private static PartyPage.Role role(int number, String words) {
        return new PartyPage.Role(number, words);
    }

    private static final String PARTY = "state\tgame\ntime\t44294\ngil\t620\n"
            + "member\t14\t10918\tSazh\nrole\t1\t1\tCommando\nrole\t2\t2\tRavager\nequip\tVega 42s\nequip\tIron Bangle\n"
            + "member\t17\t10918\tVanille\nrole\t2\t2\tRavager\n";
    private static final PartyPage.Card SAZH =
            new PartyPage.Card(14, "Sazh", "10918", List.of(role(1, "Commando 1"), role(2, "Ravager 2")), List.of("Vega 42s", "Iron Bangle"));
    private static final PartyPage.Card VANILLE = new PartyPage.Card(17, "Vanille", "10918", List.of(role(2, "Ravager 2")), List.of());

    @Test
    void theParty() {
        assertEquals(new PartyPage.Shown("", "12:18:14", "620", List.of(SAZH, VANILLE), null), shows(PARTY));
    }

    @Test
    void aTapShowsOneCharacterAloneAndAnotherAllAgain() {
        page.tap(17);
        assertEquals(VANILLE, shows(PARTY).alone());
        page.tap(17);
        assertNull(shows(PARTY).alone());
    }

    @Test
    void aCharacterWhoLeftThePartyIsNoLongerShownAlone() {
        page.tap(17);
        assertNull(shows("state\tgame\nmember\t14\t1\tSazh\n").alone());
        assertNull(shows(PARTY).alone()); // (and isn't on coming back)
    }

    @Test
    void theNextGameBeginsWithAll() {
        page.tap(14);
        shows("state\tnone\n");
        assertNull(shows(PARTY).alone());
    }

    @Test
    void theCardStaysWhileThereIsNoAnswer() {
        page.tap(14);
        shows("");
        assertEquals(SAZH, shows(PARTY).alone());
    }

    @Test
    void aNameIsInTheGamesOwnCharacters() {
        // (the game writes Japanese in Shift-JIS, the upper half of Windows-1252 as 0x85 and a second byte, and a picture as a code)
        PartyPage.Card card = shows("state\tgame\nmember\t14\t0\t\u0085\u009fp\u0085\u00c8e\nrole\t1\t1\t\u0083T\u0083b\nequip\t\u00f0\u0041Ring\n").cards().get(0);
        assertEquals("\u00c0p\u00e9e", card.name());
        assertEquals(List.of(role(1, "\u30b5\u30c3 1")), card.roles());
        assertEquals(List.of("Ring"), card.equipment());
    }

    @Test
    void whatCouldNotBeHadIsEmpty() {
        PartyPage.Shown shown = shows("state\tgame\nmember\t14\t\t\nrole\t3\t1\t\nequip\t\nequip\tIron Bangle\n");
        assertEquals("", shown.playTime());
        assertEquals("", shown.gil());
        // (a character and a role keep a fixed word, or their card would say nothing; an item without a name is left out)
        assertEquals(List.of(new PartyPage.Card(14, "Sazh", "", List.of(role(3, "SYN 1")), List.of("Iron Bangle"))), shown.cards());
    }

    @Test
    void noGameIsLoaded() {
        assertEquals(notice("No game is loaded."), shows("state\tnone\n"));
    }

    @Test
    void anotherReleaseOfTheGame() {
        assertEquals(notice("Not available in this Build."), shows("state\trelease\n"));
    }

    @Test
    void aGameBuiltBeforeThePage() {
        assertEquals(notice("Needs a new Build."), page.show(GameState.OLD_BUILD));
    }

    @Test
    void beforeTheFirstAnswerThereIsNothing() {
        assertEquals(notice(""), page.show(GameState.of(null)));
        assertEquals(notice(""), shows(""));
    }

    @Test
    void whileTheGameIsHeldAPageThatWasNotReadSaysWhy() {
        assertEquals(notice("The game is paused."), page.show(GameState.of(null), true));
    }

    @Test
    void whileTheGameIsHeldWhatWasReadStays() {
        assertEquals(shows(PARTY), page.show(GameState.of(PARTY.getBytes(StandardCharsets.ISO_8859_1)), true));
    }

    @Test
    void linesThatAreNotUnderstoodArePassedOver() {
        PartyPage.Shown shown = shows("state\tgame\nbattle\t1\t2\nrole\t1\t1\tbefore any member\nmember\tx\t1\tNobody\nmember\t17\t5\tVanille\n"
                + "role\t9\t1\tNine\nrole\t1\nequip\ngil\tmany\n");
        assertEquals("", shown.gil());
        assertEquals(List.of(new PartyPage.Card(17, "Vanille", "5", List.of(), List.of())), shown.cards());
    }
}
