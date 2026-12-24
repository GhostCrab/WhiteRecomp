// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.Log;
import android.view.View;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.MetricsGraph;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Metrics display itself: the core's items (MetricsDisplay) on a dark see-through ground, as a table, a row each and the graph,
 * or as a pill, one line of them. It decides nothing about what is shown; it draws what {@link #show} is given (of a pill's line
 * that is too wide, what MetricsDisplay.fitting keeps of it, and of a table that is too high what MetricsDisplay.fittingHigh
 * keeps), and draws again only when that is something else. It is a plain View with no window of its own, so it can be shown
 * anywhere: over the game it is MetricsOverlay's, on the options page MetricsSample's. Every measure goes by the size picked
 * ({@link #size}).
 *
 * <p>The look: the frame rate is large, every other row small, its label quiet and its value bright. What is fine stays calm, the
 * graph too, in a deep blue; only what isn't takes a strong color. Color is never the only sign: a late frame's bar is higher, and a
 * number that isn't fine has a mark before its label, half as high as the text for a warning, as high for a bad one. In the pill,
 * where it may come by itself, it stands in a box: a tinted one for a warning, a full one for a bad number. What has no word
 * there has a sign: a thermometer (the chip's temperature), a battery.
 *
 * <p>Its width only grows while the Player's choice stays, so that a changing number doesn't make it jitter; in the pill each
 * item's does, one that warns aside, so that the line is as narrow again once the warning is over. Another choice
 * ({@link #startOver}) begins the widths anew. Over the game it is drawn four times a
 * second, so drawing makes no objects: the graph's bars are laid out once, in {@link #show}.
 */
final class MetricsView extends View {
    // The measures, in dp at 100%. Full's eleven rows and the graph come to 222: at twice the size that still fits the Thor Max's 468.
    private static final float SIDE = 9; // (between the ground's edge and what is on it)
    private static final float END = 6; // (the same above the first row and below the last: a row has some air of its own)
    private static final float ROUND = 8;
    private static final float ROW = 16;
    private static final float TEXT = 13;
    private static final float HEAD_ROW = 22; // (the frame rate's)
    private static final float HEAD_TEXT = 20;
    private static final float BETWEEN = 14; // (at least, between a label and its value)
    private static final float GRAPH = 22;
    private static final float GRAPH_AIR = 3; // (above it and below)
    private static final float BAR = 1; // (neighbouring frames share one: a frame alone would be too thin to see)
    private static final float MARK = 2.5f;
    private static final float NARROWEST = 120;
    // The pill's, beside those.
    private static final float PILL_HIGH = 26;
    private static final float PILL_SIDE = 12;
    private static final float PILL_BETWEEN = 12; // (two items)
    private static final float PILL_WORD = 4; // (an item's number and the word or sign before it, or the word after it)
    private static final float PILL_HEAD_TEXT = 16; // (the frame rate's)
    private static final float SIGN = 7; // (wide; as high as the text)
    private static final float BOX_HIGH = 20;
    private static final float BOX_AIR = 5; // (between its number and its ends)
    private static final float PILL_GRAPH = 64; // (wide)
    private static final float PILL_GRAPH_HIGH = 16;

    // The colors, beside the App's own (res/values/colors.xml). On this ground over pure white, a label has a contrast of 4.8, a
    // value of 9.7, a warning of 6.5 and a bad one of 3.8.
    private static final int GROUND_ALPHA = 0xCC;
    private static final int WARNING = 0xFFFFC107; // (the metrics page has these too, by color(), and the Companion's other pages by colors.xml's warning and bad)
    private static final int BAD = 0xFFFF6B5E;
    private static final int TINT_ALPHA = 0x3C; // (a warning's box)

    private static final float CAPITAL = 0.71f; // (a capital's and a digit's height in Android's font, of the text size)
    private static final int STATES = MetricsDisplay.State.values().length;

    private float unit; // (a dp in pixels, at the size picked: every measure goes by it)
    private int side, bar;
    private int percent = 100;
    private int tallest = Integer.MAX_VALUE; // (how high a table may be)
    private List<MetricsDisplay.Entry> rows = Collections.emptyList(); // (what of the table's there is room for)
    private final int ground, bright, calm, quiet, dark; // (a value's color and a bar's while they are fine; a label's; that on a bad number's box)
    private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lines = new Paint(); // (no smoothing: the bars stand on whole pixels)
    private final Paint label, value;
    private final Graph graph = new Graph();
    private List<MetricsDisplay.Entry> entries = Collections.emptyList();
    private MetricsDisplay.Style style = MetricsDisplay.Style.TABLE;
    private int width; // (the table's)
    private final Map<MetricsDisplay.Item, Integer> widths = new EnumMap<>(MetricsDisplay.Item.class); // (each item's in the pill, while fine)
    private List<MetricsDisplay.Entry> line = Collections.emptyList(); // (what of the pill's items there is room for)
    private int[] lefts = new int[0]; // (where each of them begins)
    private int pillWidth;
    private boolean over; // (the widths are to begin anew with what comes next)
    private boolean cantDraw; // (said in the App's log once)

    MetricsView(Context context) {
        super(context);
        ground = GROUND_ALPHA << 24 | context.getColor(R.color.background) & 0x00FFFFFF;
        bright = context.getColor(R.color.text);
        calm = context.getColor(R.color.ice_deep);
        quiet = context.getColor(R.color.text_quiet);
        dark = context.getColor(R.color.background);
        label = text(context, R.color.text_quiet, 500, Paint.Align.LEFT);
        value = text(context, R.color.text, 700, Paint.Align.RIGHT);
        measures();
    }

    private void measures() {
        unit = getResources().getDisplayMetrics().density * percent / 100;
        side = Math.round(SIDE * unit);
        bar = Math.max(1, Math.round(BAR * unit));
        label.setTextSize(TEXT * unit);
        width = Math.round(NARROWEST * unit);
        widths.clear();
    }

    /**
     * How large it is to be, and how high a table may be there: what doesn't fit that is left out from the bottom up. A new
     * size begins its widths anew.
     *
     * @param percent of the size it has by itself
     * @param tallest in pixels
     */
    void size(int percent, int tallest) {
        if (percent == this.percent && tallest == this.tallest) return;
        this.tallest = tallest;
        if (percent != this.percent) {
            this.percent = percent;
            measures();
        }
        layOut();
    }

    /** The Player picked something else to see: the width goes by what comes next, not by what was there. */
    void startOver() {
        over = true;
    }

    private Paint text(Context context, int color, int weight, Paint.Align align) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(context.getColor(color));
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
        paint.setFontFeatureSettings("tnum"); // (every digit as wide as the others)
        paint.setTextAlign(align);
        return paint;
    }

    void show(MetricsDisplay.Style as, List<MetricsDisplay.Entry> now) {
        if (as == style && now.equals(entries) && !over) return;
        if (over) {
            width = Math.round(NARROWEST * unit);
            widths.clear();
            over = false;
        }
        style = as;
        entries = now;
        layOut();
    }

    private void layOut() {
        if (style == MetricsDisplay.Style.PILL) layOutPill();
        else layOutTable();
        if (getMeasuredWidth() != measuredWide() || getMeasuredHeight() != measuredHigh()) requestLayout();
        invalidate();
    }

    private void layOutTable() {
        rows = MetricsDisplay.fittingHigh(entries, entry -> (int) Math.ceil(height(entry)), tallest - (int) Math.ceil(2 * END * unit));
        for (MetricsDisplay.Entry entry : rows) {
            if (entry.item() == MetricsDisplay.Item.GRAPH) continue;
            value.setTextSize(textSize(entry));
            width = Math.max(width, (int) Math.ceil(label.measureText(entry.label()) + BETWEEN * unit + value.measureText(entry.value()) + 2 * side));
        }
        for (MetricsDisplay.Entry entry : rows) {
            if (entry.item() == MetricsDisplay.Item.GRAPH) graph.layOut(entry.bars(), width - side, width - 2 * side, Math.round(GRAPH * unit), bar);
        }
    }

    private void layOutPill() {
        int end = Math.round(PILL_SIDE * unit), between = Math.round(PILL_BETWEEN * unit);
        int room = (int) (MetricsDisplay.PILL_WIDEST * getResources().getDisplayMetrics().widthPixels) - 2 * end;
        line = MetricsDisplay.fitting(entries, this::wideInThePill, between, room);
        if (lefts.length < line.size()) lefts = new int[line.size()];
        int x = end;
        for (int i = 0; i < line.size(); i++) {
            MetricsDisplay.Entry entry = line.get(i);
            int wide = wideInThePill(entry);
            lefts[i] = x;
            if (entry.item() == MetricsDisplay.Item.GRAPH) graph.layOut(entry.bars(), x + wide, wide, Math.round(PILL_GRAPH_HIGH * unit), bar);
            x += wide + between;
        }
        pillWidth = line.isEmpty() ? 0 : x - between + end;
    }

    private int wideInThePill(MetricsDisplay.Entry entry) {
        if (entry.item() == MetricsDisplay.Item.GRAPH) return Math.round(PILL_GRAPH * unit);
        value.setTextSize(pillTextSize(entry));
        float words = value.measureText(entry.value());
        if (signed(entry)) words += (SIGN + PILL_WORD) * unit;
        if (!entry.label().isEmpty()) words += label.measureText(entry.label()) + PILL_WORD * unit;
        if (!entry.unit().isEmpty()) words += PILL_WORD * unit + label.measureText(entry.unit());
        int wide = (int) Math.ceil(words);
        if (entry.state() == MetricsDisplay.State.FINE) return widths.merge(entry.item(), wide, Math::max);
        return Math.max(wide, widths.getOrDefault(entry.item(), 0));
    }

    private int measuredWide() {
        if (entries.isEmpty()) return 0;
        return style == MetricsDisplay.Style.PILL ? pillWidth : width;
    }

    private int measuredHigh() {
        if (entries.isEmpty()) return 0;
        return style == MetricsDisplay.Style.PILL ? Math.round(PILL_HIGH * unit) : height(rows);
    }

    private static boolean head(MetricsDisplay.Entry entry) {
        return entry.item() == MetricsDisplay.Item.FPS;
    }

    private float textSize(MetricsDisplay.Entry entry) {
        return (head(entry) ? HEAD_TEXT : TEXT) * unit;
    }

    private float pillTextSize(MetricsDisplay.Entry entry) {
        return (head(entry) ? PILL_HEAD_TEXT : TEXT) * unit;
    }

    private static boolean signed(MetricsDisplay.Entry entry) {
        return entry.item() == MetricsDisplay.Item.TEMPERATURE || entry.item() == MetricsDisplay.Item.BATTERY;
    }

    private float height(MetricsDisplay.Entry entry) {
        return (entry.item() == MetricsDisplay.Item.GRAPH ? GRAPH + 2 * GRAPH_AIR : head(entry) ? HEAD_ROW : ROW) * unit;
    }

    private int height(List<MetricsDisplay.Entry> of) {
        float height = 2 * END * unit;
        for (MetricsDisplay.Entry entry : of) height += height(entry);
        return Math.round(height);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(measuredWide(), measuredHigh());
    }

    /** Android calls this on the main thread, where nothing of the display's may end the game. */
    @Override
    protected void onDraw(Canvas canvas) {
        try {
            draw(canvas, entries);
        } catch (RuntimeException e) {
            if (!cantDraw) Log.w(LauncherActivity.TAG, "the Metrics display can't be drawn", e);
            cantDraw = true;
        }
    }

    private void draw(Canvas canvas, List<MetricsDisplay.Entry> of) {
        if (of.isEmpty()) return;
        shape.setColor(ground);
        float round = style == MetricsDisplay.Style.PILL ? getHeight() / 2f : ROUND * unit;
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), round, round, shape);
        if (style == MetricsDisplay.Style.PILL) {
            drawPill(canvas);
            return;
        }
        float top = END * unit;
        for (int i = 0; i < rows.size(); i++) {
            MetricsDisplay.Entry entry = rows.get(i);
            if (entry.item() == MetricsDisplay.Item.GRAPH) drawGraph(canvas, Math.round(top + GRAPH_AIR * unit));
            else drawRow(canvas, entry, top);
            top += height(entry);
        }
    }

    private void drawRow(Canvas canvas, MetricsDisplay.Entry entry, float top) {
        float size = textSize(entry), baseline = Math.round(top + (height(entry) + CAPITAL * size) / 2);
        canvas.drawText(entry.label(), side, baseline, label);
        value.setTextSize(size);
        value.setColor(color(entry.state(), bright));
        canvas.drawText(entry.value(), getWidth() - side, baseline, value);
        drawMark(canvas, entry.state(), (side - MARK * unit) / 2, baseline);
    }

    private void drawPill(Canvas canvas) {
        float baseline = Math.round((getHeight() + CAPITAL * (TEXT + PILL_HEAD_TEXT) / 2 * unit) / 2);
        for (int i = 0; i < line.size(); i++) {
            MetricsDisplay.Entry entry = line.get(i);
            float x = lefts[i];
            if (entry.item() == MetricsDisplay.Item.GRAPH) {
                drawGraph(canvas, Math.round((getHeight() - PILL_GRAPH_HIGH * unit) / 2));
                continue;
            }
            boolean fine = entry.state() == MetricsDisplay.State.FINE, bad = entry.state() == MetricsDisplay.State.BAD;
            int ink = bad ? dark : color(entry.state(), bright);
            if (!fine) drawBox(canvas, x, entry.state(), wideInThePill(entry));
            value.setTextSize(pillTextSize(entry));
            value.setColor(ink);
            label.setColor(fine ? quiet : ink);
            if (signed(entry)) {
                shape.setColor(label.getColor());
                if (entry.item() == MetricsDisplay.Item.BATTERY) drawBattery(canvas, x, baseline);
                else drawThermometer(canvas, x, baseline);
                x += (SIGN + PILL_WORD) * unit;
            }
            if (!entry.label().isEmpty()) {
                canvas.drawText(entry.label(), x, baseline, label);
                x += label.measureText(entry.label()) + PILL_WORD * unit;
            }
            x += value.measureText(entry.value()); // (a value is drawn leftwards from its end)
            canvas.drawText(entry.value(), x, baseline, value);
            if (!entry.unit().isEmpty()) canvas.drawText(entry.unit(), x + PILL_WORD * unit, baseline, label);
        }
        label.setColor(quiet);
    }

    /** Behind a number that isn't fine. */
    private void drawBox(Canvas canvas, float x, MetricsDisplay.State state, int wide) {
        float top = (getHeight() - BOX_HIGH * unit) / 2, round = BOX_HIGH * unit / 2;
        shape.setColor(state == MetricsDisplay.State.BAD ? BAD : TINT_ALPHA << 24 | WARNING & 0x00FFFFFF);
        canvas.drawRoundRect(x - BOX_AIR * unit, top, x + wide + BOX_AIR * unit, top + BOX_HIGH * unit, round, round, shape);
    }

    private void drawBattery(Canvas canvas, float x, float baseline) {
        float high = CAPITAL * TEXT * unit, wide = SIGN * unit;
        canvas.drawRect(x + wide * 0.3f, baseline - high, x + wide * 0.7f, baseline - high * 0.8f, shape);
        canvas.drawRoundRect(x + wide * 0.05f, baseline - high * 0.86f, x + wide * 0.95f, baseline, unit, unit, shape);
    }

    private void drawThermometer(Canvas canvas, float x, float baseline) {
        float high = CAPITAL * TEXT * unit, middle = x + SIGN * unit / 2, bulb = high * 0.29f, stem = high * 0.15f;
        canvas.drawRoundRect(middle - stem, baseline - high, middle + stem, baseline - bulb, stem, stem, shape);
        canvas.drawCircle(middle, baseline - bulb, bulb, shape);
    }

    /** The mark of a number that isn't fine, half as high as the text for a warning, as high for a bad one. */
    private void drawMark(Canvas canvas, MetricsDisplay.State state, float left, float baseline) {
        if (state == MetricsDisplay.State.FINE) return;
        float high = CAPITAL * TEXT * unit * (state == MetricsDisplay.State.BAD ? 1 : 0.5f);
        shape.setColor(color(state, bright));
        canvas.drawRect(left, baseline - high, left + MARK * unit, baseline, shape);
    }

    private void drawGraph(Canvas canvas, float top) {
        canvas.save();
        canvas.translate(0, top);
        graph.draw(canvas, lines, calm);
        canvas.restore();
    }

    /** @param otherwise the color of what is fine */
    static int color(MetricsDisplay.State state, int otherwise) {
        return state == MetricsDisplay.State.BAD ? BAD : state == MetricsDisplay.State.WARNING ? WARNING : otherwise;
    }

    /**
     * A graph's bars as upright lines from its own top, one set for each state: laid out once, so that drawing them makes no
     * objects. The metrics page's too (CompanionMetricsView).
     */
    static final class Graph {
        private final float[][] bars = new float[STATES][];
        private final int[] count = new int[STATES];
        private int left, right, high, step;

        /**
         * The newest frame at the right edge, in the core's bars (MetricsGraph.picture), which fill the width.
         *
         * @param right where the graph ends, {@code wide} how wide and {@code high} how high it is, {@code bar} how wide a bar
         *     is at least, all in pixels
         */
        void layOut(List<MetricsGraph.Bar> frames, int right, int wide, int high, int bar) {
            MetricsGraph.Picture picture = MetricsGraph.picture(frames, wide, bar);
            left = right - wide;
            this.right = right;
            this.high = high;
            step = picture.step();
            for (int state = 0; state < STATES; state++) {
                count[state] = 0;
                if (bars[state] == null || bars[state].length < 4 * picture.columns().size()) bars[state] = new float[4 * picture.columns().size()];
            }
            for (MetricsGraph.Column column : picture.columns()) {
                int state = column.state().ordinal(), at = 4 * count[state]++;
                bars[state][at] = bars[state][at + 2] = left + column.left() + step / 2f;
                bars[state][at + 1] = high - Math.max(1, Math.round(column.height() * high));
                bars[state][at + 3] = high;
            }
        }

        /**
         * @param lines without smoothing; it gets the bars' width here
         * @param calm the color of a frame that is in time
         */
        void draw(Canvas canvas, Paint lines, int calm) {
            // (over the game the half is no pixel more; drawn smaller, as in the options' sample, no gaps open between them)
            lines.setStrokeWidth(step + 0.5f);
            canvas.save();
            canvas.clipRect(left, 0, right, high);
            for (MetricsDisplay.State state : MetricsDisplay.State.values()) {
                int of = state.ordinal();
                if (count[of] == 0) continue;
                lines.setColor(color(state, calm));
                canvas.drawLines(bars[of], 0, 4 * count[of], lines);
            }
            canvas.restore();
        }
    }
}
