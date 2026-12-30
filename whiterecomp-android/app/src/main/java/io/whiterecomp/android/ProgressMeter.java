// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * How far something is: a word at the left, one at the right, a bar below them and a line below that. A Build has it (BuildPane), the shaders
 * after it (ShaderProgressPart) and each driver's pack (ShadersPane), so that they read as one.
 */
final class ProgressMeter {
    private static final int STEPS = 1000; // (finer than percent: one percent of the whole game takes seconds)

    private final TextView left;
    private final TextView right;
    private final ProgressBar bar;
    final TextView line;

    /** Adds it below what {@code column} holds. */
    ProgressMeter(LinearLayout column, int gapDp) {
        Context c = column.getContext();
        LinearLayout words = new LinearLayout(c);
        left = Ui.text(c, "", 16, R.color.text, 700);
        right = Ui.text(c, "", 15, R.color.text, 400);
        right.setGravity(Gravity.END);
        words.addView(left);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        rest.leftMargin = Ui.dp(c, 14);
        words.addView(right, rest); // (the two stand on one baseline, as Android aligns a row of texts)
        Ui.below(column, words, gapDp);

        bar = addBar(column, 8);
        line = Ui.below(column, Ui.body(c, ""), 8);
    }

    /** The bar alone, for the Launcher's own at its top (DownloadBarView). */
    static ProgressBar addBar(LinearLayout column, int gapDp) {
        Context c = column.getContext();
        ProgressBar bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressDrawable(shape(c));
        bar.setPadding(0, 0, 0, 0);
        bar.setMax(STEPS);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 10));
        at.topMargin = Ui.dp(c, gapDp);
        column.addView(bar, at);
        return bar;
    }

    static void fill(ProgressBar bar, long done, long of) {
        bar.setProgress(of <= 0 ? 0 : (int) (done * STEPS / of));
    }

    /** @param of 0 before anything can be said */
    void show(String atLeft, String atRight, long done, long of) {
        set(left, atLeft);
        set(right, atRight);
        fill(bar, done, of);
    }

    // (only a new text: see Ui.keepUpToDate)
    static void set(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
    }

    /** The empty part keeps an edge, so that the bar's whole length is seen in bright light too. */
    private static Drawable shape(Context c) {
        int radius = Ui.dp(c, 5);
        GradientDrawable whole = Ui.round(c.getColor(R.color.background), radius);
        whole.setStroke(Ui.dp(c, 1), c.getColor(R.color.ice_deep));
        Drawable made = new ClipDrawable(Ui.round(c.getColor(R.color.ice), radius), Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable both = new LayerDrawable(new Drawable[] {whole, made});
        both.setId(0, android.R.id.background);
        both.setId(1, android.R.id.progress);
        return both;
    }
}
