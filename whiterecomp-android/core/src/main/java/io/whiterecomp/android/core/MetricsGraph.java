// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.MetricsDisplay.State;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The bars of the Metrics display's graph (MetricsDisplay.java), from the game's frame times: a bar for each of the last frames,
 * its state its time against the middle one of them, so that a game that runs at 30 aims at 33 ms; and, for the pixels the shell
 * has, where each shared bar stands ({@link #picture}, drawn by app/.../MetricsView.java).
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
    /** By this much of it the middle frame time has to move for the scale to move with it. */
    private static final double MOVED = 0.05;
    /** So many frames in the graph are enough to prefer the narrower bars. */
    private static final int MOST = 440;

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

    /**
     * The graph over time, one for each showing. The hook hands over the last frames' times without saying how many came since
     * the last time, so this counts them itself, by where the old times stand among the new ones: a frame keeps its number while
     * it is in the graph, and {@link #picture} groups the frames by it. The scale, the middle frame time, holds until the frame rate
     * is another one: taken anew each time, it would move by hundredths and every bar with it.
     */
    static final class Trace {
        private long[] before = new long[0];
        private long came; // (frames so far, the times away left out)
        private double middle;

        /** The bars of these frames' times, as the hook gives them; null and empty give none. */
        List<Bar> take(long[] intervals) {
            if (intervals == null || intervals.length == 0) return Collections.emptyList();
            for (int i = intervals.length - newSince(intervals); i < intervals.length; i++) {
                if (intervals[i] <= GAP) came++;
            }
            before = intervals.clone();
            long[] kept = frames(intervals);
            double now = middle(kept);
            if (middle == 0 || Math.abs(now - middle) > MOVED * middle) middle = now;
            List<Bar> bars = new ArrayList<>(kept.length);
            for (long time : kept) {
                State state = time >= 2 * middle && middle > 0 ? State.BAD : time > LATE * middle ? State.WARNING : State.FINE;
                bars.add(new Bar(middle > 0 ? (float) Math.min(1, time / (2 * middle)) : 0, state));
            }
            return new Numbered(came - kept.length, bars);
        }

        /** How many of these times, at their end, weren't there the last time; all of them when none of the old ones is. */
        private int newSince(long[] now) {
            for (int added = Math.max(0, now.length - before.length); added < now.length; added++) {
                int old = now.length - added, from = before.length - old, same = 0;
                while (same < old && now[same] == before[from + same]) same++;
                if (same == old) return added;
            }
            return now.length;
        }
    }

    /** Bars that know the number of their first frame. Two are equal only when that is too: the graph has moved otherwise. */
    private static final class Numbered extends AbstractList<Bar> {
        private final long first;
        private final List<Bar> bars;

        Numbered(long first, List<Bar> bars) {
            this.first = first;
            this.bars = bars;
        }

        @Override
        public Bar get(int index) {
            return bars.get(index);
        }

        @Override
        public int size() {
            return bars.size();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Numbered ? ((Numbered) other).first == first && super.equals(other) : super.equals(other);
        }

        @Override
        public int hashCode() {
            return super.hashCode();
        }
    }

    private static long first(List<Bar> bars) {
        return bars instanceof Numbered ? ((Numbered) bars).first : 0;
    }

    private static double middle(long[] times) {
        if (times.length == 0) return 0;
        long[] sorted = times.clone();
        Arrays.sort(sorted);
        return (sorted[(sorted.length - 1) / 2] + sorted[sorted.length / 2]) / 2.0;
    }

    /**
     * One bar as it is drawn: {@code left} is where it begins, in pixels from the graph's left edge. The first may begin before
     * that edge and the newest end past the right one: the shell cuts them off there.
     */
    public record Column(int left, float height, State state) {}

    /** @param step how wide every bar is, in pixels */
    public record Picture(int step, List<Column> columns) {}

    /**
     * The graph of those bars over {@code wide} pixels, the newest at the right edge: bars of one whole number of pixels, each of
     * one whole number of frames, so that a full bar never changes and all move left together, by whole pixels, with every
     * frame that comes. They are no narrower than {@code narrowest} and at most twice that.
     */
    public static Picture picture(List<Bar> bars, int wide, int narrowest) {
        // (the narrowest bars that show most of the frames; one more bar than fits is needed for the two at the edges)
        int from = Math.max(1, Math.max(narrowest, (wide + FRAMES - 3) / (FRAMES - 2)));
        int step = from, per = 1, shows = 0;
        for (int tried = from; tried <= 2 * from && shows < MOST; tried++) {
            int room = (wide + tried - 1) / tried, each = Math.max(1, (FRAMES - 1) / (room + 1));
            if (Math.min(FRAMES, room * each) > shows) {
                shows = Math.min(FRAMES, room * each);
                step = tried;
                per = each;
            }
        }
        long first = first(bars), total = first + bars.size();
        long moved = Math.round((double) total * step / per);
        List<Column> columns = new ArrayList<>();
        List<Bar> shared = columns(bars, per);
        long group = first / per;
        for (int i = 0; i < shared.size(); i++, group++) {
            // (a bar whose first frames, or the one before them, have left is another bar than it was: it goes)
            if (first > 0 && group * per <= first) continue;
            int left = (int) (wide + group * step - moved);
            if (left + step > 0 && left < wide) columns.add(new Column(left, shared.get(i).height(), shared.get(i).state()));
        }
        return new Picture(step, columns);
    }

    /**
     * Neighbours share a bar, {@code per} frames to each, counted from the graph's first ever, so that the same frames stay
     * together while it moves. A shared bar is bad, and as high as the worst of them, when one of them is, so that a single hitch
     * still shows. It is a warning when one of them is late for good ({@link #madeUp}), and else fine and as high as they are on
     * average: a game held to 60 frames a second has a late frame among nearly any five, with a short one beside it, and nobody
     * sees that.
     */
    static List<Bar> columns(List<Bar> bars, int per) {
        if (per <= 1) return bars;
        long first = first(bars);
        List<Bar> columns = new ArrayList<>();
        for (int from = 0, to; from < bars.size(); from = to) {
            to = (int) Math.min(bars.size(), ((first + from) / per + 1) * per - first);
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
