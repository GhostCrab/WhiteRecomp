// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * What the Metrics display says: from the readings, the game's frame times and the Player's choice, the items to show in order, each
 * with its label, its value and its state. The shell only draws them (app/.../MetricsView.java), over the running game
 * (app/.../MetricsOverlay.java), and whatever else shows the same: the second screen's page, later.
 *
 * <p>The frame rate is the Dock's (DeviceMetrics), so the two agree. The graph has a bar for each of the last frames: its state
 * is its time against the middle one of them, so a game that runs at 30 aims at 33 ms. The frame times come from the Build's own
 * hook (game-hooks/frames.c), by the game's clock, which leaves the Dock's pauses out.
 */
public final class MetricsDisplay {
    private MetricsDisplay() {}

    /** What can be shown, in the order it is shown in. */
    public enum Item { FPS, GRAPH }

    /** How much of it the Player picked (the option "Show", OptionsTable). */
    public enum Level {
        OFF("off", "Off", Collections.emptyList()),
        MINIMAL("minimal", "Minimal", Arrays.asList(Item.FPS, Item.GRAPH));

        /** As ff13.cfg has it. */
        public final String id;
        public final String label;
        private final List<Item> items;

        Level(String id, String label, List<Item> items) {
            this.id = id;
            this.label = label;
            this.items = items;
        }

        static Level of(String id) {
            return Arrays.stream(values()).filter(level -> level.id.equals(id)).findFirst().orElse(OFF);
        }
    }

    /** The Player's choice of what to see. */
    public record Choice(Level level) {
        public boolean shown() {
            return level != Level.OFF;
        }
    }

    /** How a number stands: it is drawn so. */
    public enum State { FINE, WARNING, BAD }

    /**
     * One frame in the graph.
     *
     * @param height from 0 to 1, full from twice the middle frame time
     */
    public record Bar(float height, State state) {}

    /**
     * One item as it is shown.
     *
     * @param label empty for the graph, as is its value
     * @param bars the graph's, the oldest first; empty for every other item
     */
    public record Entry(Item item, String label, String value, State state, List<Bar> bars) {}

    /** How many frames the graph and what goes by it look back on. */
    private static final int FRAMES = 512;
    /** Microseconds. A longer gap is no frame but the App having been away (Home): the game's clock goes on then. */
    private static final long GAP = 1_000_000;

    /** The choice the file has; off when it has none, or one this App doesn't know. */
    public static Choice choice(OptionsTable.ConfigFile file) throws IOException {
        return new Choice(Level.of(OptionsTable.METRICS_SHOW.in(new RuntimeConfig(file.read())).id()));
    }

    /**
     * The items of that choice for which there is something to show, in order.
     *
     * @param intervals the last frames' times in microseconds, the oldest first; null when the game doesn't tell them
     */
    public static List<Entry> entries(Choice choice, DeviceMetrics.Readings readings, long[] intervals) {
        List<Entry> entries = new ArrayList<>();
        for (Item item : choice.level().items) {
            switch (item) {
                case FPS:
                    DeviceMetrics.Rate rate = readings.frames() == null ? null : DeviceMetrics.rate(readings.frames());
                    if (rate != null) entries.add(new Entry(item, "FPS", Long.toString(Math.round(rate.fps())), State.FINE, Collections.emptyList()));
                    break;
                case GRAPH:
                    List<Bar> bars = bars(intervals);
                    if (!bars.isEmpty()) entries.add(new Entry(item, "", "", State.FINE, bars));
                    break;
                default:
                    throw new AssertionError(item);
            }
        }
        return Collections.unmodifiableList(entries);
    }

    private static List<Bar> bars(long[] intervals) {
        if (intervals == null) return Collections.emptyList();
        long[] kept = new long[Math.min(FRAMES, intervals.length)];
        int count = 0;
        for (int i = intervals.length - 1; i >= 0 && count < kept.length; i--) {
            if (intervals[i] <= GAP) kept[kept.length - ++count] = intervals[i];
        }
        kept = Arrays.copyOfRange(kept, kept.length - count, kept.length);
        double middle = middle(kept);
        List<Bar> bars = new ArrayList<>(count);
        for (long time : kept) {
            State state = time >= 2 * middle && middle > 0 ? State.BAD : time > 1.15 * middle ? State.WARNING : State.FINE;
            bars.add(new Bar(middle > 0 ? (float) Math.min(1, time / (2 * middle)) : 0, state));
        }
        return Collections.unmodifiableList(bars);
    }

    private static double middle(long[] times) {
        if (times.length == 0) return 0;
        long[] sorted = times.clone();
        Arrays.sort(sorted);
        return (sorted[(sorted.length - 1) / 2] + sorted[sorted.length / 2]) / 2.0;
    }

    /**
     * The bars for a graph that has room for {@code count} only: neighbours share one, which is as high and as bad as the worst
     * of them, so that a single hitch still shows.
     */
    public static List<Bar> columns(List<Bar> bars, int count) {
        if (bars.size() <= count || count <= 0) return bars;
        List<Bar> columns = new ArrayList<>(count);
        for (int column = 0; column < count; column++) {
            float height = 0;
            State state = State.FINE;
            for (Bar bar : bars.subList(column * bars.size() / count, (column + 1) * bars.size() / count)) {
                height = Math.max(height, bar.height());
                if (bar.state().compareTo(state) > 0) state = bar.state();
            }
            columns.add(new Bar(height, state));
        }
        return columns;
    }
}
