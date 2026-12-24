// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.MetricsDisplay.State;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The bars of the Metrics display's graph (MetricsDisplay.java), from the game's frame times: a bar for each of the last frames,
 * its state its time against the middle one of them, so that a game that runs at 30 aims at 33 ms; and fewer bars for a graph
 * too narrow for them all. The shell asks for those by the pixels it has (app/.../MetricsView.java).
 */
public final class MetricsGraph {
    private MetricsGraph() {}

    /**
     * One frame in the graph.
     *
     * @param height from 0 to 1, full from twice the middle frame time
     */
    public record Bar(float height, State state) {}

    /** How many frames the graph and what goes by it look back on. */
    static final int FRAMES = 512;
    /** Microseconds. A longer gap is no frame but the App having been away (Home): the game's clock goes on then. */
    private static final long GAP = 1_000_000;
    /** A frame is late past this many times the middle one's time. */
    private static final double LATE = 1.15;

    /** The last frames' times, the oldest first, without the gaps that are no frames. */
    static long[] frames(long[] intervals) {
        if (intervals == null) return new long[0];
        long[] kept = new long[Math.min(FRAMES, intervals.length)];
        int count = 0;
        for (int i = intervals.length - 1; i >= 0 && count < kept.length; i--) {
            if (intervals[i] <= GAP) kept[kept.length - ++count] = intervals[i];
        }
        return Arrays.copyOfRange(kept, kept.length - count, kept.length);
    }

    static List<Bar> bars(long[] kept) {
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
