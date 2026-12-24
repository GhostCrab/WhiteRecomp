// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the graph as it moves. The same frames seen through a window that slides give the same
// bars, further left, at every width and whatever comes in; and the scale holds still until the frame rate is another one.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.MetricsGraph.Bar;
import io.whiterecomp.android.core.MetricsGraph.Column;
import io.whiterecomp.android.core.MetricsGraph.Picture;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MetricsGraphTest {
    /** Width and narrowest bar, in pixels: the metrics page's, the display's table and its pill. */
    private static final int[][] WIDTHS = {{1176, 4}, {236, 2}, {147, 2}};

    /**
     * A game held to 60 frames a second as the hook times one: each frame up to a quarter of one late and made up by the next.
     * Among them a hitch, a late frame alone, a stretch at 30, and a time away (Home).
     */
    private static long[] played(int count) {
        Random random = new Random(45);
        long[] intervals = new long[count];
        long before = 0;
        for (int i = 0; i < count; i++) {
            long late = random.nextInt(4_000);
            intervals[i] = 16_667 + late - before;
            before = late;
        }
        for (int i = 900; i < Math.min(960, count); i++) intervals[i] += 16_667;
        if (count > 1000) {
            intervals[700] = 45_000;
            intervals[800] = 24_000;
            intervals[1000] = 30_000_000;
        }
        return intervals;
    }

    /** What the hook gives after that many frames: the last 512 at most. */
    private static long[] history(long[] intervals, int frames) {
        return Arrays.copyOfRange(intervals, Math.max(0, frames - 512), frames);
    }

    private static Picture picture(MetricsGraph.Trace trace, long[] history, int[] width) {
        return MetricsGraph.picture(trace.take(history), width[0], width[1]);
    }

    @Test
    void framesKeepTheirBarAsTheyMoveLeftAllByTheSameAmount() {
        long[] intervals = played(2000);
        // (as many as come between two updates at 60 and at 30 frames a second, and now and then none or many)
        int[] came = {5, 5, 6, 4, 2, 3, 0, 1, 5, 40};
        for (int[] width : WIDTHS) {
            MetricsGraph.Trace trace = new MetricsGraph.Trace();
            Picture before = null;
            // (from a full history on: of a game's first few frames the middle one is still finding its place)
            int frames = 600, last = 0;
            for (int update = 0; frames <= intervals.length; update++) {
                Picture now = picture(trace, history(intervals, frames), width);
                if (before != null) assertMoved(before, now, frames - last);
                before = now;
                last = frames;
                frames += came[update % came.length];
            }
        }
    }

    /** Every bar but the newest, which may still be filling, is there again that much further left, unchanged. */
    private static void assertMoved(Picture before, Picture now, int came) {
        assertEquals(before.step(), now.step());
        Column marker = before.columns().get(before.columns().size() - 1);
        // (the time away is no frame: it moves nothing)
        for (int by = 0; by <= came * before.step() + before.step(); by++) {
            int shift = by;
            boolean same = before.columns().subList(0, before.columns().size() - 1).stream()
                    .filter(c -> c.left() - shift + before.step() > 0)
                    .allMatch(c -> now.columns().contains(new Column(c.left() - shift, c.height(), c.state())));
            if (same) return;
        }
        throw new AssertionError("not the same bars moved after " + came + " frames; the newest was " + marker);
    }

    @Test
    void theBarsMoveByWhatCameIn() {
        long[] intervals = played(600);
        for (int[] width : WIDTHS) {
            MetricsGraph.Trace trace = new MetricsGraph.Trace();
            intervals[590] = 45_000;
            int first = hitch(picture(trace, history(intervals, 595), width)).left();
            Picture later = picture(trace, history(intervals, 600), width);
            int moved = first - hitch(later).left();
            assertTrue(moved > 0 && moved <= 5 * later.step(), width[0] + ": " + moved);
        }
    }

    private static Column hitch(Picture picture) {
        List<Column> bad = picture.columns().stream().filter(c -> c.state() == MetricsDisplay.State.BAD).collect(java.util.stream.Collectors.toList());
        return bad.get(bad.size() - 1);
    }

    @Test
    void theBarsFillTheWidthSideBySide() {
        long[] intervals = played(600);
        for (int[] width : WIDTHS) {
            Picture picture = picture(new MetricsGraph.Trace(), history(intervals, 600), width);
            List<Column> columns = picture.columns();
            assertTrue(picture.step() >= width[1] && picture.step() <= 2 * width[1], "bars of " + picture.step());
            assertTrue(columns.get(0).left() <= 0, "from " + columns.get(0).left());
            assertTrue(columns.get(columns.size() - 1).left() + picture.step() >= width[0]);
            for (int i = 1; i < columns.size(); i++) assertEquals(columns.get(i - 1).left() + picture.step(), columns.get(i).left());
        }
    }

    @Test
    void aReadingThatBringsNoneOrMoreThanItHoldsGoesOn() {
        long[] intervals = played(2000);
        MetricsGraph.Trace trace = new MetricsGraph.Trace();
        Picture first = picture(trace, history(intervals, 600), WIDTHS[0]);
        assertEquals(first, picture(trace, history(intervals, 600), WIDTHS[0]));
        assertTrue(trace.take(null).isEmpty());
        assertEquals(first, picture(trace, history(intervals, 600), WIDTHS[0]));
        Picture later = picture(trace, history(intervals, 2000), WIDTHS[0]);
        assertEquals(first.columns().size(), later.columns().size(), 1);
    }

    @Test
    void theScaleHoldsStillWhileTheMiddleFrameTimeWavers() {
        MetricsGraph.Trace trace = new MetricsGraph.Trace();
        long[] intervals = new long[600];
        Arrays.fill(intervals, 16_700);
        intervals[500] = 20_000;
        float height = tallest(trace.take(history(intervals, 540)));
        for (int i = 0; i < intervals.length; i++) {
            if (i != 500) intervals[i] = 16_900;
        }
        assertEquals(height, tallest(trace.take(history(intervals, 600))));
    }

    @Test
    void anotherFrameRateTakesANewScale() {
        MetricsGraph.Trace trace = new MetricsGraph.Trace();
        long[] intervals = new long[1200];
        Arrays.fill(intervals, 0, 600, 16_700);
        Arrays.fill(intervals, 600, 1200, 33_300);
        assertEquals(0.5f, tallest(trace.take(history(intervals, 600))));
        assertEquals(0.5f, tallest(trace.take(history(intervals, 1200))));
    }

    private static float tallest(List<Bar> bars) {
        return (float) bars.stream().mapToDouble(Bar::height).max().orElse(0);
    }
}
