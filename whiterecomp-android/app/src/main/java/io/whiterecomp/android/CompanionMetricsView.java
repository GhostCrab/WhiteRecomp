// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import io.whiterecomp.android.core.MetricsDisplay;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The metrics page's picture of the core's items (MetricsDisplay): the frame rate very large, with the 1% low and the frame time
 * beside it, the graph over the whole width in all the height that is left, and the other rows in two columns at the bottom.
 * It draws what {@link #show} is given. What isn't fine has the Metrics display's color and, as there, a mark before its label.
 * The graph is drawn twelve times a second over the running game, so drawing makes no objects.
 */
final class CompanionMetricsView extends View {
    private static final float CAPITAL = 0.71f; // (as MetricsView's)

    private final Paint label, value;
    private final Paint mark = new Paint();
    private final Paint lines = new Paint(); // (no smoothing: the bars stand on whole pixels)
    private final MetricsView.Graph graph = new MetricsView.Graph();
    private final int calm, bright, quiet;
    private final int bar, gap, rateHigh, rowHigh;
    private final float rateText, rowText;

    private MetricsDisplay.Entry rate, bars; // (null: not there)
    private final List<MetricsDisplay.Entry> beside = new ArrayList<>(2);
    private final List<MetricsDisplay.Entry> rows = new ArrayList<>();
    private List<MetricsDisplay.Entry> entries = Collections.emptyList();
    private boolean cantDraw; // (said in the App's log once)

    CompanionMetricsView(Context c) {
        super(c);
        calm = c.getColor(CompanionStyle.GRAPH_CALM);
        bright = c.getColor(CompanionStyle.INK);
        quiet = c.getColor(CompanionStyle.INK_QUIET);
        bar = Math.max(1, Ui.dp(c, CompanionStyle.METRICS_BAR_DP));
        gap = Ui.dp(c, CompanionStyle.GAP_DP);
        rateHigh = Ui.dp(c, CompanionStyle.METRICS_RATE_HIGH_DP);
        rowHigh = Ui.dp(c, CompanionStyle.METRICS_ROW_DP);
        rateText = sp(CompanionStyle.METRICS_RATE_SP);
        rowText = sp(CompanionStyle.METRICS_TEXT_SP);
        label = text(500);
        value = text(700);
        lines.setStrokeWidth(bar);
    }

    private float sp(float size) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, getResources().getDisplayMetrics());
    }

    private static Paint text(int weight) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
        paint.setFontFeatureSettings("tnum");
        return paint;
    }

    void show(List<MetricsDisplay.Entry> now) {
        entries = now;
        rate = null;
        bars = null;
        beside.clear();
        rows.clear();
        for (MetricsDisplay.Entry entry : now) {
            switch (entry.item()) {
                case FPS: rate = entry; break;
                case GRAPH: bars = entry; break;
                case LOW:
                case FRAME_TIME: beside.add(entry); break;
                default: rows.add(entry);
            }
        }
        layOutGraph();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int wide, int high, int oldWide, int oldHigh) {
        layOutGraph();
    }

    private int graphTop() {
        return rateHigh + gap;
    }

    private int graphHigh() {
        return getHeight() - graphTop() - (rows.size() + 1) / 2 * rowHigh - 2 * gap;
    }

    private void layOutGraph() {
        if (bars == null || getWidth() == 0 || graphHigh() <= 0) return;
        graph.layOut(bars.bars(), getWidth(), getWidth(), graphHigh(), bar);
    }

    /** Android calls this on the main thread, where nothing of the page's may end the game. */
    @Override
    protected void onDraw(Canvas canvas) {
        try {
            if (!entries.isEmpty()) draw(canvas, getWidth());
        } catch (RuntimeException e) {
            if (!cantDraw) Log.w(LauncherActivity.TAG, "the Companion's metrics page can't be drawn", e);
            cantDraw = true;
        }
    }

    private void draw(Canvas canvas, int wide) {
        if (rate != null) {
            value.setTextSize(rateText);
            value.setTextAlign(Paint.Align.LEFT);
            value.setColor(MetricsView.color(rate.state(), bright));
            float baseline = (rateHigh + CAPITAL * rateText) / 2;
            canvas.drawText(rate.value(), 0, baseline, value);
            label.setTextSize(rowText);
            label.setColor(quiet);
            canvas.drawText(rate.label(), value.measureText(rate.value()) + gap, baseline, label);
        }
        int column = (wide - 2 * gap) / 2;
        float top = (rateHigh - beside.size() * rowHigh) / 2f;
        for (int i = 0; i < beside.size(); i++) drawRow(canvas, beside.get(i), wide - column, top + i * rowHigh, column);
        if (bars != null && graphHigh() > 0) {
            canvas.save();
            canvas.translate(0, graphTop());
            graph.draw(canvas, lines, calm);
            canvas.restore();
        }
        int below = getHeight() - gap - (rows.size() + 1) / 2 * rowHigh;
        for (int i = 0; i < rows.size(); i++) drawRow(canvas, rows.get(i), i % 2 * (wide - column), below + i / 2 * rowHigh, column);
    }

    private void drawRow(Canvas canvas, MetricsDisplay.Entry entry, float left, float top, int wide) {
        float baseline = top + (rowHigh + CAPITAL * rowText) / 2;
        float inset = gap; // (the mark's place)
        if (entry.state() != MetricsDisplay.State.FINE) {
            float high = CAPITAL * rowText * (entry.state() == MetricsDisplay.State.BAD ? 1 : 0.5f);
            mark.setColor(MetricsView.color(entry.state(), bright));
            canvas.drawRect(left, baseline - high, left + gap / 3f, baseline, mark);
        }
        label.setTextSize(rowText);
        label.setColor(quiet);
        canvas.drawText(entry.label(), left + inset, baseline, label);
        value.setTextSize(rowText);
        value.setTextAlign(Paint.Align.RIGHT);
        value.setColor(MetricsView.color(entry.state(), bright));
        float room = wide - inset - label.measureText(entry.label()) - gap, needs = value.measureText(entry.value());
        if (needs > room && room > 0) value.setTextSize(rowText * room / needs); // (a long driver's name is smaller, not cut off)
        canvas.drawText(entry.value(), left + wide, baseline, value);
    }
}
