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
 * @param party the characters of the party, in the game's order; empty unless {@link Kind#GAME}
 */
public record GameState(Kind kind, long seconds, long gil, List<Member> party) {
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

    /** @param number SEN 0, COM 1, RAV 2, SYN 3, SAB 4, MED 5; {@code name} empty when the game didn't give it */
    public record Role(int number, int level, String name) {}

    /**
     * @param record the number of their record in the game
     * @param cp -1 when it isn't known
     * @param name empty when the game didn't give it, as an item's in {@code equipment}
     */
    public record Member(int record, int cp, String name, List<Role> roles, List<String> equipment) {}

    public static final GameState OLD_BUILD = without(Kind.OLD_BUILD);

    private static GameState without(Kind kind) {
        return new GameState(kind, -1, -1, Collections.emptyList());
    }

    /** @param lines what the hook gave; null or empty while it has nothing yet */
    public static GameState of(byte[] lines) {
        if (lines == null) return without(Kind.WAITING);
        Kind kind = Kind.WAITING;
        long seconds = -1;
        long gil = -1;
        List<Member> party = new ArrayList<>();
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
                default -> {}
            }
        }
        return new GameState(kind, seconds, gil, party);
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
