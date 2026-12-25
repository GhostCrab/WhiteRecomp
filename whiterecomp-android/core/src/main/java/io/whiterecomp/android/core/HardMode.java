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

    /** A ready-made choice: a strength for each change. */
    public record Preset(String name, List<Integer> values) {}

    /** The word for a set of strengths that no ready-made choice has; it isn't one that can be chosen. */
    public static final String CUSTOM = "Custom";

    static final String KEY = "XRC_HARD";

    public static final List<Change> CHANGES = Arrays.asList(
            new Change("Faster enemy ATB", "Enemies' ATB gauges fill faster, so they act more often.", Arrays.asList("Off", "+30%", "+50%")),
            new Change("Chain bonus limit", "The chain gauge stops at 600% instead of 999.9%, and a stagger adds 60% instead of 100%.",
                    Arrays.asList("Off", "600%")),
            new Change("Enemy HP", "Mostly weak enemies get more HP. Option 2 gives the strong ones more too.",
                    Arrays.asList("Off", "+50% (Option 1)", "+75% (Option 2)")),
            new Change("Enemy Strength and Magic", "Each enemy's stronger stat grows. Balanced enemies get a bit less in both.",
                    Arrays.asList("Off", "+20% (Option 1)", "+35% (Option 2)")),
            new Change("Enemy stagger gauge", "Each attack fills an enemy's stagger gauge half as much, so staggers take longer.",
                    Arrays.asList("Off", "Half gain")),
            new Change("Stagger time", "A stagger lasts at most 33.75 seconds instead of 45.", Arrays.asList("Off", "-25%")),
            new Change("Vercingetorix and Poison", "Mission 64's Vercingetorix resists Poison more, but isn't immune.",
                    Arrays.asList("Off", "More resistant")));

    public static final List<Preset> PRESETS = Arrays.asList(
            new Preset("Harder Normal", Arrays.asList(1, 1, 1, 0, 0, 0, 0)),
            new Preset("Easy Hard", Arrays.asList(1, 1, 1, 1, 0, 0, 0)),
            new Preset("Hard", Arrays.asList(2, 1, 2, 1, 0, 1, 0)),
            new Preset("Everything", Arrays.asList(2, 1, 2, 2, 1, 1, 1)));

    private static final Preset STANDARD = PRESETS.get(2);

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
        return "Choose what HARD on the game's title makes harder.";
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
