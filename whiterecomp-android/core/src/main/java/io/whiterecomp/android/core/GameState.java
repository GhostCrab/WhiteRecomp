// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * What the running game is at, as far as the Companion's pages show it: taken apart from the lines of the Build's own hook
 * (game-hooks/game_state.c, whose header gives them). What isn't understood in them is passed over, so a page sees only the
 * lines it knows.
 *
 * @param seconds the play time; -1 when it isn't known, as the next
 * @param party the characters of the party, in the game's order; empty unless {@link Kind#GAME}, and in an ask for a battle
 * @param battle the hook saw a battle on: only an ask for a battle reads it
 * @param units who fights on the Player's side in it, the Eidolon left out
 * @param deck the battle's paradigm deck; null without one: outside a battle, and before the game has paradigms
 */
public record GameState(Kind kind, long seconds, long gil, List<Member> party, boolean battle, List<Unit> units, Deck deck) {
    public enum Kind {
        /** The game was Built without the hook. */
        OLD_BUILD,
        /** Nothing read yet: the first answer is on its way. */
        WAITING,
        /** Not the release of the game the hook knows: it reads nothing of it. */
        OTHER_RELEASE,
        /** The title menu, or no Save loaded yet. */
        NO_GAME,
        GAME
    }

    /**
     * What a page says in place of the game's, where it has nothing of it to show; null where it has.
     *
     * @param held whether the game stands still (a Pause): then no frame runs, and nothing more can be read
     */
    String notice(boolean held) {
        return switch (kind) {
            case OLD_BUILD -> "Needs a new Build.";
            case WAITING -> held ? "The game is paused." : ""; // (running, the answer is a tenth of a second away)
            case OTHER_RELEASE -> "Not available in this Build.";
            case NO_GAME -> "No game is loaded.";
            case GAME -> null;
        };
    }

    /** @param number SEN 0, COM 1, RAV 2, SYN 3, SAB 4, MED 5; {@code name} empty when the game didn't give it */
    public record Role(int number, int level, String name) {}

    /**
     * @param record the number of their record in the game
     * @param cp -1 when it isn't known
     * @param name empty when the game didn't give it, as an item's in {@code equipment}
     */
    public record Member(int record, int cp, String name, List<Role> roles, List<String> equipment) {}

    /**
     * One of the Player's side in a battle. A number is -1 and a word empty where the game didn't give it.
     *
     * @param place 0 to 2 in the party, 0 the leader; -1 for a guest
     * @param record the number of their record, as a {@link Member}'s
     * @param role the present one, numbered as a {@link Role}; -1 too before the game has paradigms
     */
    public record Unit(int place, int record, int hp, int maxHp, int role, String name, String roleName) {}

    /** A place's role in a paradigm: numbered as a {@link Role}; {@code name} empty when the game didn't give it. */
    public record Place(int role, String name) {}

    /** @param name empty when the game didn't give it; {@code places} the ones that have a role, the leader's first */
    public record Paradigm(String name, List<Place> places) {}

    /**
     * @param battle which battle this is, and {@code sign} which deck: both go back with a shift, and mean something to the hook alone
     * @param active the entry that counts now
     * @param allowed whether the game would take a shift now
     */
    public record Deck(long battle, long sign, int active, boolean allowed, List<Paradigm> paradigms) {}

    public static final GameState OLD_BUILD = without(Kind.OLD_BUILD);

    private static GameState without(Kind kind) {
        return new GameState(kind, -1, -1, Collections.emptyList(), false, Collections.emptyList(), null);
    }

    /** @param lines what the hook gave; null or empty while it has nothing yet */
    public static GameState of(byte[] lines) {
        if (lines == null) return without(Kind.WAITING);
        Kind kind = Kind.WAITING;
        long seconds = -1;
        long gil = -1;
        List<Member> party = new ArrayList<>();
        boolean battle = false;
        List<Unit> units = new ArrayList<>();
        Deck deck = null;
        int start = 0;
        for (int end = 0; end < lines.length; end++) {
            if (lines[end] != '\n') continue; // (never the second byte of a character: those begin at 0x40)
            List<byte[]> fields = fields(lines, start, end);
            start = end + 1;
            switch (GameText.of(fields.get(0))) {
                case "state" -> kind = switch (text(fields, 1)) {
                    case "game" -> Kind.GAME;
                    case "none" -> Kind.NO_GAME;
                    case "release" -> Kind.OTHER_RELEASE;
                    default -> Kind.WAITING;
                };
                case "time" -> seconds = number(fields, 1);
                case "gil" -> gil = number(fields, 1);
                case "member" -> {
                    long record = number(fields, 1);
                    if (record >= 0 && fields.size() > 3) {
                        party.add(new Member((int) record, (int) number(fields, 2), text(fields, 3), new ArrayList<>(), new ArrayList<>()));
                    }
                }
                case "role" -> {
                    long role = number(fields, 1);
                    long level = number(fields, 2);
                    if (!party.isEmpty() && role >= 0 && role < 6 && level > 0 && fields.size() > 3) {
                        party.get(party.size() - 1).roles().add(new Role((int) role, (int) level, text(fields, 3)));
                    }
                }
                case "equip" -> {
                    if (!party.isEmpty() && fields.size() > 1) party.get(party.size() - 1).equipment().add(text(fields, 1));
                }
                case "battle" -> battle = true;
                case "unit" -> {
                    if (fields.size() > 7) {
                        units.add(new Unit((int) number(fields, 1), (int) number(fields, 2), (int) number(fields, 3), (int) number(fields, 4),
                                (int) number(fields, 5), text(fields, 6), text(fields, 7)));
                    }
                }
                case "deck" -> {
                    long no = number(fields, 1);
                    long leader = number(fields, 2);
                    long sign = number(fields, 3);
                    long active = number(fields, 4);
                    if (no >= 0 && leader >= 0 && sign >= 0 && active >= 0) {
                        deck = new Deck(no << 32 | leader, sign, (int) active, number(fields, 5) == 1, new ArrayList<>());
                    }
                }
                case "paradigm" -> {
                    if (deck != null && fields.size() > 7) {
                        List<Place> places = new ArrayList<>();
                        for (int place = 0; place < 3; place++) {
                            long role = number(fields, 1 + place);
                            if (role >= 0 && role < 6) places.add(new Place((int) role, text(fields, 4 + place)));
                        }
                        deck.paradigms().add(new Paradigm(text(fields, 7), places));
                    }
                }
                default -> {}
            }
        }
        return new GameState(kind, seconds, gil, party, battle, units, deck);
    }

    private static List<byte[]> fields(byte[] lines, int from, int to) {
        List<byte[]> fields = new ArrayList<>();
        for (int i = from; i <= to; i++) {
            if (i < to && lines[i] != '\t') continue;
            fields.add(Arrays.copyOfRange(lines, from, i));
            from = i + 1;
        }
        return fields;
    }

    private static String text(List<byte[]> fields, int at) {
        return at < fields.size() ? GameText.of(fields.get(at)) : "";
    }

    /** The field as a number that isn't negative; -1 when it is none. */
    private static long number(List<byte[]> fields, int at) {
        String text = text(fields, at);
        return text.matches("[0-9]{1,10}") ? Long.parseLong(text) : -1;
    }
}
