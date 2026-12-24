// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): what the Metrics display says, from the frames and the Player's choice.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.DeviceMetrics.Frames;
import io.whiterecomp.android.core.MetricsDisplay.Bar;
import io.whiterecomp.android.core.MetricsDisplay.Choice;
import io.whiterecomp.android.core.MetricsDisplay.Entry;
import io.whiterecomp.android.core.MetricsDisplay.Item;
import io.whiterecomp.android.core.MetricsDisplay.Level;
import io.whiterecomp.android.core.MetricsDisplay.State;
import java.util.Arrays;
import java.util.List;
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
    }
}
