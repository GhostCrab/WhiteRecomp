// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The Companion's battle page (app/.../BattlePageView.java draws it): each member of the Player's side with their HP and, once
 * the game has paradigms, their present role and the paradigm deck, or why there is none of that. Whether the page is up is
 * the Companion's to say (Companion.java).
 *
 * <p>A tap on a paradigm asks for a shift ({@link #tap}). The shift is the game's: the Build's hook (game-hooks/game_state.c)
 * looks at everything again on the game's own thread and calls the game's function, or drops it. The page moves no mark by
 * itself: the active one is what the game says it is.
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

    /** @param roles of the places that have one, the leader's first; {@code active} the game has it now */
    public record Paradigm(String name, List<PartyPage.Role> roles, boolean active) {}

    /**
     * @param paradigms the whole deck in the game's order, 1 to 8
     * @param allowed whether the game would take a shift now; else all are greyed out
     * @param battle which battle the picture is of, and {@code sign} which deck, as {@link GameState.Deck}'s
     */
    public record Deck(List<Paradigm> paradigms, boolean allowed, long battle, long sign) {}

    /**
     * @param notice in place of the rest; empty while there is a battle to show
     * @param members the party in its places, the leader first, then the guests
     * @param deck null where there is none: then it has no place either
     */
    public record Shown(String notice, List<Member> members, Deck deck) {}

    /**
     * A shift the Player asked for, with what they saw when they did.
     *
     * @param index the entry's place in the deck
     * @param at the tap's time, in milliseconds of the clock that never goes back (Android's uptime, the hook's CLOCK_MONOTONIC)
     */
    public record Shift(int index, long deck, long battle, long at) {}

    /** How old a tap may be when it is carried out; the hook holds to the same. */
    static final long TAP_MS = 500;

    private final LongSupplier clock;

    public BattlePage() {
        this(() -> System.nanoTime() / 1_000_000);
    }

    BattlePage(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * A tap on the paradigm at {@code index} of what is {@code shown}, at the time {@code at} of the finger. Nothing for the
     * active one, while the game allows no shift, or when the tap is taken up more than half a second late.
     */
    public Optional<Shift> tap(Shown shown, int index, long at) {
        Deck deck = shown.deck();
        if (deck == null || !deck.allowed() || index < 0 || index >= deck.paradigms().size() || deck.paradigms().get(index).active()
                || clock.getAsLong() - at > TAP_MS) {
            return Optional.empty();
        }
        return Optional.of(new Shift(index, deck.sign(), deck.battle(), at));
    }

    public Shown show(GameState game) {
        return show(game, false);
    }

    /** @param held whether the game stands still: no shift is allowed then, and what was read before stays */
    public Shown show(GameState game, boolean held) {
        String why = game.notice(held);
        if (why != null) return notice(why);
        if (!game.battle()) return notice("No battle.");
        return new Shown("", game.units().stream().sorted(Comparator.comparingInt(u -> u.place() < 0 ? Integer.MAX_VALUE : u.place()))
                .map(BattlePage::member).collect(Collectors.toList()), deck(game.deck(), held));
    }

    private static Shown notice(String words) {
        return new Shown(words, Collections.emptyList(), null);
    }

    private static Deck deck(GameState.Deck deck, boolean held) {
        if (deck == null || deck.paradigms().isEmpty()) return null;
        List<Paradigm> paradigms = IntStream.range(0, deck.paradigms().size()).mapToObj(i -> {
            GameState.Paradigm one = deck.paradigms().get(i);
            return new Paradigm(one.name().isEmpty() ? "Paradigm " + (i + 1) : one.name(),
                    one.places().stream().map(p -> role(p.role(), p.name())).collect(Collectors.toList()), i == deck.active());
        }).collect(Collectors.toList());
        return new Deck(paradigms, deck.allowed() && !held, deck.battle(), deck.sign());
    }

    private static PartyPage.Role role(int number, String name) {
        return new PartyPage.Role(number, name.isEmpty() ? PartyPage.ROLES[number] : name);
    }

    private static Member member(GameState.Unit unit) {
        String name = !unit.name().isEmpty() ? unit.name() : PartyPage.character(unit.record());
        boolean known = unit.hp() >= 0 && unit.maxHp() > 0;
        Health health = !known ? Health.FINE : unit.hp() == 0 ? Health.DOWN : unit.hp() * 3L < unit.maxHp() ? Health.LOW : Health.FINE;
        PartyPage.Role role = unit.role() < 0 || unit.role() >= PartyPage.ROLES.length ? null
                : role(unit.role(), unit.roleName());
        return new Member(name.isEmpty() ? "Guest" : name, known ? Integer.toString(unit.hp()) : "", known ? Integer.toString(unit.maxHp()) : "",
                known ? Math.min(1f, (float) unit.hp() / unit.maxHp()) : 0f, health, role);
    }
}
