// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.DeviceMetrics.Reading;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What the Metrics display says: from the readings, the game's frame times and the Player's choice, the items to show in order, each
 * with its label, its value and its state. The shell only draws them (app/.../MetricsView.java), over the running game
 * (app/.../MetricsOverlay.java), and whatever else shows the same: the second screen's page, later. {@link Feed} says when what
 * is read, so that the shell asks a device for no more than is shown.
 *
 * <p>The numbers are the Dock's (DeviceMetrics), so the two agree. The graph has a bar for each of the last frames: its state
 * is its time against the middle one of them, so a game that runs at 30 aims at 33 ms. The frame times come from the Build's own
 * hook (game-hooks/frames.c), by the game's clock, which leaves the Dock's pauses out.
 */
public final class MetricsDisplay {
    private MetricsDisplay() {}

    /** What can be shown, in the order it is shown in. */
    public enum Item {
        FPS(Reading.FRAMES), GRAPH, LOW, FRAME_TIME(Reading.FRAMES), GPU(Reading.GPU), CPU(Reading.CLOCKS), TEMPERATURE(Reading.TEMPERATURE),
        POWER(Reading.POWER), BATTERY(Reading.BATTERY),
        /** Two rows: the game's own and the device's. */
        MEMORY(Reading.GAME_MEMORY, Reading.MEMORY),
        DRIVER(Reading.DRIVER);

        private final Reading[] reads;

        Item(Reading... reads) {
            this.reads = reads;
        }

        /** Whether it is made of the frames' times. */
        private boolean ofTheFramesTimes() {
            return this == GRAPH || this == LOW;
        }
    }

    /** How much of it the Player picked (the option "Show", OptionsTable). */
    public enum Level {
        OFF("off", "Off", Collections.emptyList()),
        MINIMAL("minimal", "Minimal", Arrays.asList(Item.FPS, Item.GRAPH)),
        NORMAL("normal", "Normal", Arrays.asList(Item.FPS, Item.GRAPH, Item.LOW, Item.FRAME_TIME, Item.TEMPERATURE, Item.POWER, Item.BATTERY)),
        FULL("full", "Full", Arrays.asList(Item.values()));

        /** As ff13.cfg has it. */
        public final String id;
        public final String label;
        private final List<Item> items;

        Level(String id, String label, List<Item> items) {
            this.id = id;
            this.label = label;
            this.items = items;
        }

        /** What a press of the button makes of it (ButtonMap): one on through these, and to off from any other, as Custom is. */
        Level next() {
            switch (this) {
                case OFF: return MINIMAL;
                case MINIMAL: return NORMAL;
                case NORMAL: return FULL;
                default: return OFF;
            }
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

        /** In the order they are shown in. */
        public List<Item> items() {
            return level.items;
        }

        /** What a device and its game are to be asked for, the frames' times aside. */
        public Set<Reading> readings() {
            Set<Reading> readings = EnumSet.noneOf(Reading.class);
            for (Item item : items()) Collections.addAll(readings, item.reads);
            return readings;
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
     * One row of an item as it is shown.
     *
     * @param label empty for the graph, as is its value; the driver's is its name, which says what it is, with no value
     * @param bars the graph's, the oldest first; empty for every other item
     */
    public record Entry(Item item, String label, String value, State state, List<Bar> bars) {}

    /** How many frames the graph and what goes by it look back on. */
    private static final int FRAMES = 512;
    /** Microseconds. A longer gap is no frame but the App having been away (Home): the game's clock goes on then. */
    private static final long GAP = 1_000_000;
    /** The 1% low is of this many frames at least: with fewer it is the worst one. */
    private static final int ENOUGH = 100;
    /** Degrees: the processor's, then the battery's. */
    private static final int CHIP_WARM = 70, CHIP_HOT = 80, BATTERY_WARM = 42, BATTERY_HOT = 45;
    /** The share of the device's memory in use. */
    private static final double MEMORY_FULL = 0.85;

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
        DeviceMetrics.Rate rate = readings.frames() == null ? null : DeviceMetrics.rate(readings.frames());
        DeviceMetrics.Battery battery = readings.battery();
        long[] kept = frames(intervals);
        for (Item item : choice.items()) {
            switch (item) {
                case FPS:
                    if (rate != null) add(entries, item, "FPS", Long.toString(Math.round(rate.fps())), State.FINE);
                    break;
                case GRAPH:
                    if (kept.length > 0) entries.add(new Entry(item, "", "", State.FINE, bars(kept)));
                    break;
                case LOW:
                    if (kept.length >= ENOUGH) add(entries, item, "1% low", Long.toString(Math.round(onePercentLow(kept))), State.FINE);
                    break;
                case FRAME_TIME:
                    if (rate != null) add(entries, item, "Frame", DeviceMetrics.number(rate.frame()) + " ms", State.FINE);
                    break;
                case GPU:
                    add(entries, item, "GPU", gpu(readings.gpu()), State.FINE);
                    break;
                case CPU:
                    add(entries, item, "CPU", DeviceMetrics.clocks(readings.cores()), State.FINE);
                    break;
                case TEMPERATURE:
                    double chip = DeviceMetrics.hottestDegrees(readings.processorSensors());
                    if (chip > 0) add(entries, item, "Temp", DeviceMetrics.degrees(chip), state(chip, CHIP_WARM, CHIP_HOT));
                    break;
                case POWER:
                    if (battery != null) add(entries, item, "Power", DeviceMetrics.power(battery), State.FINE);
                    break;
                case BATTERY:
                    if (battery != null) addBattery(entries, battery);
                    break;
                case MEMORY:
                    addMemory(entries, readings.gameMemory(), readings.memory());
                    break;
                case DRIVER:
                    if (readings.driver() != null) entries.add(new Entry(item, readings.driver(), "", State.FINE, Collections.emptyList()));
                    break;
                default:
                    throw new AssertionError(item);
            }
        }
        return Collections.unmodifiableList(entries);
    }

    private static void add(List<Entry> entries, Item item, String label, String value, State state) {
        if (!value.isEmpty()) entries.add(new Entry(item, label, value, state, Collections.emptyList()));
    }

    /** Of the number as it is shown, so that a "70" is never in the color of a 69. */
    private static State state(double degrees, int warm, int hot) {
        long shown = Math.round(degrees);
        return shown >= hot ? State.BAD : shown >= warm ? State.WARNING : State.FINE;
    }

    private static String gpu(DeviceMetrics.Gpu gpu) {
        List<String> parts = new ArrayList<>();
        if (gpu != null && gpu.percent() != null) parts.add(gpu.percent() + "%");
        if (gpu != null && gpu.hertz() != null) parts.add(Math.round(gpu.hertz() / 1e6) + " MHz");
        return String.join(" ", parts);
    }

    /** The level; the battery's temperature goes with it only when that is what is wrong. */
    private static void addBattery(List<Entry> entries, DeviceMetrics.Battery battery) {
        List<String> parts = new ArrayList<>();
        Integer tenths = battery.tenthsOfDegree();
        State state = tenths == null ? State.FINE : state(tenths / 10.0, BATTERY_WARM, BATTERY_HOT);
        if (state != State.FINE) parts.add(DeviceMetrics.degrees(tenths / 10.0));
        if (battery.percent() != null) parts.add(battery.percent() + "%");
        add(entries, Item.BATTERY, "Battery", String.join(" · ", parts), state);
    }

    private static void addMemory(List<Entry> entries, Long game, DeviceMetrics.Memory device) {
        if (game != null) add(entries, Item.MEMORY, "Game", DeviceMetrics.number(game / DeviceMetrics.GB) + " GB", State.FINE);
        if (device == null || device.total() <= 0) return;
        long used = device.total() - device.available();
        State state = device.low() ? State.BAD : used >= MEMORY_FULL * device.total() ? State.WARNING : State.FINE;
        add(entries, Item.MEMORY, "Memory", DeviceMetrics.number(used / DeviceMetrics.GB) + " / " + DeviceMetrics.number(device.total() / DeviceMetrics.GB) + " GB", state);
    }

    /** The frame rate at the frame time that 99 of 100 frames stay under. */
    private static double onePercentLow(long[] times) {
        long[] sorted = times.clone();
        Arrays.sort(sorted);
        return 1e6 / Math.max(1, sorted[(sorted.length * 99 + 99) / 100 - 1]);
    }

    /** The last frames' times, the oldest first, without the gaps that are no frames. */
    private static long[] frames(long[] intervals) {
        if (intervals == null) return new long[0];
        long[] kept = new long[Math.min(FRAMES, intervals.length)];
        int count = 0;
        for (int i = intervals.length - 1; i >= 0 && count < kept.length; i--) {
            if (intervals[i] <= GAP) kept[kept.length - ++count] = intervals[i];
        }
        return Arrays.copyOfRange(kept, kept.length - count, kept.length);
    }

    private static List<Bar> bars(long[] kept) {
        int count = kept.length;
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
     * What the display says as time goes on, a {@link #next} every {@link #TICK_MS}: the graph with each, the numbers twice a
     * second, and temperature, battery and the driver (which the Runtime may not have said yet) every two seconds. One for
     * each choice, asked on one thread.
     */
    public static final class Feed {
        /** The device and the running game. */
        public interface Source {
            /** Those of the readings asked for, the others left as not known. */
            DeviceMetrics.Readings read(Set<Reading> wanted);

            /** The last frames' times in microseconds, the oldest first; null when the game doesn't tell them. */
            long[] intervals();
        }

        public static final int TICK_MS = 250;
        private static final int NUMBERS = 2, SLOW = 8; // (every so many ticks)

        private final Choice choice;
        private final Source source;
        private final boolean graphed;
        private int tick;
        private DeviceMetrics.Readings slow; // (as last read, for the numbers between)
        private DeviceMetrics.Readings readings;
        private List<Entry> shown = Collections.emptyList();

        public Feed(Choice choice, Source source) {
            this.choice = choice;
            this.source = source;
            graphed = choice.items().stream().anyMatch(Item::ofTheFramesTimes);
        }

        /** What is to be shown now. */
        public List<Entry> next() {
            if (!choice.shown()) return Collections.emptyList();
            int now = tick;
            tick = (tick + 1) % SLOW;
            if (now % NUMBERS != 0) {
                shown = withTheGraph(shown, entries(choice, readings, graphed ? source.intervals() : null));
                return shown;
            }
            Set<Reading> wanted = choice.readings();
            if (now != 0) wanted.removeAll(EnumSet.of(Reading.TEMPERATURE, Reading.BATTERY, Reading.DRIVER));
            DeviceMetrics.Readings read = source.read(wanted);
            if (now == 0) slow = read;
            readings = withTheSlow(read, slow);
            shown = entries(choice, readings, graphed ? source.intervals() : null);
            return shown;
        }

        /** Those, with the slow ones as they were last read. */
        private static DeviceMetrics.Readings withTheSlow(DeviceMetrics.Readings read, DeviceMetrics.Readings slow) {
            DeviceMetrics.Battery power = read.battery(), level = slow.battery();
            DeviceMetrics.Battery battery = power == null && level == null ? null
                    : new DeviceMetrics.Battery(level == null ? null : level.percent(), level == null ? null : level.tenthsOfDegree(),
                            power == null ? null : power.milliVolts(), power == null ? null : power.current(), power != null && power.pluggedIn());
            return new DeviceMetrics.Readings(read.frames(), battery, slow.processorSensors(), read.cores(), read.memory(), read.gpu(),
                    read.gameMemory(), slow.driver());
        }

        /** The numbers as they were, with the graph as it is now. */
        private List<Entry> withTheGraph(List<Entry> numbers, List<Entry> now) {
            List<Entry> mixed = new ArrayList<>();
            for (Item item : choice.items()) {
                for (Entry entry : item == Item.GRAPH ? now : numbers) {
                    if (entry.item() == item) mixed.add(entry);
                }
            }
            return Collections.unmodifiableList(mixed);
        }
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
