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
 * What the display says as time goes on, a {@link #next} every {@link #TICK_MS}: the graph with each, the numbers twice a
 * second, and temperature, battery and the driver (which the Runtime may not have said yet) every two seconds. One for
 * each choice, asked on one thread.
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

    public static final int TICK_MS = 250;
    /** So many failures in a row, two seconds of them, and nothing more is to be expected. */
    public static final int FAILURES = 8;
    private static final int NUMBERS = 2, SLOW = 8; // (every so many ticks)

    private final Choice choice;
    private final Source source;
    private final boolean graphed;
    private int tick;
    private DeviceMetrics.Readings slow; // (as last read, for the numbers between)
    private DeviceMetrics.Readings readings;
    private List<Entry> shown = Collections.emptyList();
    private int failed; // (in a row)

    public MetricsFeed(Choice choice, Source source) {
        this.choice = choice;
        this.source = source;
        graphed = choice.items().stream().anyMatch(Item::ofTheFramesTimes);
    }

    /** What is to be shown now. */
    public List<Entry> next() {
        if (!choice.shown()) return Collections.emptyList();
        try {
            List<Entry> now = ask();
            failed = 0;
            return now;
        } catch (RuntimeException e) {
            failed++;
            tick = 0;
            slow = null;
            readings = null;
            shown = Collections.emptyList();
            throw e;
        }
    }

    /** Whether every one of the last {@link #FAILURES} times failed. */
    public boolean givenUp() {
        return failed >= FAILURES;
    }

    private List<Entry> ask() {
        int now = tick;
        tick = (tick + 1) % SLOW;
        if (now % NUMBERS != 0) {
            shown = withTheGraph(shown, MetricsDisplay.entries(choice, readings, graphed ? source.intervals() : null, shown));
            return shown;
        }
        Set<Reading> wanted = choice.readings();
        if (now != 0) wanted.removeAll(EnumSet.of(Reading.TEMPERATURE, Reading.BATTERY, Reading.DRIVER));
        DeviceMetrics.Readings read = source.read(wanted);
        if (now == 0) slow = read;
        readings = withTheSlow(read, slow);
        shown = MetricsDisplay.entries(choice, readings, graphed ? source.intervals() : null, shown);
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
