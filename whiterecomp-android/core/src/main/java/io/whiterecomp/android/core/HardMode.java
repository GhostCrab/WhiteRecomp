// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Hard Mode: what HARD on the game's title changes. The Runtime does it by itself (ovr_game.c, hard_frame), in memory, for a
 * game begun with HARD; the App only says which changes, in ff13.cfg's {@code XRC_HARD}: eight numbers, the seven here and
 * an eighth that the Runtime has and Upstream's launcher doesn't offer, always 0. The changes, their strengths and the
 * ready-made choices are those of Upstream's launcher (mods.odin, HARD_MODS and HARD_PRESETS); docs/upstream-touchpoints.md
 * has what to compare on an upgrade.
 *
 * <p>With the line missing, or every change off, the Runtime does what the choice "Hard" does. So "Hard" is written as no
 * line at all, and all off can't be chosen as a choice of its own.
 */
public final class HardMode implements Mod {
    /** One of the seven changes, with the words for each of its strengths, the first of them "Off". */
    public record Change(String name, String note, List<String> choices) {}

    /** A ready-made choice: a strength for each change, and what they come to in words. */
    public record Preset(String name, String note, List<Integer> values) {}

    /** The word for a set of strengths that no ready-made choice has; it isn't one that can be chosen. */
    public static final String CUSTOM = "Custom";

    static final String KEY = "XRC_HARD";

    public static final List<Change> CHANGES = Arrays.asList(
            new Change("Faster enemy ATB", "Enemies act more often.", Arrays.asList("Off", "+30%", "+50%")),
            new Change("Chain bonus limit", "Chains stop at 600%, not at 999.9%. A stagger adds 60%, not 100%.",
                    Arrays.asList("Off", "600%")),
            new Change("Enemy HP", "+50% is mostly for weak enemies. +75% gives strong ones more too.",
                    Arrays.asList("Off", "+50%", "+75%")),
            new Change("Enemy Strength and Magic", "The stronger of the two grows. Where they are alike, both do, a bit less.",
                    Arrays.asList("Off", "+20%", "+35%")),
            new Change("Enemy stagger gauge", "Your attacks fill it half as much.",
                    Arrays.asList("Off", "Half")),
            new Change("Stagger time", "At most 33.75 seconds instead of 45.", Arrays.asList("Off", "-25%")),
            new Change("Vercingetorix and Poison", "In Mission 64 he resists Poison more.",
                    Arrays.asList("Off", "On")));

    public static final List<Preset> PRESETS = Arrays.asList(
            new Preset("Harder Normal", "Enemies act 30% more often, weak ones have more HP, and chains stop at 600%.", Arrays.asList(1, 1, 1, 0, 0, 0, 0)),
            new Preset("Easy Hard", "The same as Harder Normal, and enemies hit 20% harder.", Arrays.asList(1, 1, 1, 1, 0, 0, 0)),
            new Preset("Hard", "Enemies act 50% more often, have more HP and hit 20% harder. Chains stop at 600%, and staggers are shorter.", Arrays.asList(2, 1, 2, 1, 0, 1, 0)),
            new Preset("Everything", "All seven changes at their strongest.", Arrays.asList(2, 1, 2, 2, 1, 1, 1)));

    /** What the Runtime does without a line. */
    public static final Preset STANDARD = PRESETS.get(2);

    private final OptionsTable.ConfigFile file;

    public HardMode(OptionsTable.ConfigFile file) {
        this.file = file;
    }

    @Override
    public String name() {
        return "Hard Mode";
    }

    @Override
    public String summary() {
        return "What HARD on the title makes harder.";
    }

    /** HARD is on the title whatever is chosen. */
    @Override
    public boolean on() {
        return true;
    }

    /** The strength of each change, as the game would take them now. */
    public int[] changes() throws IOException {
        return read(new RuntimeConfig(file.read()));
    }

    /** The name of the ready-made choice that has these strengths, or {@link #CUSTOM}. */
    public String preset() throws IOException {
        int[] now = changes();
        return PRESETS.stream().filter(preset -> Arrays.equals(values(preset), now)).map(Preset::name).findFirst().orElse(CUSTOM);
    }

    /** @return false when a game runs: then nothing was written */
    public boolean choosePreset(String name) throws IOException {
        Preset preset = PRESETS.stream().filter(p -> p.name().equals(name)).findFirst().orElse(null);
        return preset != null && write(values(preset));
    }

    /** Whether it is the only change that is on: turned off, HARD is back to the ready-made choice "Hard". */
    public boolean isLast(int change) throws IOException {
        int[] values = changes();
        return values[change] != 0 && Arrays.stream(values).filter(v -> v != 0).count() == 1;
    }

    /**
     * Sets one change to one of its strengths.
     *
     * @return false when a game runs: then nothing was written
     */
    public boolean choose(int change, int strength) throws IOException {
        int[] values = changes();
        values[change] = strength;
        return write(values);
    }

    private boolean write(int[] values) throws IOException {
        if (file.gameRuns()) return false;
        String before = file.read();
        RuntimeConfig config = new RuntimeConfig(before);
        boolean allOff = Arrays.stream(values).allMatch(v -> v == 0);
        if (allOff || Arrays.equals(values, values(STANDARD))) {
            config.remove(KEY);
        } else {
            StringBuilder line = new StringBuilder();
            for (int value : values) line.append(value).append(',');
            config.set(KEY, line.append('0').toString()); // (the eighth, which the App doesn't offer)
        }
        if (!config.text().equals(before)) file.write(config.text());
        return true;
    }

    /** As the Runtime's hard_opts reads it: C's atoi for each, held within what it has; nothing on at all means "Hard". */
    private static int[] read(RuntimeConfig config) {
        String line = config.get(KEY);
        int[] values = new int[CHANGES.size()];
        boolean any = false;
        if (line != null) {
            String[] parts = line.split(",", -1);
            for (int i = 0; i < values.length && i < parts.length; i++) {
                values[i] = Math.max(0, Math.min(CHANGES.get(i).choices().size() - 1, OptionLines.number(parts[i])));
                any |= values[i] != 0;
            }
        }
        return any ? values : values(STANDARD);
    }

    private static int[] values(Preset preset) {
        return preset.values().stream().mapToInt(Integer::intValue).toArray();
    }
}
