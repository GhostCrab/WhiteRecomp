// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): what the Metrics display says, from the frames and the Player's choice.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.whiterecomp.android.core.DeviceMetrics.Battery;
import io.whiterecomp.android.core.DeviceMetrics.Core;
import io.whiterecomp.android.core.DeviceMetrics.Frames;
import io.whiterecomp.android.core.DeviceMetrics.Gpu;
import io.whiterecomp.android.core.DeviceMetrics.Memory;
import io.whiterecomp.android.core.DeviceMetrics.Reading;
import io.whiterecomp.android.core.DeviceMetrics.Readings;
import io.whiterecomp.android.core.MetricsGraph.Bar;
import io.whiterecomp.android.core.MetricsDisplay.Choice;
import io.whiterecomp.android.core.MetricsDisplay.Entry;
import io.whiterecomp.android.core.MetricsDisplay.Item;
import io.whiterecomp.android.core.MetricsDisplay.Level;
import io.whiterecomp.android.core.MetricsDisplay.Offset;
import io.whiterecomp.android.core.MetricsDisplay.Place;
import io.whiterecomp.android.core.MetricsDisplay.State;
import io.whiterecomp.android.core.MetricsDisplay.Style;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MetricsDisplayTest {
    private static final Choice MINIMAL = new Choice(Style.TABLE, Level.MINIMAL);
    private static final Frames SMOOTH = new Frames(60, 1_000_000, 17_000, 9_000);

    private static DeviceMetrics.Readings readings(Frames frames) {
        return new DeviceMetrics.Readings(frames, null, List.of(), List.of(), null);
    }

    private static List<Entry> minimal(Frames frames, long... intervals) {
        return MetricsDisplay.entries(MINIMAL, readings(frames), intervals);
    }

    private static List<Item> items(List<Entry> entries) {
        return entries.stream().map(Entry::item).collect(Collectors.toList());
    }

    private static List<Bar> graph(long... intervals) {
        return minimal(SMOOTH, intervals).stream().filter(e -> e.item() == Item.GRAPH).findFirst().orElseThrow().bars();
    }

    private static long[] steady(int count, long each) {
        long[] intervals = new long[count];
        Arrays.fill(intervals, each);
        return intervals;
    }

    private static List<State> states(List<Bar> bars) {
        return bars.stream().map(Bar::state).collect(Collectors.toList());
    }

    private static final Choice NORMAL = new Choice(Style.TABLE, Level.NORMAL);
    private static final Choice FULL = new Choice(Style.TABLE, Level.FULL);
    private static final long GIB = 1L << 30;

    /** A device that gives everything, with made-up numbers. */
    private static final class Device {
        Frames frames = SMOOTH;
        Battery battery = new Battery(81, 300, 4000, 1_850_000, false);
        List<Integer> sensors = List.of(68_000);
        List<Core> cores = List.of(new Core(3_000_000, 3_200_000), new Core(2_400_000, 2_800_000));
        Memory memory = new Memory(15 * GIB, 5 * GIB);
        Gpu gpu = new Gpu(87, 680_000_000L);
        Long gameMemory = 4 * GIB + GIB / 4;
        String driver = "Turnip";

        Readings readings() {
            return new Readings(frames, battery, sensors, cores, memory, gpu, gameMemory, driver);
        }
    }

    private static List<String> said(Choice choice, Readings readings, long... intervals) {
        return MetricsDisplay.entries(choice, readings, intervals).stream()
                .map(e -> e.item() == Item.GRAPH ? "graph" : (e.label() + " " + e.value()).trim()).collect(Collectors.toList());
    }

    private static Entry entry(Item item, Readings readings) {
        return MetricsDisplay.entries(FULL, readings, steady(200, 16_700)).stream().filter(e -> e.item() == item).reduce((a, b) -> b).orElse(null);
    }

    @Test
    void normalAddsTheOnePercentLowFrameTimeTemperaturePowerAndBattery() {
        assertEquals(List.of("FPS 60", "graph", "1% low 60", "Frame 16.7 ms", "Temp 68 °C", "Power 7.4 W", "Battery 81%"),
                said(NORMAL, new Device().readings(), steady(200, 16_700)));
    }

    @Test
    void fullAddsTheGraphicsChipCpuClocksMemoryAndDriver() {
        assertEquals(List.of("FPS 60", "graph", "1% low 60", "Frame 16.7 ms", "GPU 87% 680 MHz", "CPU 3.0 · 2.4 GHz", "Temp 68 °C",
                "Power 7.4 W", "Battery 81%", "Game 4.3 GB", "Memory 10.0 / 15.0 GB", "Driver Turnip"), said(FULL, new Device().readings(), steady(200, 16_700)));
    }

    @Test
    void theDriversNameIsARowLikeTheOthers() {
        Entry driver = entry(Item.DRIVER, new Device().readings());
        assertEquals("Driver", driver.label());
        assertEquals("Turnip", driver.value());
    }

    @Test
    void whatADeviceDoesntGiveIsLeftOutItemByItem() {
        Device device = new Device();
        device.frames = null;
        device.battery = null;
        device.sensors = List.of();
        device.cores = List.of();
        device.memory = null;
        device.gpu = null;
        device.gameMemory = null;
        device.driver = null;
        assertEquals(List.of(), said(FULL, device.readings()));
        assertEquals(List.of(), MetricsDisplay.entries(FULL, device.readings(), null));
    }

    @Test
    void halfOfAReadingShowsTheHalfThereIs() {
        Device device = new Device();
        device.gpu = new Gpu(null, 680_000_000L);
        assertEquals("680 MHz", entry(Item.GPU, device.readings()).value());
        device.gpu = new Gpu(12, null);
        assertEquals("12%", entry(Item.GPU, device.readings()).value());
        device.gpu = new Gpu(null, null);
        assertNull(entry(Item.GPU, device.readings()));
        device.battery = new Battery(null, 300, null, null, false);
        assertNull(entry(Item.BATTERY, device.readings()));
        assertNull(entry(Item.POWER, device.readings()));
        device.gameMemory = null;
        assertEquals("Memory", entry(Item.MEMORY, device.readings()).label());
        device.memory = null;
        device.gameMemory = GIB;
        assertEquals("Game", entry(Item.MEMORY, device.readings()).label());
    }

    @Test
    void powerSaysPluggedInWithACharger() {
        Device device = new Device();
        device.battery = new Battery(81, 300, 4000, 1_850_000, true);
        assertEquals("Plugged in", entry(Item.POWER, device.readings()).value());
    }

    @Test
    void theChipsTemperatureIsAWarningFrom100AndBadFrom108() {
        Device device = new Device();
        for (Object[] each : new Object[][] {{96_300, State.FINE}, {99_400, State.FINE}, {99_600, State.WARNING}, {107_400, State.WARNING}, {108_000, State.BAD}}) {
            device.sensors = List.of((Integer) each[0], 40_000);
            assertEquals(each[1], entry(Item.TEMPERATURE, device.readings()).state(), "at " + each[0]);
        }
    }

    @Test
    void theBatteryWarnsOfItsOwnTemperatureFrom42AndIsBadFrom45AndSaysItThen() {
        Device device = new Device();
        device.battery = new Battery(81, 414, 4000, 1_850_000, false);
        assertEquals("81%", entry(Item.BATTERY, device.readings()).value());
        assertEquals(State.FINE, entry(Item.BATTERY, device.readings()).state());
        device.battery = new Battery(81, 420, 4000, 1_850_000, false);
        assertEquals("42 °C · 81%", entry(Item.BATTERY, device.readings()).value());
        assertEquals(State.WARNING, entry(Item.BATTERY, device.readings()).state());
        device.battery = new Battery(81, 450, 4000, 1_850_000, false);
        assertEquals(State.BAD, entry(Item.BATTERY, device.readings()).state());
    }

    @Test
    void theMemoryIsAWarningFrom85PercentUsedAndBadWhenAndroidCallsItLow() {
        Device device = new Device();
        device.memory = new Memory(100 * GIB, 16 * GIB);
        assertEquals(State.FINE, entry(Item.MEMORY, device.readings()).state());
        device.memory = new Memory(100 * GIB, 15 * GIB);
        assertEquals(State.WARNING, entry(Item.MEMORY, device.readings()).state());
        device.memory = new Memory(100 * GIB, 50 * GIB, true);
        assertEquals(State.BAD, entry(Item.MEMORY, device.readings()).state());
    }

    private static String low(long[] intervals) {
        return said(NORMAL, readings(SMOOTH), intervals).stream().filter(line -> line.startsWith("1% low")).findFirst().orElse(null);
    }

    @Test
    void theOnePercentLowIsTheRateAtTheTimeThat99Of100FramesStayUnder() {
        assertEquals("1% low 60", low(steady(512, 16_700)));
        // (one hitch in a hundred is the one frame that may be slower)
        long[] intervals = steady(100, 16_700);
        intervals[40] = 100_000;
        assertEquals("1% low 60", low(intervals));
        intervals[41] = 33_333;
        assertEquals("1% low 30", low(intervals));
    }

    @Test
    void theOnePercentLowWaitsForAHundredFrames() {
        assertNull(low(steady(99, 16_700)));
        assertEquals("1% low 60", low(steady(100, 16_700)));
        // (a time away is no frame)
        long[] intervals = steady(100, 16_700);
        intervals[0] = 2_000_000;
        assertNull(low(intervals));
    }

    @Test
    void theOnePercentLowIsOfTheLast512Frames() {
        long[] intervals = steady(1000, 16_700);
        Arrays.fill(intervals, 0, 400, 100_000);
        assertEquals("1% low 60", low(intervals));
    }

    @Test
    void theGpuAndTheGamesMemoryAreReadAsTheKernelWritesThem() {
        assertEquals(new Gpu(87, 680_000_000L), Gpu.of("87 %", "680000000"));
        assertEquals(new Gpu(null, null), Gpu.of(null, ""));
        assertEquals(new Gpu(null, null), Gpu.of("101 %", "0"));
        assertEquals(Long.valueOf(4_508_876L * 1024), DeviceMetrics.residentBytes(List.of("Name:\tff13", "VmPeak:\t 9999999 kB", "VmRSS:\t 4508876 kB")));
        assertNull(DeviceMetrics.residentBytes(List.of("Name:\tff13")));
    }

    private static LogText.File log(long writtenAt, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return new LogText.File() {
            @Override
            public long writtenAt() {
                return writtenAt;
            }

            @Override
            public long size() {
                return bytes.length;
            }

            @Override
            public byte[] read(long from, int most) throws IOException {
                return Arrays.copyOfRange(bytes, (int) from, (int) Math.min(bytes.length, from + most));
            }
        };
    }

    @Test
    void theDriverIsThatOfTheGpuTheRuntimeSaysItTook() {
        // (as the Thor Max's ff13.log has them, ticket 46: xrc_log's lines; the Runtime's other words about the GPU are silenced on Android)
        String turnip = "xrc: android: Vulkan through Mesa's Turnip driver (XRC_VK_DRIVER=system: the phone's own)\n"
                + "xrc: vulkan: GPU 0: Turnip Adreno (TM) 740 (5143:43050a01, integrated, Vulkan 1.4): score 101277\n"
                + "xrc: vulkan: GPU 0, the best score\n"
                + "xrc: vk: anisotropic filtering 16x on every mipmapped texture\n";
        assertEquals("Turnip", DeviceMetrics.driver(log(2000, turnip), 1000));
        // (with the option on the device's own, the same day)
        String own = "xrc: vulkan: GPU 0: Adreno (TM) 740 (5143:43050a01, integrated, Vulkan 1.3): score 101233\n"
                + "xrc: vulkan: GPU 0, the best score\n";
        assertEquals("The device's own", DeviceMetrics.driver(log(2000, own), 1000));
        // (two, and the one chosen is the second)
        String two = "xrc: vulkan: GPU 0: Turnip Adreno (TM) 740 (5143:43050a01, integrated, Vulkan 1.4): score 1\n"
                + "xrc: vulkan: GPU 1: llvmpipe (LLVM 21) (10005:0000, cpu, Vulkan 1.4): score 2\n";
        assertEquals("The device's own", DeviceMetrics.driver(log(2000, two + "xrc: vulkan: GPU 1, as chosen (Options > GPU: 10005:0000)\n"), 1000));
        assertEquals("Turnip", DeviceMetrics.driver(log(2000, two + "xrc: vulkan: GPU 0 (XRC_VK_DEVICE)\n"), 1000));
        // (not said yet: the GPUs are only listed so far)
        assertNull(DeviceMetrics.driver(log(2000, two), 1000));
        // (the log of the game before this one)
        assertNull(DeviceMetrics.driver(log(999, turnip), 1000));
        assertNull(DeviceMetrics.driver(log(-1, ""), 1000));
    }

    /** A device that notes what it is asked for. */
    private static final class Asked implements MetricsFeed.Source {
        final Device device = new Device();
        final List<Set<Reading>> reads = new ArrayList<>();
        long[] intervals = steady(200, 16_700);
        int histories;
        boolean failing;

        @Override
        public Readings read(Set<Reading> wanted) {
            if (failing) throw new IllegalStateException("no reading");
            reads.add(wanted);
            Battery all = device.battery;
            Battery battery = !wanted.contains(Reading.BATTERY) && !wanted.contains(Reading.POWER) ? null
                    : new Battery(wanted.contains(Reading.BATTERY) ? all.percent() : null, wanted.contains(Reading.BATTERY) ? all.tenthsOfDegree() : null,
                            wanted.contains(Reading.POWER) ? all.milliVolts() : null, wanted.contains(Reading.POWER) ? all.current() : null,
                            wanted.contains(Reading.POWER) && all.pluggedIn());
            return new Readings(wanted.contains(Reading.FRAMES) ? device.frames : null, battery,
                    wanted.contains(Reading.TEMPERATURE) ? device.sensors : List.of(), wanted.contains(Reading.CLOCKS) ? device.cores : List.of(),
                    wanted.contains(Reading.MEMORY) ? device.memory : null, wanted.contains(Reading.GPU) ? device.gpu : null,
                    wanted.contains(Reading.GAME_MEMORY) ? device.gameMemory : null, wanted.contains(Reading.DRIVER) ? device.driver : null);
        }

        @Override
        public long[] intervals() {
            if (failing) throw new IllegalStateException("no frame times");
            histories++;
            return intervals;
        }
    }

    @Test
    void onlyWhatTheLevelShowsIsRead() {
        Asked minimal = new Asked();
        new MetricsFeed(MINIMAL, minimal).next();
        assertEquals(List.of(EnumSet.of(Reading.FRAMES)), minimal.reads);
        Asked normal = new Asked();
        new MetricsFeed(NORMAL, normal).next();
        assertEquals(List.of(EnumSet.of(Reading.FRAMES, Reading.TEMPERATURE, Reading.POWER, Reading.BATTERY)), normal.reads);
        Asked full = new Asked();
        new MetricsFeed(FULL, full).next();
        assertEquals(List.of(EnumSet.allOf(Reading.class)), full.reads);
    }

    /** What a feed says once those milliseconds are over, asked each time it wants to be. */
    private static List<Entry> after(int ms, MetricsFeed feed) {
        List<Entry> last = null;
        for (int waited = 0; waited < ms; waited += feed.waitMs()) last = feed.next();
        return last;
    }

    @Test
    void numbersChangeTwiceASecondTheSlowOnesEveryTwoAndTheGraphWithEveryTick() {
        Asked source = new Asked();
        MetricsFeed feed = new MetricsFeed(FULL, source);
        List<Entry> first = feed.next(); // (0 ms)
        source.device.frames = new Frames(30, 1_000_000, 34_000, 9_000);
        source.device.sensors = List.of(81_000);
        source.intervals = steady(300, 33_300);
        List<Entry> second = after(400, feed); // (the graph alone)
        assertEquals(words(first), words(second));
        assertEquals(300, second.get(1).bars().size());
        assertEquals(1, source.reads.size());
        List<Entry> third = after(100, feed); // (half a second: the numbers, without temperature and battery)
        assertEquals("FPS 30", words(third).get(0));
        assertEquals("1% low 30", words(third).get(2));
        assertEquals("Temp 68 °C", words(third).get(6));
        assertEquals("Power 7.4 W", words(third).get(7));
        assertEquals("Battery 81%", words(third).get(8));
        assertEquals(false, source.reads.get(1).contains(Reading.TEMPERATURE) || source.reads.get(1).contains(Reading.BATTERY));
        assertEquals("Temp 68 °C", words(after(1300, feed)).get(6));
        assertEquals("Temp 81 °C", words(after(100, feed)).get(6)); // (two seconds)
        assertEquals(5, source.reads.size());
    }

    @Test
    void theGraphMovesTwelveTimesASecond() {
        Asked source = new Asked();
        after(1000, new MetricsFeed(FULL, source));
        assertEquals(12, source.histories, 1);
        assertEquals(2, source.reads.size(), 1);
    }

    @Test
    void withoutTheGraphNothingIsAskedForBetweenTheNumbers() {
        Asked source = new Asked();
        MetricsFeed feed = new MetricsFeed(own(Style.TABLE, Item.LOW, Item.TEMPERATURE), source);
        after(4000, feed);
        assertEquals(8, source.reads.size(), 1);
        assertEquals(source.reads.size(), source.histories);
        assertEquals(2, source.reads.stream().filter(read -> read.contains(Reading.TEMPERATURE)).count(), 1);
        assertEquals("1% low 60", words(feed.next()).get(0));
    }

    @Test
    void afterAFailedReadingTheFeedBeginsAfreshSoNothingOldPassesForNew() {
        Asked source = new Asked();
        MetricsFeed feed = new MetricsFeed(FULL, source);
        feed.next();
        feed.next();
        source.failing = true;
        assertThrows(IllegalStateException.class, feed::next);
        source.failing = false;
        source.device.sensors = List.of(81_000);
        assertEquals("Temp 81 °C", words(feed.next()).get(6)); // (a slow one, read again at once)
        assertEquals(EnumSet.allOf(Reading.class), source.reads.get(source.reads.size() - 1));
    }

    @Test
    void aFeedGivesUpWhenEveryReadingFailsButNotForOneNowAndThen() {
        Asked source = new Asked();
        MetricsFeed feed = new MetricsFeed(FULL, source);
        for (int round = 0; round < 3; round++) {
            source.failing = true;
            for (int i = 1; i < MetricsFeed.FAILURES; i++) assertThrows(IllegalStateException.class, feed::next);
            assertEquals(false, feed.givenUp());
            source.failing = false;
            feed.next();
        }
        source.failing = true;
        for (int i = 0; i < MetricsFeed.FAILURES; i++) assertThrows(IllegalStateException.class, feed::next);
        assertEquals(true, feed.givenUp());
    }

    @Test
    void offAsksTheDeviceAndTheGameNothing() {
        Asked off = new Asked();
        assertEquals(List.of(), new MetricsFeed(new Choice(Style.TABLE, Level.OFF), off).next());
        assertEquals(0, off.histories);
        assertEquals(List.of(), off.reads);
    }

    private static final Choice PILL_MINIMAL = new Choice(Style.PILL, Level.MINIMAL);
    private static final Choice PILL_NORMAL = new Choice(Style.PILL, Level.NORMAL);
    private static final Choice PILL_FULL = new Choice(Style.PILL, Level.FULL);

    private static List<String> words(List<Entry> entries) {
        return entries.stream().map(e -> e.item() == Item.GRAPH ? "graph" : (e.label() + " " + e.value() + " " + e.unit()).trim()).collect(Collectors.toList());
    }

    @Test
    void thePillsLevelsAreAShortLineInTheSketchsOrder() {
        Readings readings = new Device().readings();
        long[] intervals = steady(200, 16_700);
        assertEquals(List.of("60 FPS"), words(MetricsDisplay.entries(PILL_MINIMAL, readings, intervals)));
        assertEquals(List.of("60 FPS", "68 °C"), words(MetricsDisplay.entries(PILL_NORMAL, readings, intervals)));
        // (the memory is the device's alone)
        assertEquals(List.of("60 FPS", "graph", "1% low 60", "68 °C", "81%", "7.4 W", "RAM 10.0 GB"), words(MetricsDisplay.entries(PILL_FULL, readings, intervals)));
        assertEquals(List.of(), MetricsDisplay.entries(new Choice(Style.PILL, Level.OFF), readings, intervals));
    }

    @Test
    void thePillHasNoShortFormForSomeItems() {
        assertEquals(List.of(Item.FPS, Item.GRAPH, Item.LOW, Item.TEMPERATURE, Item.BATTERY, Item.POWER, Item.MEMORY), Style.PILL.items());
        assertEquals(Arrays.asList(Item.values()), Style.TABLE.items());
    }

    private static List<String> pill(Device device) {
        return pill(PILL_MINIMAL, device);
    }

    private static List<String> pill(Choice choice, Device device) {
        return MetricsDisplay.entries(choice, device.readings(), null).stream()
                .map(e -> (e.value() + " " + e.unit()).trim() + (e.state() == State.FINE ? "" : " " + e.state())).collect(Collectors.toList());
    }

    @Test
    void thePillShowsAWarningAtALevelThatLeavesTheItemOut() {
        Device device = new Device();
        assertEquals(List.of("60 FPS"), pill(device));
        device.sensors = List.of(100_000);
        assertEquals(List.of("60 FPS", "100 °C WARNING"), pill(device));
        device.sensors = List.of(50_000);
        device.battery = new Battery(81, 450, 4000, 1_850_000, false);
        assertEquals(List.of("60 FPS", "45 °C · 81% BAD"), pill(device));
        device.battery = new Battery(81, 300, 4000, 1_850_000, false);
        device.memory = new Memory(100 * GIB, 15 * GIB);
        assertEquals(List.of("60 FPS", "85.0 GB WARNING"), pill(device));
        device.sensors = List.of(109_000);
        device.battery = new Battery(81, 420, 4000, 1_850_000, false);
        assertEquals(List.of("60 FPS", "109 °C BAD", "42 °C · 81% WARNING", "85.0 GB WARNING"), pill(device));
    }

    /** The pill's line after each of these readings in turn, each knowing the one before. */
    private static <T> List<String> after(Device device, java.util.function.BiConsumer<Device, T> set, List<T> values) {
        List<Entry> shown = List.of();
        List<String> states = new ArrayList<>();
        for (T value : values) {
            set.accept(device, value);
            shown = MetricsDisplay.entries(PILL_MINIMAL, device.readings(), null, shown);
            states.add(shown.size() == 1 ? "gone" : shown.get(1).state().name());
        }
        return states;
    }

    @Test
    void aPillsWarningGoesOnlyWhenItIsClearlyOver() {
        // (the chip: three degrees under the limit it came at)
        assertEquals(List.of("gone", "WARNING", "WARNING", "WARNING", "gone", "gone"),
                after(new Device(), (d, t) -> d.sensors = List.of(t), List.of(99_000, 100_000, 99_000, 97_000, 96_000, 99_000)));
        assertEquals(List.of("BAD", "BAD", "WARNING", "WARNING", "gone"),
                after(new Device(), (d, t) -> d.sensors = List.of(t), List.of(108_000, 105_000, 104_000, 97_000, 96_000)));
        // (the battery: one degree)
        assertEquals(List.of("WARNING", "WARNING", "gone", "BAD", "BAD", "WARNING"),
                after(new Device(), (d, t) -> d.battery = new Battery(81, t, 4000, 1_850_000, false), List.of(420, 410, 400, 450, 440, 430)));
        // (the memory: two hundredths of it)
        assertEquals(List.of("gone", "WARNING", "WARNING", "gone", "gone"),
                after(new Device(), (d, used) -> d.memory = new Memory(100 * GIB, (100 - used) * GIB), List.of(84, 85, 83, 82, 84)));
    }

    @Test
    void theTableTakesNoNoticeOfWhatItShowedBefore() {
        Device device = new Device();
        device.sensors = List.of(100_000);
        List<Entry> warm = MetricsDisplay.entries(NORMAL, device.readings(), null);
        device.sensors = List.of(99_000);
        assertEquals(MetricsDisplay.entries(NORMAL, device.readings(), null), MetricsDisplay.entries(NORMAL, device.readings(), null, warm));
    }

    @Test
    void thePillLeavesPowerOutWithAChargerIn() {
        Device device = new Device();
        device.battery = new Battery(81, 300, 4000, 1_850_000, true);
        assertEquals(List.of("60 FPS", "68 °C", "81%", "RAM 10.0 GB"), words(MetricsDisplay.entries(PILL_FULL, device.readings(), null)));
    }

    @Test
    void thePillLeavesOutWhatADeviceDoesntGive() {
        Device device = new Device();
        device.sensors = List.of();
        device.battery = null;
        device.memory = null;
        assertEquals(List.of("60 FPS"), words(MetricsDisplay.entries(PILL_FULL, device.readings(), null)));
    }

    @Test
    void thePillReadsWhatItWarnsOfAtEveryLevel() {
        Asked minimal = new Asked();
        new MetricsFeed(PILL_MINIMAL, minimal).next();
        assertEquals(List.of(EnumSet.of(Reading.FRAMES, Reading.TEMPERATURE, Reading.BATTERY, Reading.MEMORY)), minimal.reads);
        Asked full = new Asked();
        new MetricsFeed(PILL_FULL, full).next();
        assertEquals(List.of(EnumSet.of(Reading.FRAMES, Reading.TEMPERATURE, Reading.BATTERY, Reading.POWER, Reading.MEMORY)), full.reads);
    }

    @Test
    void theFeedHoldsAPillsWarningAndKeepsTheLinesOrder() {
        Asked source = new Asked();
        source.device.sensors = List.of(100_000);
        MetricsFeed feed = new MetricsFeed(PILL_FULL, source);
        List<String> line = List.of("60 FPS", "graph", "1% low 60", "100 °C", "81%", "7.4 W", "RAM 10.0 GB");
        assertEquals(line, words(feed.next()));
        assertEquals(line, words(feed.next()));
        source.device.sensors = List.of(99_000);
        List<Entry> last = null;
        last = after(2000, feed); // (the temperature is read again)
        assertEquals("99 °C", words(last).get(3));
        assertEquals(State.WARNING, last.get(3).state());
    }

    /** Each item as wide as 10, with 1 between two. */
    private static List<Item> fitting(List<Entry> line, int room) {
        return items(MetricsDisplay.fitting(line, entry -> 10, 1, room));
    }

    @Test
    void aLineThatIsTooWideLosesItsItemsFromTheEnd() {
        List<Entry> line = MetricsDisplay.entries(PILL_FULL, new Device().readings(), steady(200, 16_700));
        assertEquals(items(line), fitting(line, 76));
        assertEquals(List.of(Item.FPS, Item.GRAPH, Item.LOW, Item.TEMPERATURE, Item.BATTERY, Item.POWER), fitting(line, 75));
        assertEquals(List.of(Item.FPS, Item.GRAPH), fitting(line, 21));
        // (the frame rate stays, whatever the room)
        assertEquals(List.of(Item.FPS), fitting(line, 0));
    }

    @Test
    void aWarningGivesWayAfterAllThatIsFineAndABadNumberLast() {
        Device device = new Device();
        device.sensors = List.of(100_000);
        device.battery = new Battery(81, 450, 4000, 1_850_000, false);
        device.memory = new Memory(100 * GIB, 15 * GIB);
        List<Entry> line = MetricsDisplay.entries(PILL_FULL, device.readings(), steady(200, 16_700));
        assertEquals(List.of(Item.FPS, Item.TEMPERATURE, Item.BATTERY, Item.MEMORY), fitting(line, 43));
        assertEquals(List.of(Item.FPS, Item.TEMPERATURE, Item.BATTERY), fitting(line, 42));
        assertEquals(List.of(Item.FPS, Item.BATTERY), fitting(line, 31));
    }

    @Test
    void theStyleIsReadFromTheFileAndAnUnknownOneIsTheTable() throws Exception {
        assertEquals(PILL_NORMAL, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=normal\nWHITERECOMP_METRICS_STYLE=pill\n")));
        assertEquals(NORMAL, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=normal\nWHITERECOMP_METRICS_STYLE=round\n")));
    }

    @Test
    void minimalIsTheFrameRateAndUnderItTheGraph() {
        List<Entry> entries = minimal(SMOOTH, 16_700, 16_700);
        assertEquals(List.of(Item.FPS, Item.GRAPH), items(entries));
        assertEquals("FPS", entries.get(0).label());
        assertEquals("60", entries.get(0).value());
        assertEquals(State.FINE, entries.get(0).state());
    }

    @Test
    void offShowsNothing() {
        assertEquals(List.of(), MetricsDisplay.entries(new Choice(Style.TABLE, Level.OFF), readings(SMOOTH), steady(60, 16_700)));
    }

    @Test
    void theFrameRateIsTheDocksFallingWhileAGameStandsStill() {
        // (ten frames in half a second, and the next half a second in coming)
        Frames standing = new Frames(10, 500_000, 60_000, 500_000);
        assertEquals("10", minimal(standing).get(0).value());
        assertEquals("10.0", DeviceMetrics.lines(readings(standing)).get(0).value());
    }

    @Test
    void whatAGameDoesntTellIsLeftOut() {
        assertEquals(List.of(), minimal(null));
        // (a game Built before the hook gave each frame's time: the frame rate alone)
        assertEquals(List.of(Item.FPS), items(MetricsDisplay.entries(MINIMAL, readings(SMOOTH), null)));
        assertEquals(List.of(Item.FPS), items(minimal(SMOOTH)));
        // (and none yet)
        assertEquals(List.of(), minimal(new Frames(0, 0, 0, 0)));
    }

    @Test
    void aBarLongerThanTheMiddleFrameTimeByMoreThanAFifteenthOfAHundredIsAWarningAndTwiceIsBad() {
        long[] intervals = {10_000, 10_000, 10_000, 10_000, 10_000, 11_500, 11_501, 19_999, 20_000};
        // (the middle one of these nine is 10 000)
        assertEquals(List.of(State.FINE, State.FINE, State.FINE, State.FINE, State.FINE, State.FINE, State.WARNING, State.WARNING, State.BAD),
                states(graph(intervals)));
    }

    @Test
    void theMiddleFrameTimeIsBetweenTheTwoInTheMiddleForAnEvenNumber() {
        // (of 10 000, 10 000, 20 000, 40 000 it is 15 000)
        assertEquals(List.of(State.FINE, State.FINE, State.WARNING, State.BAD), states(graph(10_000, 10_000, 20_000, 40_000)));
    }

    @Test
    void aSlowGameAimsAtItsOwnPace() {
        assertEquals(List.of(State.FINE, State.FINE, State.FINE), states(graph(33_333, 33_300, 33_400)));
    }

    @Test
    void aBarsHeightIsItsFrameTimeAndTwiceTheMiddleOneIsFull() {
        List<Bar> bars = graph(10_000, 10_000, 10_000, 5_000, 50_000);
        assertEquals(0.5f, bars.get(0).height());
        assertEquals(0.25f, bars.get(3).height());
        assertEquals(1f, bars.get(4).height());
    }

    @Test
    void theGraphIsOfTheLast512Frames() {
        long[] intervals = steady(600, 16_700);
        intervals[0] = 100_000;
        intervals[88] = 100_000;
        List<Bar> bars = graph(intervals);
        assertEquals(512, bars.size());
        assertEquals(State.BAD, bars.get(0).state());
        assertEquals(1, bars.stream().filter(b -> b.state() == State.BAD).count());
    }

    @Test
    void aGapOfMoreThanASecondIsNoFrame() {
        // (the app was away: Home)
        List<Bar> bars = graph(16_700, 60_000_000, 16_700, 1_000_000);
        assertEquals(3, bars.size());
    }

    @Test
    void framesAreGroupedForANarrowerGraphWithTheWorstOfEachKept() {
        List<Bar> bars = graph(10_000, 10_000, 30_000, 10_000, 10_000, 10_000);
        List<Bar> columns = MetricsGraph.columns(bars, 3);
        assertEquals(List.of(State.FINE, State.BAD, State.FINE), states(columns));
        assertEquals(1f, columns.get(1).height());
        // (there is room for each)
        assertEquals(bars, MetricsGraph.columns(bars, 6));
        assertEquals(bars, MetricsGraph.columns(bars, 100));
        // (and however they divide, none is lost)
        assertEquals(1, MetricsGraph.columns(bars, 4).stream().filter(b -> b.state() == State.BAD).count());
    }

    /** A game held to a frame rate: each frame comes up to a quarter of one late, and the next makes it up. */
    private static long[] capped(int count, long each) {
        java.util.Random random = new java.util.Random(45);
        long[] intervals = new long[count];
        long before = 0;
        for (int i = 0; i < count; i++) {
            long late = Math.round(random.nextDouble() * 0.25 * each);
            intervals[i] = each + late - before;
            before = late;
        }
        return intervals;
    }

    private static long count(State state, List<Bar> bars) {
        return bars.stream().filter(b -> b.state() == state).count();
    }

    private static float highest(State state, List<Bar> bars) {
        return (float) bars.stream().filter(b -> b.state() == state).mapToDouble(Bar::height).max().orElse(0);
    }

    @Test
    void aSharedBarTakesNoWarningFromALateFrameThatTheNextOneMakesUp() {
        for (long each : new long[] {16_667, 22_222}) { // (60 frames a second, and 45)
            List<Bar> bars = graph(capped(512, each));
            assertTrue(count(State.WARNING, bars) > 20, "late frames there: " + count(State.WARNING, bars));
            for (int width : new int[] {64, 102, 140, 256}) {
                List<Bar> columns = MetricsGraph.columns(bars, width);
                assertEquals(width, count(State.FINE, columns), each + " at " + width);
                assertTrue(columns.stream().allMatch(b -> b.height() < 0.575f), "a fine bar is lower than any warning");
            }
        }
    }

    @Test
    void aHitchShowsInASharedBarAndSoDoesALateFrameThatIsNotMadeUp() {
        long[] intervals = capped(512, 16_667);
        intervals[100] = 40_000;
        for (int i = 299; i < 304; i++) intervals[i] = 16_667;
        intervals[301] = 25_000;
        List<Bar> columns = MetricsGraph.columns(graph(intervals), 102);
        assertEquals(1, count(State.BAD, columns));
        assertEquals(1f, highest(State.BAD, columns));
        assertEquals(1, count(State.WARNING, columns));
        assertEquals(0.75f, highest(State.WARNING, columns), 0.02f);
    }

    @Test
    void aGameThatFallsFrom60To45FramesASecondForAWhileShowsItAsAWarning() {
        long[] intervals = capped(512, 16_667);
        System.arraycopy(capped(100, 22_222), 0, intervals, 200, 100);
        List<Bar> columns = MetricsGraph.columns(graph(intervals), 102);
        long warnings = count(State.WARNING, columns);
        assertTrue(warnings >= 18 && warnings <= 21, warnings + " of the 20 bars there");
    }

    @Test
    void theSameFramesGiveTheSameEntries() {
        assertEquals(minimal(SMOOTH, 16_700, 20_000), minimal(SMOOTH, 16_700, 20_000));
    }

    @Test
    void theChoiceIsReadFromTheFileAndAnUnknownOneIsOff() throws Exception {
        assertEquals(new Choice(Style.TABLE, Level.OFF), MetricsDisplay.choice(new OptionsTableTest.FakeConfig(null)));
        assertEquals(new Choice(Style.TABLE, Level.MINIMAL), MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=minimal\n")));
        assertEquals(new Choice(Style.TABLE, Level.OFF), MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=sideways\n")));
        assertEquals(NORMAL, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=normal\n")));
        assertEquals(FULL, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=full\n")));
    }

    // ---- Custom, place and size (ticket 49)

    private static Choice own(Style style, Item... items) {
        return new Choice(style, Level.CUSTOM, Place.TOP_RIGHT, 100, new java.util.HashSet<>(Arrays.asList(items)));
    }

    @Test
    void customShowsItsOwnItemsInTheSameOrderAsTheLevels() {
        assertEquals(List.of("Frame 16.7 ms", "Temp 68 °C", "Driver Turnip"),
                said(own(Style.TABLE, Item.DRIVER, Item.TEMPERATURE, Item.FRAME_TIME), new Device().readings()));
        assertEquals(List.of(), said(own(Style.TABLE), new Device().readings()));
        assertFalse(own(Style.TABLE).shown()); // (nothing to show: no window over the game)
        assertFalse(own(Style.PILL).shown());
    }

    @Test
    void customsPillHasNoFormForSomeItemsAndWarnsOnlyOfItsOwn() {
        Device device = new Device();
        assertEquals(List.of("81%"), words(MetricsDisplay.entries(own(Style.PILL, Item.GPU, Item.CPU, Item.BATTERY, Item.DRIVER), device.readings(), null)));
        device.sensors = List.of(100_000);
        assertEquals(List.of("81%"), words(MetricsDisplay.entries(own(Style.PILL, Item.BATTERY), device.readings(), null)));
        assertEquals(List.of("100 °C WARNING"), pill(own(Style.PILL, Item.TEMPERATURE), device));
        assertEquals(EnumSet.of(Reading.BATTERY), own(Style.PILL, Item.BATTERY).readings());
    }

    @Test
    void onlyWhatCustomShowsIsRead() {
        Asked source = new Asked();
        new MetricsFeed(own(Style.TABLE, Item.GPU, Item.GRAPH), source).next();
        assertEquals(List.of(EnumSet.of(Reading.GPU)), source.reads);
    }

    @Test
    void placeSizeAndOwnItemsAreReadFromTheFile() throws Exception {
        assertEquals(new Choice(Style.TABLE, Level.CUSTOM, Place.BOTTOM_MIDDLE, 150, EnumSet.of(Item.LOW, Item.MEMORY)),
                MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=custom\nWHITERECOMP_METRICS_PLACE=bottom-middle\n"
                        + "WHITERECOMP_METRICS_SIZE=150\nWHITERECOMP_METRICS_ITEMS=memory,low\n")));
    }

    @Test
    void anUnknownValueInTheFileCountsAsTheDefault() throws Exception {
        Choice usual = new Choice(Style.TABLE, Level.CUSTOM);
        assertEquals(usual, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=custom\nWHITERECOMP_METRICS_PLACE=middle\n"
                + "WHITERECOMP_METRICS_SIZE=110\nWHITERECOMP_METRICS_ITEMS=sideways\n")));
        // (the ones it knows count, beside one it doesn't; "none" is the Player's own empty set)
        assertEquals(Set.of(Item.GPU), MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS_ITEMS=sideways,gpu\n")).own());
        assertEquals(Set.of(), MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS_ITEMS=none\n")).own());
    }

    @Test
    void theSixPlacesStandClearOfTheCutoutsAndTheCornerOnTheirOwnSide() {
        // (cutouts: 10 at the left, 40 at the top, 20 at the right, 30 at the bottom; a corner of radius 100 is inside from 30 on)
        java.util.function.BiFunction<Place, Integer, Offset> at = (place, radius) -> place.offset(8, 10, 40, 20, 30, radius);
        assertEquals(new Offset(10, 40), at.apply(Place.TOP_LEFT, 0));
        assertEquals(new Offset(0, 40), at.apply(Place.TOP_MIDDLE, 100));
        assertEquals(new Offset(20, 40), at.apply(Place.TOP_RIGHT, 0));
        assertEquals(new Offset(30, 30), at.apply(Place.BOTTOM_LEFT, 100));
        assertEquals(new Offset(0, 30), at.apply(Place.BOTTOM_MIDDLE, 100));
        assertEquals(new Offset(30, 30), at.apply(Place.BOTTOM_RIGHT, 100));
        assertEquals(new Offset(8, 8), Place.BOTTOM_LEFT.offset(8, 0, 0, 0, 0, 0));
        assertEquals(List.of(-1, 0, 1, -1, 0, 1), Arrays.stream(Place.values()).map(Place::side).collect(Collectors.toList()));
    }

    @Test
    void aTableThatIsTooHighLosesItsRowsFromTheBottomUp() {
        List<Entry> rows = MetricsDisplay.entries(FULL, new Device().readings(), steady(200, 16_700));
        assertEquals(rows, MetricsDisplay.fittingHigh(rows, e -> 10, 10 * rows.size()));
        assertEquals(rows.subList(0, rows.size() - 1), MetricsDisplay.fittingHigh(rows, e -> 10, 10 * rows.size() - 1));
        assertEquals(rows.subList(0, 3), MetricsDisplay.fittingHigh(rows, e -> 10, 39));
        // (a row that would fit below one that doesn't stays out too)
        assertEquals(rows.subList(0, 1), MetricsDisplay.fittingHigh(rows, e -> e.item() == Item.GRAPH ? 100 : 1, 50));
        // (the frame rate stays, whatever the room)
        assertEquals(rows.subList(0, 1), MetricsDisplay.fittingHigh(rows, e -> 10, 0));
    }

    @Test
    void theSampleShowsTheChoiceWithMadeUpNumbers() {
        List<Entry> full = MetricsDisplay.sample(FULL);
        assertEquals(List.of("FPS 60", "graph", "1% low 52", "Frame 16.7 ms", "GPU 87% 680 MHz", "CPU 3.0 · 2.4 GHz", "Temp 68 °C",
                "Power 7.4 W", "Battery 81%", "Game 4.3 GB", "Memory 9.8 / 14.7 GB", "Driver Turnip"),
                full.stream().map(e -> e.item() == Item.GRAPH ? "graph" : (e.label() + " " + e.value()).trim()).collect(Collectors.toList()));
        assertEquals(List.of("60 FPS", "68 °C"), words(MetricsDisplay.sample(PILL_NORMAL)));
        assertEquals(List.of(Item.TEMPERATURE), items(MetricsDisplay.sample(own(Style.TABLE, Item.TEMPERATURE))));
        assertEquals(List.of(), MetricsDisplay.sample(new Choice(Style.TABLE, Level.OFF)));
    }
}
