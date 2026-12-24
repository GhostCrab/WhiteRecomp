// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.DeviceMetrics.Reading;
import io.whiterecomp.android.core.MetricsDisplay.Choice;
import io.whiterecomp.android.core.MetricsDisplay.Entry;
import io.whiterecomp.android.core.MetricsDisplay.Item;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What the display says as time goes on, a {@link #next} after every {@link #waitMs}: the graph twelve times a second, the
 * numbers twice, and temperature, battery and the driver (which the Runtime may not have said yet) every two seconds. Without a
 * graph nothing is asked for between the numbers. One for each choice, asked on one thread.
 *
 * <p>A {@link #next} that fails throws, and the one after it begins afresh, everything read again: nothing read before the
 * failure is said after it. Whoever asks shows nothing meanwhile, and stops asking once it has {@link #givenUp}.
 */
public final class MetricsFeed {
    /** The device and the running game. */
    public interface Source {
        /** Those of the readings asked for, the others left as not known. */
        DeviceMetrics.Readings read(Set<Reading> wanted);

        /** The last frames' times in microseconds, the oldest first; null when the game doesn't tell them. */
        long[] intervals();
    }

    private static final int TICK_MS = 83;
    private static final int NUMBERS = 6, SLOW = 24; // (every so many ticks)
    /** So many ticks of failures in a row, two seconds, and nothing more is to be expected. */
    static final int FAILURES = SLOW;

    private final Choice choice;
    private final Source source;
    private final boolean graphed;
    private final int step; // (how many ticks it is from one asking to the next)
    private int tick;
    private DeviceMetrics.Readings slow; // (as last read, for the numbers between)
    private DeviceMetrics.Readings readings;
    private List<Entry> shown = Collections.emptyList();
    private int failed; // (ticks in a row)
    private MetricsGraph.Trace trace = new MetricsGraph.Trace();

    public MetricsFeed(Choice choice, Source source) {
        this.choice = choice;
        this.source = source;
        graphed = choice.items().stream().anyMatch(Item::ofTheFramesTimes);
        step = choice.items().contains(Item.GRAPH) ? 1 : NUMBERS;
    }

    /** How long it is until {@link #next} has something new. */
    public int waitMs() {
        return step * TICK_MS;
    }

    /** What is to be shown now. */
    public List<Entry> next() {
        if (!choice.shown()) return Collections.emptyList();
        try {
            List<Entry> now = ask();
            failed = 0;
            return now;
        } catch (RuntimeException e) {
            failed += step;
            tick = 0;
            slow = null;
            readings = null;
            shown = Collections.emptyList();
            trace = new MetricsGraph.Trace();
            throw e;
        }
    }

    /** Whether nothing but failures came for the last two seconds. */
    public boolean givenUp() {
        return failed >= FAILURES;
    }

    private List<Entry> ask() {
        int now = tick;
        tick = (tick + step) % SLOW;
        if (now % NUMBERS != 0) {
            shown = withTheGraph(shown, MetricsDisplay.graph(source.intervals(), trace));
            return shown;
        }
        Set<Reading> wanted = choice.readings();
        if (now != 0) wanted.removeAll(EnumSet.of(Reading.TEMPERATURE, Reading.BATTERY, Reading.DRIVER));
        DeviceMetrics.Readings read = source.read(wanted);
        if (now == 0) slow = read;
        readings = withTheSlow(read, slow);
        shown = MetricsDisplay.entries(choice, readings, graphed ? source.intervals() : null, shown, trace);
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
    private List<Entry> withTheGraph(List<Entry> numbers, List<Entry> graph) {
        List<Entry> mixed = new ArrayList<>();
        for (Item item : choice.style().items()) {
            for (Entry entry : item == Item.GRAPH ? graph : numbers) {
                if (entry.item() == item) mixed.add(entry);
            }
        }
        return Collections.unmodifiableList(mixed);
    }
}
