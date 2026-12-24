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
 * beside it, the graph over the whole width in all the height that is left, and the others as tiles in one or two lines at the
 * bottom, each value under its name. Without a graph the frame rate has its room too. It draws what {@link #show} is given.
 * What isn't fine has the Metrics display's color, on a tinted tile with an edge: a thin one for a warning, a strong one for a
 * bad number.
 * The graph is drawn twelve times a second over the running game, so drawing makes no objects.
 */
final class CompanionMetricsView extends View {
    private static final float CAPITAL = 0.71f; // (as MetricsView's)

    private static final int IN_ONE_LINE = 4;
    /** Of a tile's height, from its top: the baselines of its name and its value. */
    private static final float NAME_AT = 0.38f, VALUE_AT = 0.83f;

    private final Paint label, value;
    private final Paint ground = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lines = new Paint(); // (no smoothing: the bars stand on whole pixels)
    private final MetricsView.Graph graph = new MetricsView.Graph();
    private final int calm, bright, quiet, fineGround, warningGround, badGround;
    private final int bar, gap, rateHigh, tileHigh, tilePad, round, thin, strong;
    private final float rateText, rateAloneText, besideText, nameText, valueText;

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
        fineGround = c.getColor(CompanionStyle.CARD);
        warningGround = c.getColor(CompanionStyle.WARNING_GROUND);
        badGround = c.getColor(CompanionStyle.BAD_GROUND);
        bar = Math.max(1, Ui.dp(c, CompanionStyle.METRICS_BAR_DP));
        gap = Ui.dp(c, CompanionStyle.GAP_DP);
        rateHigh = Ui.dp(c, CompanionStyle.METRICS_RATE_HIGH_DP);
        tileHigh = Ui.dp(c, CompanionStyle.METRICS_TILE_DP);
        tilePad = Ui.dp(c, CompanionStyle.METRICS_TILE_PAD_DP);
        round = Ui.dp(c, CompanionStyle.RADIUS_DP / 2);
        thin = Ui.dp(c, CompanionStyle.EDGE_DP);
        strong = Ui.dp(c, CompanionStyle.STRONG_EDGE_DP);
        rateText = sp(CompanionStyle.METRICS_RATE_SP);
        rateAloneText = sp(CompanionStyle.METRICS_RATE_ALONE_SP);
        besideText = sp(CompanionStyle.METRICS_BESIDE_SP);
        nameText = sp(CompanionStyle.LABEL_SP);
        valueText = sp(CompanionStyle.NUMBER_SP);
        edge.setStyle(Paint.Style.STROKE);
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

    /** The lines of tiles at the bottom, and how many tiles are in one: as even as they can be. */
    private int lines() {
        return (rows.size() + IN_ONE_LINE - 1) / IN_ONE_LINE;
    }

    private int inALine() {
        return lines() == 0 ? 0 : (rows.size() + lines() - 1) / lines();
    }

    /** Where the tiles begin. */
    private int tilesTop() {
        return getHeight() - lines() * tileHigh - Math.max(0, lines() - 1) * gap;
    }

    private int graphTop() {
        return rate == null && beside.isEmpty() ? 0 : rateHigh + gap;
    }

    private int graphHigh() {
        return tilesTop() - gap - graphTop();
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
        // (all three numbers stand on one line; with no graph they have its room too)
        int high = bars != null ? rateHigh : tilesTop() - gap;
        float text = bars != null ? rateText : rateAloneText, baseline = (high + CAPITAL * text) / 2;
        value.setTextAlign(Paint.Align.LEFT);
        if (rate != null) {
            value.setTextSize(text);
            value.setColor(MetricsView.color(rate.state(), bright));
            canvas.drawText(rate.value(), 0, baseline, value);
            float after = value.measureText(rate.value()) + gap;
            label.setTextSize(valueText);
            label.setColor(quiet);
            canvas.drawText(rate.label(), after, baseline, label);
        }
        // (over the last of the four columns the tiles have when all are there)
        int column = (wide - (IN_ONE_LINE - 1) * gap) / IN_ONE_LINE;
        label.setTextSize(valueText);
        label.setColor(quiet);
        for (int i = 0; i < beside.size(); i++) {
            MetricsDisplay.Entry entry = beside.get(i);
            float left = (IN_ONE_LINE - beside.size() + i) * (column + gap) + tilePad;
            drawValue(canvas, entry, left, baseline, column - tilePad, besideText);
            canvas.drawText(entry.label(), left, baseline - CAPITAL * besideText - gap, label);
        }
        if (bars != null && graphHigh() > 0) {
            canvas.save();
            canvas.translate(0, graphTop());
            graph.draw(canvas, lines, calm);
            canvas.restore();
        }
        int each = inALine();
        for (int i = 0; i < rows.size(); i++) {
            float tile = (wide - (each - 1f) * gap) / each;
            drawTile(canvas, rows.get(i), i % each * (tile + gap), tilesTop() + i / each * (tileHigh + gap), tile);
        }
    }

    private void drawTile(Canvas canvas, MetricsDisplay.Entry entry, float left, float top, float wide) {
        boolean fine = entry.state() == MetricsDisplay.State.FINE, bad = entry.state() == MetricsDisplay.State.BAD;
        ground.setColor(fine ? fineGround : bad ? badGround : warningGround);
        canvas.drawRoundRect(left, top, left + wide, top + tileHigh, round, round, ground);
        if (!fine) {
            float line = bad ? strong : thin, in = line / 2;
            edge.setStrokeWidth(line);
            edge.setColor(MetricsView.color(entry.state(), bright));
            canvas.drawRoundRect(left + in, top + in, left + wide - in, top + tileHigh - in, round, round, edge);
        }
        label.setTextSize(nameText);
        label.setColor(quiet);
        canvas.drawText(entry.label(), left + tilePad, top + NAME_AT * tileHigh, label);
        drawValue(canvas, entry, left + tilePad, top + VALUE_AT * tileHigh, wide - 2 * tilePad, valueText);
    }

    /** What is too wide, as the clocks of many cores or a driver's name, is smaller, not cut off. */
    private void drawValue(Canvas canvas, MetricsDisplay.Entry entry, float left, float baseline, float room, float text) {
        value.setTextSize(text);
        value.setColor(MetricsView.color(entry.state(), bright));
        float needs = value.measureText(entry.value());
        if (needs > room && room > 0) value.setTextSize(text * room / needs);
        canvas.drawText(entry.value(), left, baseline, value);
    }
}
