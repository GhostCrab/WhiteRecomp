// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the Player chose for the Randomizer: whether it is on, the seed, and each part's strength. Kept as one line, in the
 * words of Upstream's launcher's settings file ("1 0000ABCD stats=1,cp=-2,..."): a part's number is its strength counted
 * from 1, below 0 while the part is off, so that its strength is remembered.
 *
 * <p>Beside them stands the version of the rules that the run goes by ({@link RandoVersions}), kept apart from that line: a
 * run is what is played with one seed from switching on to switching off or a new seed, and it keeps its rules.
 */
public final class RandoChoices {
    private final boolean on;
    private final int seed;
    private final int rules;
    private final Map<String, Integer> parts;

    private RandoChoices(boolean on, int seed, Map<String, Integer> parts, int rules) {
        this.rules = rules;
        this.on = on;
        this.seed = seed;
        this.parts = Collections.unmodifiableMap(parts);
    }

    /** Never switched on: nothing chosen. */
    public static RandoChoices none() {
        return new RandoChoices(false, 0, new LinkedHashMap<>(), 0);
    }

    public static RandoChoices parse(String line) {
        String[] fields = line == null ? new String[0] : line.trim().split("\\s+");
        if (fields.length != 3 && fields.length != 2) return none();
        Map<String, Integer> parts = new LinkedHashMap<>();
        if (fields.length == 3) {
            for (String item : fields[2].split(",")) {
                int equals = item.indexOf('=');
                if (equals < 0) continue;
                try {
                    int n = Integer.parseInt(item.substring(equals + 1));
                    if (n != 0) parts.put(item.substring(0, equals), n);
                } catch (NumberFormatException e) {
                    // (not a number: the part is off)
                }
            }
        }
        return new RandoChoices(fields[0].equals("1"), seed(fields[1]), parts, 0);
    }

    public String text() {
        StringBuilder line = new StringBuilder(on ? "1 " : "0 ").append(seedText());
        String separator = " ";
        for (Map.Entry<String, Integer> part : parts.entrySet()) {
            line.append(separator).append(part.getKey()).append('=').append(part.getValue());
            separator = ",";
        }
        return line.toString();
    }

    public boolean on() {
        return on;
    }

    public int seed() {
        return seed;
    }

    /** Eight characters, 0 to 9 and A to F. */
    public String seedText() {
        return String.format(Locale.ROOT, "%08X", seed);
    }

    /** A seed as typed or pasted: 1 to 8 of 0 to 9 and A to F, spaces and a leading # or 0x left out; 0 when it isn't one. */
    public static int seed(String typed) {
        String t = typed.trim();
        if (t.startsWith("#")) t = t.substring(1);
        if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2);
        if (!t.matches("[0-9a-fA-F]{1,8}")) return 0;
        return (int) Long.parseLong(t, 16);
    }

    /** Any seed but 0. */
    public static int newSeed() {
        SecureRandom random = new SecureRandom();
        int seed;
        do {
            seed = random.nextInt();
        } while (seed == 0);
        return seed;
    }

    /** The strength of a part, counted from 0; -1 while it is off. A part without strengths has 0 while on. */
    public int strength(RandoPart part) {
        int n = parts.getOrDefault(part.key(), 0);
        return n <= 0 ? -1 : Math.min(n - 1, Math.max(0, part.strengths().size() - 1));
    }

    /** Whether any part was ever switched on or off: till then the first switching on chooses them. */
    public boolean untouched() {
        return parts.isEmpty();
    }

    /** Whether the part is chosen, whatever the switch says. */
    public boolean has(RandoPart part) {
        return strength(part) >= 0;
    }

    /** Whether the game is changed by it: on, and the part chosen. */
    boolean does(RandoPart part) {
        return on && has(part);
    }

    /** How far a part of a "±N%" strength may vary; 0 while it does nothing. */
    double range(RandoPart part) {
        if (!does(part) || part.strengths().isEmpty()) return 0;
        String s = part.strengths().get(strength(part));
        return Integer.parseInt(s.substring(1, s.length() - 1)) / 100.0;
    }

    /** Whether the game is changed by it at all. */
    public boolean any(List<RandoPart> known) {
        return on && known.stream().anyMatch(this::has);
    }

    /** The run's rules; where none were noted, the first ones, which every run before them went by. */
    public int rules() {
        return rules == 0 ? RandoVersions.FIRST : rules;
    }

    /** What is noted; 0 for none. */
    public int notedRules() {
        return rules;
    }

    public RandoChoices withRules(int now) {
        return new RandoChoices(on, seed, parts, now);
    }

    public RandoChoices withSwitch(boolean now) {
        return new RandoChoices(now, seed, parts, rules);
    }

    public RandoChoices withSeed(int now) {
        return new RandoChoices(on, now, parts, rules);
    }

    /** @param strength counted from 0; -1 switches the part off and keeps the strength it had */
    public RandoChoices withPart(RandoPart part, int strength) {
        Map<String, Integer> now = new LinkedHashMap<>(parts);
        int had = Math.abs(now.getOrDefault(part.key(), 1));
        now.put(part.key(), strength < 0 ? -had : strength + 1);
        return new RandoChoices(on, seed, now, rules);
    }
}
