// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The Companion's battle page (app/.../BattlePageView.java draws it): each member of the Player's side with their HP and, once
 * the game has paradigms, their present role, or why there is none of that. Whether the page is up is the Companion's to say
 * (Companion.java).
 */
public final class BattlePage {
    /** How a member's HP stands: below a third of the highest it is LOW, at 0 they are DOWN. */
    public enum Health { FINE, LOW, DOWN }

    /**
     * One member; every word to be shown, an empty one is left out.
     *
     * @param share the HP's part of the highest, 0 to 1, for a bar
     * @param role the present one; null before the game has paradigms, and where it couldn't be had
     */
    public record Member(String name, String hp, String maxHp, float share, Health health, PartyPage.Role role) {}

    /**
     * @param notice in place of the rest; empty while there is a battle to show
     * @param members the party in its places, the leader first, then the guests
     */
    public record Shown(String notice, List<Member> members) {}

    public Shown show(GameState game) {
        return switch (game.kind()) {
            case OLD_BUILD -> notice("Needs a new Build.");
            case WAITING -> notice("");
            case OTHER_RELEASE -> notice("Not available in this Build.");
            case NO_GAME -> notice("No game is loaded.");
            case GAME -> !game.battle() ? notice("No battle.") : new Shown("", game.units().stream()
                    .sorted(Comparator.comparingInt(u -> u.place() < 0 ? Integer.MAX_VALUE : u.place()))
                    .map(BattlePage::member).collect(Collectors.toList()));
        };
    }

    private static Shown notice(String words) {
        return new Shown(words, Collections.emptyList());
    }

    private static Member member(GameState.Unit unit) {
        String name = !unit.name().isEmpty() ? unit.name() : PartyPage.character(unit.record());
        boolean known = unit.hp() >= 0 && unit.maxHp() > 0;
        Health health = !known ? Health.FINE : unit.hp() == 0 ? Health.DOWN : unit.hp() * 3L < unit.maxHp() ? Health.LOW : Health.FINE;
        PartyPage.Role role = unit.role() < 0 || unit.role() >= PartyPage.ROLES.length ? null
                : new PartyPage.Role(unit.role(), unit.roleName().isEmpty() ? PartyPage.ROLES[unit.role()] : unit.roleName());
        return new Member(name.isEmpty() ? "Guest" : name, known ? Integer.toString(unit.hp()) : "", known ? Integer.toString(unit.maxHp()) : "",
                known ? Math.min(1f, (float) unit.hp() / unit.maxHp()) : 0f, health, role);
    }
}
