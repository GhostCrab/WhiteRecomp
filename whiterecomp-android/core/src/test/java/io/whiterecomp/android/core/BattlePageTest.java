// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core): what the Companion's battle page shows for what the game's hook (game-hooks/game_state.c) read of a battle.
// The lines are the hook's own, as its test has them (device-checks/game_state_hook_test.c).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.BattlePage.Health;
import io.whiterecomp.android.core.BattlePage.Member;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class BattlePageTest {
    private final BattlePage page = new BattlePage();

    private BattlePage.Shown shows(String lines) {
        return page.show(GameState.of(lines.getBytes(StandardCharsets.ISO_8859_1)));
    }

    private static final String BATTLE = "state\tgame\nbattle\n";

    /** A unit's line: place, record, HP, highest HP, role, name, the role's name. */
    private static String unit(String place, String record, String hp, String max, String role, String name, String roleName) {
        return String.join("\t", "unit", place, record, hp, max, role, name, roleName) + "\n";
    }

    private static BattlePage.Shown notice(String words) {
        return new BattlePage.Shown(words, List.of());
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
                        new Member("Hope", "825", "825", 1f, Health.FINE, role(5, "Medic")))),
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
}
