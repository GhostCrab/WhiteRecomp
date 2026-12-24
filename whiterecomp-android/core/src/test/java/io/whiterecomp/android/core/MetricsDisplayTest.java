// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): what the Metrics display says, from the frames and the Player's choice.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.whiterecomp.android.core.DeviceMetrics.Battery;
import io.whiterecomp.android.core.DeviceMetrics.Core;
import io.whiterecomp.android.core.DeviceMetrics.Frames;
import io.whiterecomp.android.core.DeviceMetrics.Gpu;
import io.whiterecomp.android.core.DeviceMetrics.Memory;
import io.whiterecomp.android.core.DeviceMetrics.Reading;
import io.whiterecomp.android.core.DeviceMetrics.Readings;
import io.whiterecomp.android.core.MetricsDisplay.Bar;
import io.whiterecomp.android.core.MetricsDisplay.Choice;
import io.whiterecomp.android.core.MetricsDisplay.Entry;
import io.whiterecomp.android.core.MetricsDisplay.Item;
import io.whiterecomp.android.core.MetricsDisplay.Level;
import io.whiterecomp.android.core.MetricsDisplay.State;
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
    private static final Choice MINIMAL = new Choice(Level.MINIMAL);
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

    private static final Choice NORMAL = new Choice(Level.NORMAL);
    private static final Choice FULL = new Choice(Level.FULL);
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
                "Power 7.4 W", "Battery 81%", "Game 4.3 GB", "Memory 10.0 / 15.0 GB", "Turnip"), said(FULL, new Device().readings(), steady(200, 16_700)));
    }

    @Test
    void theDriversNameIsALabelWithNoValueSoThatItStandsWithTheOthers() {
        Entry driver = entry(Item.DRIVER, new Device().readings());
        assertEquals("Turnip", driver.label());
        assertEquals("", driver.value());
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
    private static final class Asked implements MetricsDisplay.Feed.Source {
        final Device device = new Device();
        final List<Set<Reading>> reads = new ArrayList<>();
        long[] intervals = steady(200, 16_700);
        int histories;

        @Override
        public Readings read(Set<Reading> wanted) {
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
            histories++;
            return intervals;
        }
    }

    private static List<String> words(List<Entry> entries) {
        return entries.stream().map(e -> e.item() == Item.GRAPH ? "graph" : (e.label() + " " + e.value()).trim()).collect(Collectors.toList());
    }

    @Test
    void onlyWhatTheLevelShowsIsRead() {
        Asked minimal = new Asked();
        new MetricsDisplay.Feed(MINIMAL, minimal).next();
        assertEquals(List.of(EnumSet.of(Reading.FRAMES)), minimal.reads);
        Asked normal = new Asked();
        new MetricsDisplay.Feed(NORMAL, normal).next();
        assertEquals(List.of(EnumSet.of(Reading.FRAMES, Reading.TEMPERATURE, Reading.POWER, Reading.BATTERY)), normal.reads);
        Asked full = new Asked();
        new MetricsDisplay.Feed(FULL, full).next();
        assertEquals(List.of(EnumSet.allOf(Reading.class)), full.reads);
    }

    @Test
    void numbersChangeTwiceASecondTheSlowOnesEveryTwoAndTheGraphWithEveryTick() {
        Asked source = new Asked();
        MetricsDisplay.Feed feed = new MetricsDisplay.Feed(FULL, source);
        List<Entry> first = feed.next(); // (0 ms)
        source.device.frames = new Frames(30, 1_000_000, 34_000, 9_000);
        source.device.sensors = List.of(81_000);
        source.intervals = steady(300, 33_300);
        List<Entry> second = feed.next(); // (250 ms: the graph alone)
        assertEquals(words(first), words(second));
        assertEquals(300, second.get(1).bars().size());
        assertEquals(1, source.reads.size());
        List<Entry> third = feed.next(); // (500 ms: the numbers, without temperature and battery)
        assertEquals("FPS 30", words(third).get(0));
        assertEquals("1% low 30", words(third).get(2));
        assertEquals("Temp 68 °C", words(third).get(6));
        assertEquals("Power 7.4 W", words(third).get(7));
        assertEquals("Battery 81%", words(third).get(8));
        assertEquals(false, source.reads.get(1).contains(Reading.TEMPERATURE) || source.reads.get(1).contains(Reading.BATTERY));
        for (int tick = 3; tick < 8; tick++) assertEquals("Temp 68 °C", words(feed.next()).get(6));
        assertEquals("Temp 81 °C", words(feed.next()).get(6)); // (2000 ms)
        assertEquals(9, source.histories);
    }

    @Test
    void offAsksTheDeviceAndTheGameNothing() {
        Asked off = new Asked();
        assertEquals(List.of(), new MetricsDisplay.Feed(new Choice(Level.OFF), off).next());
        assertEquals(0, off.histories);
        assertEquals(List.of(), off.reads);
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
        assertEquals(List.of(), MetricsDisplay.entries(new Choice(Level.OFF), readings(SMOOTH), steady(60, 16_700)));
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
        List<Bar> columns = MetricsDisplay.columns(bars, 3);
        assertEquals(List.of(State.FINE, State.BAD, State.FINE), states(columns));
        assertEquals(1f, columns.get(1).height());
        // (there is room for each)
        assertEquals(bars, MetricsDisplay.columns(bars, 6));
        assertEquals(bars, MetricsDisplay.columns(bars, 100));
        // (and however they divide, none is lost)
        assertEquals(1, MetricsDisplay.columns(bars, 4).stream().filter(b -> b.state() == State.BAD).count());
    }

    @Test
    void theSameFramesGiveTheSameEntries() {
        assertEquals(minimal(SMOOTH, 16_700, 20_000), minimal(SMOOTH, 16_700, 20_000));
    }

    @Test
    void theChoiceIsReadFromTheFileAndAnUnknownOneIsOff() throws Exception {
        assertEquals(new Choice(Level.OFF), MetricsDisplay.choice(new OptionsTableTest.FakeConfig(null)));
        assertEquals(new Choice(Level.MINIMAL), MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=minimal\n")));
        assertEquals(new Choice(Level.OFF), MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=sideways\n")));
        assertEquals(NORMAL, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=normal\n")));
        assertEquals(FULL, MetricsDisplay.choice(new OptionsTableTest.FakeConfig("WHITERECOMP_METRICS=full\n")));
    }
}
