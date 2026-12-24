// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * The Companion's party page (app/.../PartyPageView.java draws it): play time, gil and a card for each character of the party,
 * or why there is none. A tap on a card shows that character alone, with what they have equipped, for which six cards have no
 * room; another tap goes back to all of them. It goes back by itself when that character is no longer in the party, or no game
 * is loaded.
 *
 * <p>All its methods are for one thread, the App's main one.
 */
public final class PartyPage {
    /** A role to be shown: {@code number} is SEN 0, COM 1, RAV 2, SYN 3, SAB 4, MED 5, for its color. */
    public record Role(int number, String words) {}

    /**
     * One character; every word to be shown, an empty one is left out.
     *
     * @param record who they are, for {@link #tap}
     */
    public record Card(int record, String name, String cp, List<Role> roles, List<String> equipment) {}

    /**
     * @param notice in place of the rest; empty while there is a game to show
     * @param cards all of the party
     * @param alone the one of them that is shown alone; null while all are
     */
    public record Shown(String notice, String playTime, String gil, List<Card> cards, Card alone) {}

    /** Where the game didn't give a role's name. */
    private static final String[] ROLES = {"SEN", "COM", "RAV", "SYN", "SAB", "MED"};
    private static final int ALL = -1;

    private int alone = ALL; // (the record of the character shown alone)

    /** A tap on a character: that one alone, or all again if they are. */
    public void tap(int record) {
        alone = alone == record ? ALL : record;
    }

    public Shown show(GameState game) {
        return switch (game.kind()) {
            case OLD_BUILD -> notice("Needs a new Build.");
            case WAITING -> notice("");
            case OTHER_RELEASE -> notice("Not available in this Build.");
            case NO_GAME -> {
                alone = ALL; // (the next game begins with all of its party)
                yield notice("No game is loaded.");
            }
            case GAME -> {
                List<Card> cards = game.party().stream().map(PartyPage::card).collect(Collectors.toList());
                Card one = cards.stream().filter(c -> c.record() == alone).findFirst().orElse(null);
                if (one == null) alone = ALL;
                yield new Shown("", playTime(game.seconds()), game.gil() < 0 ? "" : Long.toString(game.gil()), cards, one);
            }
        };
    }

    private static Shown notice(String words) {
        return new Shown(words, "", "", Collections.emptyList(), null);
    }

    private static String playTime(long seconds) {
        return seconds < 0 ? "" : String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private static Card card(GameState.Member member) {
        return new Card(member.record(), member.name().isEmpty() ? character(member.record()) : member.name(),
                member.cp() < 0 ? "" : Integer.toString(member.cp()),
                member.roles().stream().map(r -> new Role(r.number(), (r.name().isEmpty() ? ROLES[r.number()] : r.name()) + " " + r.level()))
                        .collect(Collectors.toList()),
                member.equipment().stream().filter(name -> !name.isEmpty()).collect(Collectors.toList()));
    }

    /** Where the game didn't give a character's name: by the number of their record. */
    private static String character(int record) {
        return switch (record) {
            case 13 -> "Lightning";
            case 16 -> "Snow";
            case 14 -> "Sazh";
            case 9 -> "Fang";
            case 17 -> "Vanille";
            case 11 -> "Hope";
            default -> "";
        };
    }
}
