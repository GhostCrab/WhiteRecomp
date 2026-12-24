// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.DeviceMetrics.Reading;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * What the Metrics display says: from the readings, the game's frame times and the Player's choice, the items to show in order, each
 * with its label, its value and its state, and in which of the six places it stands. It is a table of rows or a pill, one short line, which warns by itself: what gets warm
 * or full is in it at a level that leaves it out, and goes again once it is clearly over. The shell only draws them
 * (app/.../MetricsView.java), over the running game (app/.../MetricsOverlay.java), and whatever else shows the same: the second
 * screen's page, later. {@link Feed} says when what is read, so that the shell asks a device for no more than is shown.
 *
 * <p>The numbers are the Dock's (DeviceMetrics), so the two agree. The graph has a bar for each of the last frames: its state
 * is its time against the middle one of them, so a game that runs at 30 aims at 33 ms. The frame times come from the Build's own
 * hook (game-hooks/frames.c), by the game's clock, which leaves the Dock's pauses out.
 */
public final class MetricsDisplay {
    private MetricsDisplay() {}

    /** What can be shown, in the order it is shown in. */
    public enum Item {
        FPS("fps", "FPS", Reading.FRAMES), GRAPH("graph", "Graph"), LOW("low", "1% low"), FRAME_TIME("frametime", "Frame time", Reading.FRAMES),
        GPU("gpu", "GPU", Reading.GPU), CPU("cpu", "CPU", Reading.CLOCKS), TEMPERATURE("temperature", "Temperature", Reading.TEMPERATURE),
        POWER("power", "Power", Reading.POWER), BATTERY("battery", "Battery", Reading.BATTERY),
        /** Two rows: the game's own and the device's. */
        MEMORY("memory", "Memory", Reading.GAME_MEMORY, Reading.MEMORY),
        DRIVER("driver", "Driver", Reading.DRIVER);

        /** As ff13.cfg has it, and the word on its switch in Custom. */
        public final String id;
        public final String label;
        private final Reading[] reads;

        Item(String id, String label, Reading... reads) {
            this.id = id;
            this.label = label;
            this.reads = reads;
        }

        /** Whether it is made of the frames' times. */
        private boolean ofTheFramesTimes() {
            return this == GRAPH || this == LOW;
        }
    }

    /** Which of the two ways it looks (the option "Style", OptionsTable). */
    public enum Style {
        TABLE("table", "Table"),
        PILL("pill", "Pill");

        /** As ff13.cfg has it. */
        public final String id;
        public final String label;

        Style(String id, String label) {
            this.id = id;
            this.label = label;
        }

        /** The items this style has a form for, in the order it shows them: the others can't be picked for it. */
        public List<Item> items() {
            return this == PILL ? PILL_ORDER : Collections.unmodifiableList(Arrays.asList(Item.values()));
        }

        static Style of(String id) {
            return Arrays.stream(values()).filter(style -> style.id.equals(id)).findFirst().orElse(TABLE);
        }
    }

    private static final List<Item> PILL_ORDER = Collections.unmodifiableList(
            Arrays.asList(Item.FPS, Item.GRAPH, Item.LOW, Item.TEMPERATURE, Item.BATTERY, Item.POWER, Item.MEMORY));
    /** What the pill shows at any level once it isn't fine. */
    private static final Set<Item> WARNS = Collections.unmodifiableSet(EnumSet.of(Item.TEMPERATURE, Item.BATTERY, Item.MEMORY));

    /** How much of it the Player picked (the option "Show", OptionsTable). */
    public enum Level {
        OFF("off", "Off", Collections.emptyList(), Collections.emptyList()),
        MINIMAL("minimal", "Minimal", Arrays.asList(Item.FPS, Item.GRAPH), Arrays.asList(Item.FPS)),
        NORMAL("normal", "Normal", Arrays.asList(Item.FPS, Item.GRAPH, Item.LOW, Item.FRAME_TIME, Item.TEMPERATURE, Item.POWER, Item.BATTERY),
                Arrays.asList(Item.FPS, Item.TEMPERATURE)),
        FULL("full", "Full", Arrays.asList(Item.values()), PILL_ORDER),
        /** The Player's own set of items ({@link Choice#own}). */
        CUSTOM("custom", "Custom", Collections.emptyList(), Collections.emptyList());

        /** As ff13.cfg has it. */
        public final String id;
        public final String label;
        private final List<Item> table, pill;

        Level(String id, String label, List<Item> table, List<Item> pill) {
            this.id = id;
            this.label = label;
            this.table = table;
            this.pill = pill;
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

    /** Which of the six places it stands in (the option "Place"). */
    public enum Place {
        TOP_LEFT("top-left", "Top left"), TOP_MIDDLE("top-middle", "Top middle"), TOP_RIGHT("top-right", "Top right"),
        BOTTOM_LEFT("bottom-left", "Bottom left"), BOTTOM_MIDDLE("bottom-middle", "Bottom middle"), BOTTOM_RIGHT("bottom-right", "Bottom right");

        /** As ff13.cfg has it. */
        public final String id;
        public final String label;

        Place(String id, String label) {
            this.id = id;
            this.label = label;
        }

        static Place of(String id) {
            return Arrays.stream(values()).filter(place -> place.id.equals(id)).findFirst().orElse(TOP_RIGHT);
        }

        public boolean top() {
            return this == TOP_LEFT || this == TOP_MIDDLE || this == TOP_RIGHT;
        }

        /** -1 at the left, 0 in the middle, 1 at the right. */
        public int side() {
            return ordinal() % 3 - 1;
        }

        /**
         * How far from its own edges it stands, clear of the screen's rounded corner and cutout on its side. In the middle it is
         * centered, far from both corners.
         *
         * @param margin what it keeps of each edge anyway
         * @param cornerRadius that of the screen's corner there
         */
        public Offset offset(int margin, int cutLeft, int cutTop, int cutRight, int cutBottom, int cornerRadius) {
            int y = Math.max(margin, top() ? cutTop : cutBottom);
            if (side() == 0) return new Offset(0, y);
            int x = Math.max(margin, side() < 0 ? cutLeft : cutRight);
            int inside = (int) Math.ceil(cornerRadius * 0.3); // (a rectangle's corner is inside the arc from 0.3 of the radius on, both ways)
            return new Offset(Math.max(x, inside), Math.max(y, inside));
        }
    }

    /** From the left or right edge (0 in the middle), and from the top or bottom one. */
    public record Offset(int x, int y) {}

    /** What Custom shows while the file doesn't name its items. */
    static final Set<Item> OWN_BY_DEFAULT = Collections.unmodifiableSet(EnumSet.of(Item.FPS, Item.GRAPH));

    /**
     * The Player's choice of what to see.
     *
     * @param size of the display, in percent
     * @param own Custom's items
     */
    public record Choice(Style style, Level level, Place place, int size, Set<Item> own) {
        public Choice(Style style, Level level) {
            this(style, level, Place.TOP_RIGHT, 100, OWN_BY_DEFAULT);
        }

        /** Not with a table that Custom has emptied; a pill still has its warnings then. */
        public boolean shown() {
            return level != Level.OFF && (style == Style.PILL || !items().isEmpty());
        }

        /** Those of the level, or Custom's own as far as the style has them, in the order shown. A pill's warnings come beside them. */
        public List<Item> items() {
            if (level == Level.CUSTOM) return style.items().stream().filter(own::contains).collect(Collectors.toList());
            return style == Style.PILL ? level.pill : level.table;
        }

        /** What a device and its game are to be asked for, the frames' times aside. */
        public Set<Reading> readings() {
            Set<Reading> readings = EnumSet.noneOf(Reading.class);
            for (Item item : items()) Collections.addAll(readings, item.reads);
            if (style == Style.PILL && shown()) {
                for (Item item : WARNS) Collections.addAll(readings, item.reads);
                readings.remove(Reading.GAME_MEMORY); // (the pill has the device's memory alone)
            }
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
     * @param label empty for the graph, as is its value, and in the pill where the value needs no word: the shell has a sign for
     *     the temperature and the battery
     * @param unit what follows the value: the pill's frame rate has one, empty for every other
     * @param bars the graph's, the oldest first; empty for every other item
     */
    public record Entry(Item item, String label, String value, String unit, State state, List<Bar> bars) {}

    /** How many frames the graph and what goes by it look back on. */
    private static final int FRAMES = 512;
    /** Microseconds. A longer gap is no frame but the App having been away (Home): the game's clock goes on then. */
    private static final long GAP = 1_000_000;
    /** The 1% low is of this many frames at least: with fewer it is the worst one. */
    private static final int ENOUGH = 100;
    /** A frame is late past this many times the middle one's time. */
    private static final double LATE = 1.15;
    // Degrees. The processor's are its hottest sensor's, which this game holds between 86 and 96 °C in the field (the Thor Max,
    // ticket 46): a warning is past that, and bad where the maker begins to hold the CPU's cores back (108 °C there)
    private static final int CHIP_WARM = 100, CHIP_HOT = 108, BATTERY_WARM = 42, BATTERY_HOT = 45;
    /** The share of the device's memory in use. */
    private static final double MEMORY_FULL = 0.85;
    /** How far under its limit a pill's warning has to be to go: degrees, degrees and a share. */
    private static final int CHIP_CLEAR = 3, BATTERY_CLEAR = 1;
    private static final double MEMORY_CLEAR = 0.02;

    /** The share of the screen's width that the pill takes at most ({@link #fitting}). */
    public static final double PILL_WIDEST = 0.75;

    /** The choice the file has; off when it has none, or one this App doesn't know. */
    public static Choice choice(OptionsTable.ConfigFile file) throws IOException {
        return choice(new RuntimeConfig(file.read()));
    }

    /** The choice as the options page has it, whose values these are. */
    public static Choice choice(Map<Option, Option.Value> values) {
        return new Choice(Style.of(values.get(OptionsTable.METRICS_STYLE).id()), Level.of(values.get(OptionsTable.METRICS_SHOW).id()),
                Place.of(values.get(OptionsTable.METRICS_PLACE).id()), Integer.parseInt(values.get(OptionsTable.METRICS_SIZE).id()),
                OptionsTable.ownItems(values));
    }

    static Choice choice(RuntimeConfig config) {
        return new Choice(Style.of(OptionsTable.METRICS_STYLE.in(config).id()), Level.of(OptionsTable.METRICS_SHOW.in(config).id()),
                Place.of(OptionsTable.METRICS_PLACE.in(config).id()), Integer.parseInt(OptionsTable.METRICS_SIZE.in(config).id()),
                OptionsTable.ownItems(config));
    }

    /** As {@link #entries(Choice, DeviceMetrics.Readings, long[], List)}, with nothing shown before. */
    public static List<Entry> entries(Choice choice, DeviceMetrics.Readings readings, long[] intervals) {
        return entries(choice, readings, intervals, Collections.emptyList());
    }

    /**
     * The items of that choice for which there is something to show, in order; for the pill, those that warn as well.
     *
     * @param intervals the last frames' times in microseconds, the oldest first; null when the game doesn't tell them
     * @param before what was shown last: a pill's warning stays until it is clearly over, so that it doesn't flicker at its limit
     */
    public static List<Entry> entries(Choice choice, DeviceMetrics.Readings readings, long[] intervals, List<Entry> before) {
        if (!choice.shown()) return Collections.emptyList();
        boolean pill = choice.style() == Style.PILL;
        List<Entry> entries = new ArrayList<>();
        DeviceMetrics.Rate rate = readings.frames() == null ? null : DeviceMetrics.rate(readings.frames());
        DeviceMetrics.Battery battery = readings.battery();
        long[] kept = frames(intervals);
        for (Item item : choice.style().items()) {
            boolean picked = choice.items().contains(item);
            if (!picked && !(pill && WARNS.contains(item))) continue;
            State held = !pill ? State.FINE : before.stream().filter(e -> e.item() == item).map(Entry::state).findFirst().orElse(State.FINE);
            List<Entry> of = new ArrayList<>(2);
            switch (item) {
                case FPS:
                    if (rate == null) break;
                    String fps = Long.toString(Math.round(rate.fps()));
                    if (pill) of.add(new Entry(item, "", fps, "FPS", State.FINE, Collections.emptyList()));
                    else add(of, item, "FPS", fps, State.FINE);
                    break;
                case GRAPH:
                    if (kept.length > 0) of.add(new Entry(item, "", "", "", State.FINE, bars(kept)));
                    break;
                case LOW:
                    if (kept.length >= ENOUGH) add(of, item, "1% low", Long.toString(Math.round(onePercentLow(kept))), State.FINE);
                    break;
                case FRAME_TIME:
                    if (rate != null) add(of, item, "Frame", DeviceMetrics.number(rate.frame()) + " ms", State.FINE);
                    break;
                case GPU:
                    add(of, item, "GPU", gpu(readings.gpu()), State.FINE);
                    break;
                case CPU:
                    add(of, item, "CPU", DeviceMetrics.clocks(readings.cores()), State.FINE);
                    break;
                case TEMPERATURE:
                    double chip = DeviceMetrics.hottestDegrees(readings.processorSensors());
                    if (chip > 0) add(of, item, pill ? "" : "Temp", DeviceMetrics.degrees(chip), state(chip, CHIP_WARM, CHIP_HOT, CHIP_CLEAR, held));
                    break;
                case POWER:
                    // (the pill has no room to say that a charger is in)
                    if (battery != null && !(pill && battery.pluggedIn())) add(of, item, pill ? "" : "Power", DeviceMetrics.power(battery), State.FINE);
                    break;
                case BATTERY:
                    if (battery != null) addBattery(of, battery, pill, held);
                    break;
                case MEMORY:
                    if (!pill) addGameMemory(of, readings.gameMemory());
                    addMemory(of, readings.memory(), pill, held);
                    break;
                case DRIVER:
                    if (readings.driver() != null) add(of, item, "Driver", readings.driver(), State.FINE);
                    break;
                default:
                    throw new AssertionError(item);
            }
            for (Entry entry : of) {
                if (picked || entry.state() != State.FINE) entries.add(entry);
            }
        }
        return Collections.unmodifiableList(entries);
    }

    /** What the options page shows of that choice, with made-up numbers. */
    public static List<Entry> sample(Choice choice) {
        long gib = 1L << 30;
        long[] intervals = new long[FRAMES]; // (60 a second, a few late ones for the graph and the 1% low, one very late)
        Arrays.fill(intervals, 16_700);
        for (int i = 40; i < intervals.length; i += 80) intervals[i] = 19_231;
        intervals[360] = 36_000;
        DeviceMetrics.Readings readings = new DeviceMetrics.Readings(new DeviceMetrics.Frames(60, 1_000_000, 36_000, 8_000),
                new DeviceMetrics.Battery(81, 300, 4000, 1_850_000, false), Arrays.asList(68_000),
                Arrays.asList(new DeviceMetrics.Core(3_000_000, 3_200_000), new DeviceMetrics.Core(2_400_000, 2_800_000)),
                new DeviceMetrics.Memory(Math.round(14.7 * gib), Math.round(4.9 * gib)), new DeviceMetrics.Gpu(87, 680_000_000L),
                Math.round(4.3 * gib), "Turnip");
        return entries(choice, readings, intervals);
    }

    /**
     * What of a table stays when the screen has only that much height for it: what doesn't fit is left out from the bottom up.
     * The frame rate stays whatever the room.
     */
    public static List<Entry> fittingHigh(List<Entry> rows, ToIntFunction<Entry> high, int room) {
        int kept = 0, height = 0;
        for (Entry row : rows) {
            height += high.applyAsInt(row);
            if (height > room && !(kept == 0 && row.item() == Item.FPS)) break;
            kept++;
        }
        return rows.subList(0, kept);
    }

    /**
     * What of a line stays when it has only that much room, for whatever draws the pill: the core knows no pixels, so it is given
     * each item's width. Items give way from the line's end, all that is fine first, then warnings, then what is bad. The frame
     * rate stays whatever the room.
     *
     * @param wide each item's width
     * @param between the gap between two
     * @param room what the line may take: {@link #PILL_WIDEST} of the screen's width, less what stands at its ends
     */
    public static List<Entry> fitting(List<Entry> line, ToIntFunction<Entry> wide, int between, int room) {
        List<Entry> kept = new ArrayList<>(line);
        int width = -between;
        for (Entry entry : kept) width += wide.applyAsInt(entry) + between;
        for (State state : State.values()) {
            for (int i = kept.size() - 1; i >= 0 && width > room; i--) {
                Entry entry = kept.get(i);
                if (entry.item() == Item.FPS || entry.state() != state) continue;
                width -= wide.applyAsInt(entry) + between;
                kept.remove(i);
            }
        }
        return kept;
    }

    private static void add(List<Entry> entries, Item item, String label, String value, State state) {
        if (!value.isEmpty()) entries.add(new Entry(item, label, value, "", state, Collections.emptyList()));
    }

    /**
     * Of the number as it is shown, so that a "70" is never in the color of a 69.
     *
     * @param clear how far under a limit it has to be to leave the state {@code held}
     */
    private static State state(double degrees, int warm, int hot, int clear, State held) {
        long shown = Math.round(degrees);
        if (shown >= hot || held == State.BAD && shown >= hot - clear) return State.BAD;
        return shown >= warm || held != State.FINE && shown >= warm - clear ? State.WARNING : State.FINE;
    }

    private static String gpu(DeviceMetrics.Gpu gpu) {
        List<String> parts = new ArrayList<>();
        if (gpu != null && gpu.percent() != null) parts.add(gpu.percent() + "%");
        if (gpu != null && gpu.hertz() != null) parts.add(Math.round(gpu.hertz() / 1e6) + " MHz");
        return String.join(" ", parts);
    }

    /** The level; the battery's temperature goes with it only when that is what is wrong. */
    private static void addBattery(List<Entry> entries, DeviceMetrics.Battery battery, boolean pill, State held) {
        List<String> parts = new ArrayList<>();
        Integer tenths = battery.tenthsOfDegree();
        State state = tenths == null ? State.FINE : state(tenths / 10.0, BATTERY_WARM, BATTERY_HOT, BATTERY_CLEAR, held);
        if (state != State.FINE) parts.add(DeviceMetrics.degrees(tenths / 10.0));
        if (battery.percent() != null) parts.add(battery.percent() + "%");
        add(entries, Item.BATTERY, pill ? "" : "Battery", String.join(" · ", parts), state);
    }

    private static void addGameMemory(List<Entry> entries, Long game) {
        if (game != null) add(entries, Item.MEMORY, "Game", DeviceMetrics.number(game / DeviceMetrics.GB) + " GB", State.FINE);
    }

    /** The device's: what is in use of all it has, in the pill what is in use alone. */
    private static void addMemory(List<Entry> entries, DeviceMetrics.Memory device, boolean pill, State held) {
        if (device == null || device.total() <= 0) return;
        long used = device.total() - device.available();
        double full = MEMORY_FULL - (held == State.FINE ? 0 : MEMORY_CLEAR);
        State state = device.low() ? State.BAD : used >= full * device.total() ? State.WARNING : State.FINE;
        String inUse = DeviceMetrics.number(used / DeviceMetrics.GB);
        add(entries, Item.MEMORY, pill ? "RAM" : "Memory", pill ? inUse + " GB" : inUse + " / " + DeviceMetrics.number(device.total() / DeviceMetrics.GB) + " GB", state);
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
            State state = time >= 2 * middle && middle > 0 ? State.BAD : time > LATE * middle ? State.WARNING : State.FINE;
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
                shown = withTheGraph(shown, entries(choice, readings, graphed ? source.intervals() : null, shown));
                return shown;
            }
            Set<Reading> wanted = choice.readings();
            if (now != 0) wanted.removeAll(EnumSet.of(Reading.TEMPERATURE, Reading.BATTERY, Reading.DRIVER));
            DeviceMetrics.Readings read = source.read(wanted);
            if (now == 0) slow = read;
            readings = withTheSlow(read, slow);
            shown = entries(choice, readings, graphed ? source.intervals() : null, shown);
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
            for (Item item : choice.style().items()) {
                for (Entry entry : item == Item.GRAPH ? now : numbers) {
                    if (entry.item() == item) mixed.add(entry);
                }
            }
            return Collections.unmodifiableList(mixed);
        }
    }

    /**
     * The bars for a graph that has room for {@code count} only: neighbours share one. It is bad, and as high as the worst of
     * them, when one of them is, so that a single hitch still shows. It is a warning when one of them is late for good
     * ({@link #madeUp}), and else fine and as high as they are on average: a game held to 60 frames a second has a late frame
     * among nearly any five, with a short one beside it, and nobody sees that.
     */
    public static List<Bar> columns(List<Bar> bars, int count) {
        if (bars.size() <= count || count <= 0) return bars;
        List<Bar> columns = new ArrayList<>(count);
        for (int column = 0; column < count; column++) {
            int from = column * bars.size() / count, to = (column + 1) * bars.size() / count;
            float sum = 0, worst = 0;
            State state = State.FINE;
            for (int i = from; i < to; i++) {
                Bar bar = bars.get(i);
                sum += bar.height();
                if (bar.state() == State.FINE || bar.state() == State.WARNING && madeUp(bars, i)) continue;
                worst = Math.max(worst, bar.height());
                if (bar.state().compareTo(state) > 0) state = bar.state();
            }
            columns.add(new Bar(state == State.FINE ? sum / (to - from) : worst, state));
        }
        return columns;
    }

    /** Whether that late frame and the one before or after it are in time together: what one took longer, the other took less. */
    private static boolean madeUp(List<Bar> bars, int at) {
        float height = bars.get(at).height();
        return at > 0 && inTime(height + bars.get(at - 1).height()) || at + 1 < bars.size() && inTime(height + bars.get(at + 1).height());
    }

    /** @param two the heights of two frames (one that takes the middle time is half as high as the graph) */
    private static boolean inTime(float two) {
        return two <= LATE;
    }
}
