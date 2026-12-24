// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Option.Group;
import io.whiterecomp.android.core.Option.Value;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The Companion's page "Actions": the speed its switch uses, each booster, Pause and Options, and what a tap on each does
 * (app/.../ActionsPage.java draws it). The speed and the boosters are the options' own, by the same path as the Dock's options
 * page (PlayingOptions.java), so a change counts at once and for the next game, and one made elsewhere is shown here. Pause and
 * Options are the Companion's (Companion.java).
 *
 * <p>All its methods are for the App's main thread.
 */
public final class QuickActions {
    /** A speed the switch can use, as "4x". */
    public record Speed(Value value, boolean picked) {}

    /** A booster's switch: a tap goes to its next value. {@code lit} is any but its own at the start. */
    public record Booster(Option option, String state, boolean lit) {}

    /**
     * @param usable false for a game Built before the Companion, of which the page says that a new Build is needed; nothing else is read
     * @param speeds every speed above 1x, the slowest first; with 1x in the options, 2x is picked, which the switch uses then
     */
    public record Shown(boolean usable, List<Speed> speeds, List<Booster> boosters, boolean paused) {}

    private static final String NORMAL = "1", UNPICKED = "2";

    private final Companion companion;
    private final PlayingOptions playing;

    public QuickActions(Companion companion, PlayingOptions playing) {
        this.companion = companion;
        this.playing = playing;
    }

    public Shown shown() throws IOException {
        if (!companion.bar().switches()) return new Shown(false, Collections.emptyList(), Collections.emptyList(), false);
        Map<Option, Value> values = playing.read();
        String speed = values.get(OptionsTable.GAME_SPEED).id();
        if (speed.equals(NORMAL)) speed = UNPICKED;
        List<Speed> speeds = new ArrayList<>();
        for (Value value : OptionsTable.GAME_SPEED.values()) {
            if (!value.id().equals(NORMAL)) speeds.add(new Speed(value, value.id().equals(speed)));
        }
        List<Booster> boosters = new ArrayList<>();
        values.forEach((option, value) -> {
            if (isBooster(option)) boosters.add(new Booster(option, value.label(), !value.equals(option.standard())));
        });
        return new Shown(true, speeds, boosters, companion.paused());
    }

    public void pickSpeed(Value value) throws IOException {
        if (companion.takesTaps()) playing.pickSwitchSpeed(value);
    }

    /** One slower or faster than the one picked; nothing beyond either end. */
    public void stepSpeed(int by) throws IOException {
        List<Speed> speeds = shown().speeds();
        for (int i = 0; i < speeds.size(); i++) {
            if (!speeds.get(i).picked()) continue;
            int to = Math.max(0, Math.min(speeds.size() - 1, i + by));
            if (to != i) pickSpeed(speeds.get(to).value());
            return;
        }
    }

    public void tapBooster(Option option) throws IOException {
        if (!companion.takesTaps() || !isBooster(option)) return;
        List<Value> values = option.values();
        int next = (values.indexOf(playing.read().get(option)) + 1) % values.size(); // (one that isn't listed goes to the first)
        playing.choose(option, values.get(next));
    }

    public void tapPause() {
        companion.tapPause();
    }

    public void tapOptions() {
        companion.tapOptions();
    }

    /** The switch "Boosters" and the game speed are none: only a booster's state is the running game's to tell. */
    private static boolean isBooster(Option option) {
        return option.group() == Group.BOOSTERS && option.runningKey() != null;
    }
}
