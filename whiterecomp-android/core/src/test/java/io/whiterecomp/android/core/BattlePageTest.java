// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core): what the Companion's battle page shows for what the game's hook (game-hooks/game_state.c) read of a battle.
// The lines are the hook's own, as its test has them (device-checks/game_state_hook_test.c).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.whiterecomp.android.core.BattlePage.Health;
import io.whiterecomp.android.core.BattlePage.Member;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BattlePageTest {
    private long now = 50_000;
    private final BattlePage page = new BattlePage(() -> now);

    private BattlePage.Shown shows(String lines) {
        return page.show(GameState.of(lines.getBytes(StandardCharsets.ISO_8859_1)));
    }

    private static final String BATTLE = "state\tgame\nbattle\n";

    /** A unit's line: place, record, HP, highest HP, role, name, the role's name. */
    private static String unit(String place, String record, String hp, String max, String role, String name, String roleName) {
        return String.join("\t", "unit", place, record, hp, max, role, name, roleName) + "\n";
    }

    private static BattlePage.Shown notice(String words) {
        return new BattlePage.Shown(words, List.of(), null);
    }

    private static PartyPage.Role role(int number, String words) {
        return new PartyPage.Role(number, words);
    }

    private Member one(String hp, String max) {
        List<Member> members = shows(BATTLE + unit("0", "14", hp, max, "", "Sazh", "")).members();
        assertEquals(1, members.size());
        return members.get(0);
    }

    @Test
    void theMembersInTheirPlaces() {
        assertEquals(new BattlePage.Shown("", List.of(
                        new Member("Lightning", "815", "815", 1f, Health.FINE, role(1, "Commando")),
                        new Member("Fang", "455", "910", 0.5f, Health.FINE, role(2, "Ravager")),
                        new Member("Hope", "825", "825", 1f, Health.FINE, role(5, "Medic"))), null),
                shows(BATTLE + unit("2", "11", "825", "825", "5", "Hope", "Medic") + unit("0", "13", "815", "815", "1", "Lightning", "Commando")
                        + unit("1", "9", "455", "910", "2", "Fang", "Ravager")));
    }

    @Test
    void oneMemberAlone() {
        assertEquals(1, shows(BATTLE + unit("0", "13", "1", "815", "", "Lightning", "")).members().size());
    }

    @Test
    void aGuestStandsBehindTheParty() {
        List<Member> members = shows(BATTLE + unit("", "", "50", "60", "", "", "") + unit("0", "13", "815", "815", "", "Lightning", "")).members();
        assertEquals(List.of("Lightning", "Guest"), members.stream().map(Member::name).toList());
    }

    @Test
    void beforeTheGameHasParadigmsThereIsNoRole() {
        assertEquals(null, one("300", "300").role());
    }

    @Test
    void belowAThirdIsLowAndNothingIsDown() {
        assertEquals(Health.FINE, one("300", "900").health()); // (a third exactly)
        assertEquals(Health.LOW, one("299", "900").health());
        assertEquals(Health.FINE, one("34", "100").health());
        assertEquals(Health.LOW, one("33", "100").health());
        assertEquals(Health.LOW, one("1", "900").health());
        assertEquals(Health.DOWN, one("0", "900").health());
        assertEquals(0f, one("0", "900").share());
    }

    @Test
    void hpThatCouldNotBeHadIsEmptyAndCalm() {
        assertEquals(new Member("Sazh", "", "", 0f, Health.FINE, null), one("", ""));
    }

    @Test
    void namesTheGameDidNotGive() {
        assertEquals(new Member("Sazh", "1", "1", 1f, Health.FINE, role(3, "SYN")),
                shows(BATTLE + unit("0", "14", "1", "1", "3", "", "")).members().get(0));
    }

    @Test
    void noBattle() {
        assertEquals(notice("No battle."), shows("state\tgame\n"));
        assertEquals(notice("No game is loaded."), shows("state\tnone\n"));
        assertEquals(notice("Not available in this Build."), shows("state\trelease\n"));
        assertEquals(notice("Needs a new Build."), page.show(GameState.OLD_BUILD));
        assertEquals(notice(""), page.show(GameState.of(null)));
    }

    @Test
    void aBattleWhoseUnitsAreNotThereYetShowsNothing() {
        assertEquals(notice(""), shows(BATTLE));
    }

    // ---- the paradigm deck (ticket 56)

    /** The hook's lines for a deck: in the second battle since the game began, the leader's handle 4, the deck's sign 77. */
    private static String deck(int active, boolean allowed, int entries) {
        StringBuilder lines = new StringBuilder("deck\t2\t4\t77\t" + active + "\t" + (allowed ? 1 : 0) + "\n");
        for (int i = 0; i < entries; i++) lines.append("paradigm\t1\t2\t\tCommando\tRavager\t\tSlash & Burn ").append(i).append("\n");
        return lines.toString();
    }

    private BattlePage.Shown withDeck(int active, boolean allowed, int entries) {
        return shows(BATTLE + unit("0", "13", "815", "815", "1", "Lightning", "Commando") + deck(active, allowed, entries));
    }

    @Test
    void theWholeDeckInItsOrderWithTheActiveOneMarked() {
        BattlePage.Deck deck = withDeck(1, true, 3).deck();
        assertEquals(List.of("Slash & Burn 0", "Slash & Burn 1", "Slash & Burn 2"), deck.paradigms().stream().map(BattlePage.Paradigm::name).toList());
        assertEquals(List.of(false, true, false), deck.paradigms().stream().map(BattlePage.Paradigm::active).toList());
        assertEquals(List.of(role(1, "Commando"), role(2, "Ravager")), deck.paradigms().get(0).roles());
        assertEquals(true, deck.allowed());
    }

    @Test
    void decksOfOneToEight() {
        for (int entries = 1; entries <= 8; entries++) assertEquals(entries, withDeck(0, true, entries).deck().paradigms().size());
    }

    @Test
    void beforeTheGameHasParadigmsThereIsNoDeck() {
        assertNull(shows(BATTLE + unit("0", "13", "815", "815", "", "Lightning", "")).deck());
        assertNull(withDeck(0, true, 0).deck());
    }

    @Test
    void namesAndRoleWordsTheGameDidNotGive() {
        BattlePage.Deck deck = shows(BATTLE + "deck\t1\t4\t77\t0\t1\nparadigm\t0\t5\t\t\t\t\t\n").deck();
        assertEquals(new BattlePage.Paradigm("Paradigm 1", List.of(role(0, "SEN"), role(5, "MED")), true), deck.paradigms().get(0));
    }

    @Test
    void theActiveOneFollowsTheGameAfterAShiftByController() {
        assertEquals(true, withDeck(0, true, 3).deck().paradigms().get(0).active());
        BattlePage.Deck after = withDeck(2, true, 3).deck();
        assertEquals(List.of(false, false, true), after.paradigms().stream().map(BattlePage.Paradigm::active).toList());
    }

    @Test
    void aTapOnAnotherCarriesTheDeckTheBattleAndItsTime() {
        BattlePage.Shown shown = withDeck(0, true, 3);
        assertEquals(Optional.of(new BattlePage.Shift(2, 77, 2L << 32 | 4, 49_900)), page.tap(shown, 2, 49_900));
        assertEquals(false, shown.deck().paradigms().get(2).active()); // (the mark is the game's to move)
    }

    @Test
    void aTapOnTheActiveOneOrOutsideTheDeckDoesNothing() {
        BattlePage.Shown shown = withDeck(1, true, 3);
        assertEquals(Optional.empty(), page.tap(shown, 1, now));
        assertEquals(Optional.empty(), page.tap(shown, 3, now));
        assertEquals(Optional.empty(), page.tap(shown, -1, now));
        assertEquals(Optional.empty(), page.tap(notice("No battle."), 0, now));
    }

    @Test
    void whileTheGameAllowsNoShiftATapDoesNothing() {
        BattlePage.Shown shown = withDeck(0, false, 3);
        assertEquals(false, shown.deck().allowed());
        assertEquals(Optional.empty(), page.tap(shown, 1, now));
    }

    @Test
    void aTapThatComesTooLateIsDropped() {
        BattlePage.Shown shown = withDeck(0, true, 3);
        assertEquals(true, page.tap(shown, 1, now - 500).isPresent());
        assertEquals(Optional.empty(), page.tap(shown, 1, now - 501));
    }

    @Test
    void whileTheGameIsHeldTheDeckIsGreyedAndATapDoesNothing() {
        String lines = BATTLE + "deck\t1\t4\t77\t0\t1\nparadigm\t1\t\t\t\t\t\tOne\nparadigm\t2\t\t\t\t\t\tTwo\n";
        BattlePage.Shown held = page.show(GameState.of(lines.getBytes(StandardCharsets.ISO_8859_1)), true);
        assertEquals(false, held.deck().allowed());
        assertEquals(Optional.empty(), page.tap(held, 1, now));
        assertEquals(true, page.tap(shows(lines), 1, now).isPresent()); // (and again once it goes on)
    }

    @Test
    void whileTheGameIsHeldABattlePageThatWasNotReadSaysWhy() {
        assertEquals(notice("The game is paused."), page.show(GameState.of(null), true));
    }
}
