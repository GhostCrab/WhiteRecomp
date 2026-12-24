// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import io.whiterecomp.android.core.MetricsDisplay;
import java.util.Collections;
import java.util.List;

/**
 * The Metrics display itself: the core's items (MetricsDisplay) on a dark see-through ground, a row each, and the graph. It decides
 * nothing about what is shown; it draws what {@link #show} is given, and draws again only when that is something else. It is a
 * plain View with no window of its own, so it can be shown anywhere; over the game it is MetricsOverlay's.
 *
 * <p>The look: the frame rate is large, every other row small, its label quiet and its value bright. What is fine stays calm, the
 * graph too, in a deep blue; only what isn't takes a strong color. Color is never the only sign: a late frame's bar is higher, and a
 * number that isn't fine has a mark before its label, half as high as the text for a warning, as high for a bad one.
 *
 * <p>Its width only grows while the Player's choice stays, so that a changing number doesn't make it jitter; another choice
 * ({@link #startOver}) begins it anew. Over the game it is drawn four times a
 * second, so drawing makes no objects: the graph's bars are laid out once, in {@link #show}.
 */
final class MetricsView extends View {
    // The measures, in dp. Full's eleven rows and the graph come to 222: at twice the size that still fits the Thor Max's 468.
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

    // The colors, beside the App's own (res/values/colors.xml). On this ground over pure white, a label has a contrast of 4.8, a
    // value of 9.7, a warning of 6.5 and a bad one of 3.8.
    private static final int GROUND_ALPHA = 0xCC;
    private static final int WARNING = 0xFFFFC107;
    private static final int BAD = 0xFFFF6B5E;

    private static final float CAPITAL = 0.71f; // (a capital's and a digit's height in Android's font, of the text size)
    private static final int GRAPH_FRAMES = 512; // (a frame's share of the graph's width, however many there are yet)
    private static final int STATES = MetricsDisplay.State.values().length;

    private final float unit; // (a dp in pixels: every measure goes by it)
    private final int side, bar;
    private final int ground, bright, calm; // (a value's color and a bar's, while they are fine)
    private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lines = new Paint(); // (no smoothing: the bars stand on whole pixels)
    private final Paint label, value;
    private final float[][] bars = new float[STATES][]; // (for each state its bars as upright lines, from the graph's own top)
    private final int[] barCount = new int[STATES];
    private List<MetricsDisplay.Entry> entries = Collections.emptyList();
    private int width;
    private boolean over; // (the width is to begin anew with what comes next)

    MetricsView(Context context) {
        super(context);
        unit = context.getResources().getDisplayMetrics().density;
        side = Math.round(SIDE * unit);
        bar = Math.max(1, Math.round(BAR * unit));
        ground = GROUND_ALPHA << 24 | context.getColor(R.color.background) & 0x00FFFFFF;
        bright = context.getColor(R.color.text);
        calm = context.getColor(R.color.ice_deep);
        label = text(context, R.color.text_quiet, 500, Paint.Align.LEFT);
        value = text(context, R.color.text, 700, Paint.Align.RIGHT);
        lines.setStrokeWidth(bar);
        width = Math.round(NARROWEST * unit);
    }

    /** The Player picked something else to see: the width goes by what comes next, not by what was there. */
    void startOver() {
        over = true;
    }

    private Paint text(Context context, int color, int weight, Paint.Align align) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(context.getColor(color));
        paint.setTextSize(TEXT * unit);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
        paint.setFontFeatureSettings("tnum"); // (every digit as wide as the others)
        paint.setTextAlign(align);
        return paint;
    }

    void show(List<MetricsDisplay.Entry> now) {
        if (now.equals(entries) && !over) return;
        int before = height(entries), wide = width;
        if (over) width = Math.round(NARROWEST * unit);
        over = false;
        entries = now;
        for (MetricsDisplay.Entry entry : now) {
            if (entry.item() == MetricsDisplay.Item.GRAPH) continue;
            value.setTextSize(textSize(entry));
            width = Math.max(width, (int) Math.ceil(label.measureText(entry.label()) + BETWEEN * unit + value.measureText(entry.value()) + 2 * side));
        }
        for (MetricsDisplay.Entry entry : now) {
            if (entry.item() == MetricsDisplay.Item.GRAPH) layOutBars(entry.bars());
        }
        if (before != height(now) || wide != width) requestLayout();
        invalidate();
    }

    private static boolean head(MetricsDisplay.Entry entry) {
        return entry.item() == MetricsDisplay.Item.FPS;
    }

    private float textSize(MetricsDisplay.Entry entry) {
        return (head(entry) ? HEAD_TEXT : TEXT) * unit;
    }

    private float height(MetricsDisplay.Entry entry) {
        return (entry.item() == MetricsDisplay.Item.GRAPH ? GRAPH + 2 * GRAPH_AIR : head(entry) ? HEAD_ROW : ROW) * unit;
    }

    private int height(List<MetricsDisplay.Entry> of) {
        if (of.isEmpty()) return 0;
        float height = 2 * END * unit;
        for (MetricsDisplay.Entry entry : of) height += height(entry);
        return Math.round(height);
    }

    /** The newest frame at the right edge. Neighbours share a bar (the core's columns), as wide as {@link #BAR}. */
    private void layOutBars(List<MetricsDisplay.Bar> frames) {
        int room = Math.min(GRAPH_FRAMES, Math.max(1, (width - 2 * side) / bar));
        List<MetricsDisplay.Bar> columns = MetricsDisplay.columns(frames, Math.max(1, Math.round((float) frames.size() * room / GRAPH_FRAMES)));
        for (int state = 0; state < STATES; state++) {
            barCount[state] = 0;
            if (bars[state] == null || bars[state].length < 4 * room) bars[state] = new float[4 * room];
        }
        int high = Math.round(GRAPH * unit);
        float x = width - side - (columns.size() - 0.5f) * bar;
        for (MetricsDisplay.Bar column : columns) {
            int state = column.state().ordinal(), at = 4 * barCount[state]++;
            bars[state][at] = bars[state][at + 2] = x;
            bars[state][at + 1] = high - Math.max(1, Math.round(column.height() * high));
            bars[state][at + 3] = high;
            x += bar;
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(entries.isEmpty() ? 0 : width, height(entries));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (entries.isEmpty()) return;
        shape.setColor(ground);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), ROUND * unit, ROUND * unit, shape);
        float top = END * unit;
        for (int i = 0; i < entries.size(); i++) {
            MetricsDisplay.Entry entry = entries.get(i);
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
        if (entry.state() == MetricsDisplay.State.FINE) return;
        float high = CAPITAL * TEXT * unit * (entry.state() == MetricsDisplay.State.BAD ? 1 : 0.5f), left = (side - MARK * unit) / 2;
        shape.setColor(value.getColor());
        canvas.drawRect(left, baseline - high, left + MARK * unit, baseline, shape);
    }

    private void drawGraph(Canvas canvas, float top) {
        canvas.save();
        canvas.translate(0, top);
        drawBars(canvas, MetricsDisplay.State.FINE);
        drawBars(canvas, MetricsDisplay.State.WARNING);
        drawBars(canvas, MetricsDisplay.State.BAD);
        canvas.restore();
    }

    private void drawBars(Canvas canvas, MetricsDisplay.State state) {
        lines.setColor(color(state, calm));
        canvas.drawLines(bars[state.ordinal()], 0, 4 * barCount[state.ordinal()], lines);
    }

    /** @param otherwise the color of what is fine */
    private static int color(MetricsDisplay.State state, int otherwise) {
        return state == MetricsDisplay.State.BAD ? BAD : state == MetricsDisplay.State.WARNING ? WARNING : otherwise;
    }
}
