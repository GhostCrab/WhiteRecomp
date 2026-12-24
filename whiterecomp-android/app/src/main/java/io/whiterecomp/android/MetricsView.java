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
 * <p>Its width only grows while it lives, so that a changing number doesn't make it jitter.
 */
final class MetricsView extends View {
    private static final int GROUND = 0xB0000000;
    private static final int LABEL = 0xFFB8C4D4;
    private static final int TEXT = 0xFFF2F6FA;
    private static final int WARNING = 0xFFFFC107;
    private static final int BAD = 0xFFF44336;
    private static final int GRAPH_FRAMES = 512; // (a frame's share of the graph's width, however many there are yet)

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float padding, row, graph, gap;
    private List<MetricsDisplay.Entry> entries = Collections.emptyList();
    private int width;

    MetricsView(Context context) {
        super(context);
        float dp = context.getResources().getDisplayMetrics().density;
        padding = 8 * dp;
        row = 18 * dp;
        graph = 28 * dp;
        gap = 16 * dp;
        paint.setTextSize(14 * dp);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        paint.setFontFeatureSettings("tnum");
        width = Math.round(128 * dp);
    }

    void show(List<MetricsDisplay.Entry> now) {
        if (now.equals(entries)) return;
        int before = height(entries), wide = width;
        entries = now;
        for (MetricsDisplay.Entry entry : now) {
            if (entry.item() != MetricsDisplay.Item.GRAPH) {
                width = Math.max(width, (int) Math.ceil(paint.measureText(entry.label()) + gap + paint.measureText(entry.value()) + 2 * padding));
            }
        }
        if (before != height(now) || wide != width) requestLayout();
        invalidate();
    }

    private int height(List<MetricsDisplay.Entry> of) {
        if (of.isEmpty()) return 0;
        float height = 2 * padding;
        for (MetricsDisplay.Entry entry : of) height += entry.item() == MetricsDisplay.Item.GRAPH ? graph : row;
        return Math.round(height);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setMeasuredDimension(entries.isEmpty() ? 0 : width, height(entries));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (entries.isEmpty()) return;
        paint.setColor(GROUND);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), padding, padding, paint);
        float top = padding;
        for (MetricsDisplay.Entry entry : entries) {
            if (entry.item() == MetricsDisplay.Item.GRAPH) {
                drawGraph(canvas, entry.bars(), top);
                top += graph;
                continue;
            }
            float baseline = top + row * 0.75f;
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(LABEL);
            canvas.drawText(entry.label(), padding, baseline, paint);
            paint.setTextAlign(Paint.Align.RIGHT);
            paint.setColor(color(entry.state()));
            canvas.drawText(entry.value(), getWidth() - padding, baseline, paint);
            top += row;
        }
    }

    /** The newest frame at the right edge; where there are more frames than pixels, neighbours share one (the core's columns). */
    private void drawGraph(Canvas canvas, List<MetricsDisplay.Bar> bars, float top) {
        float span = getWidth() - 2 * padding;
        int room = Math.min(GRAPH_FRAMES, Math.max(1, (int) span));
        List<MetricsDisplay.Bar> columns = MetricsDisplay.columns(bars, Math.max(1, Math.round((float) bars.size() * room / GRAPH_FRAMES)));
        float step = span / room, left = getWidth() - padding - columns.size() * step, bottom = top + graph;
        for (MetricsDisplay.Bar bar : columns) {
            paint.setColor(color(bar.state()));
            canvas.drawRect(left, bottom - Math.max(1, bar.height() * (graph - 2)), left + step, bottom, paint);
            left += step;
        }
    }

    private static int color(MetricsDisplay.State state) {
        return state == MetricsDisplay.State.BAD ? BAD : state == MetricsDisplay.State.WARNING ? WARNING : TEXT;
    }
}
