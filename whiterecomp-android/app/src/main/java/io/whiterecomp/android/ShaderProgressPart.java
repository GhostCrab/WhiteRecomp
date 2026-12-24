// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import io.whiterecomp.android.core.ShaderPreparation;

/**
 * How far a preparing of shaders is: the share made and the time left over a progress bar, the count below it, and a way to stop it. A part of
 * a page with a heading of its own, for the Shaders tab and, without its "Stop", for the step that can be skipped (ShaderStepPart). What it shows is
 * {@link ShaderService#status}. Its {@link Meter} shows how things stand on the Shaders tab too, so that nothing jumps when a preparing begins.
 */
final class ShaderProgressPart {
    private ShaderProgressPart() {}

    /** A word at the left, one at the right, a bar below them and a line below that. */
    static final class Meter {
        private static final int STEPS = 1000; // (finer than percent: one percent of the whole game takes seconds)

        private final TextView left;
        private final TextView right;
        private final ProgressBar bar;
        final TextView line;

        /** Adds it below what {@code column} holds. */
        Meter(LinearLayout column, int gapDp) {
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

            bar = new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal);
            bar.setProgressDrawable(shape(c));
            bar.setPadding(0, 0, 0, 0);
            bar.setMax(STEPS);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, 10));
            at.topMargin = Ui.dp(c, 8);
            column.addView(bar, at);
            line = Ui.below(column, Ui.body(c, ""), 8);
        }

        /** @param of 0 before anything can be said */
        void show(String atLeft, String atRight, long done, long of) {
            set(left, atLeft);
            set(right, atRight);
            bar.setProgress(of <= 0 ? 0 : (int) (done * STEPS / of));
        }

        // (only a new text: see Ui.keepUpToDate)
        private static void set(TextView view, String text) {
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

    /**
     * Adds it below what {@code column} holds.
     *
     * @param ended called when the preparing is over, for the page to be drawn anew
     * @return the control that stops it
     */
    static View show(LinearLayout column, Runnable ended) {
        LinearLayout stop = Ui.control(column.getContext(), 0, "Stop", Ui.Kind.TONAL, () -> ShaderService.stop(column.getContext()));
        show(column, "You can use other apps meanwhile, but it is much faster with WhiteRecomp in front. If you stop, what is done is kept.", stop, ended);
        return Ui.below(column, stop, 14);
    }

    /** The same without a way to stop it, where the page has its own. */
    static void show(LinearLayout column, String explanation, Runnable ended) {
        show(column, explanation, null, ended);
    }

    private static void show(LinearLayout column, String explanation, LinearLayout stop, Runnable ended) {
        Context c = column.getContext();
        Ui.below(column, Ui.heading(c, "Preparing shaders"), 24);
        Meter meter = new Meter(column, 12);
        Ui.below(column, Ui.body(c, explanation), 12);
        meter.line.setKeepScreenOn(true);
        Ui.keepUpToDate(meter.line, () -> {
            ShaderService.Status now = ShaderService.status();
            if (!now.running()) return null;
            ShaderPreparation.Progress p = now.progress();
            boolean stopping = ShaderService.stopAsked();
            meter.show((p == null ? 0 : p.percent()) + " %", p == null || stopping ? "" : p.timeLeft(), p == null ? 0 : p.done(), p == null ? 0 : p.total());
            // (pressed already: its label steps back, and it keeps the focus and its ring)
            if (stop != null) ((TextView) stop.getChildAt(0)).setTextColor(c.getColor(stopping ? R.color.text_quiet : R.color.text));
            return p == null || stopping ? ShaderService.line(p) : p.step();
        }, ended);
    }
}
