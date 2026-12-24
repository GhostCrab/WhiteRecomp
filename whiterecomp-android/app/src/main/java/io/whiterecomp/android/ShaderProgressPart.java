// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.ShaderPreparation;

/**
 * How far a preparing of shaders is: the share made, the time left and the count, in the manner of a Build's (ProgressMeter). A part of a page
 * with a heading of its own, for the Shaders tab and, without its "Stop", for the step that can be skipped (ShaderStepPart). What it shows is
 * {@link ShaderService#status}.
 */
final class ShaderProgressPart {
    private ShaderProgressPart() {}

    /**
     * Adds it below what {@code column} holds.
     *
     * @param ended called when the preparing is over, for the page to be drawn anew
     * @return the control that stops it
     */
    static View show(LinearLayout column, Runnable ended) {
        LinearLayout stop = Ui.control(column.getContext(), 0, "Stop", Ui.Kind.TONAL, () -> ShaderService.stop(column.getContext()));
        show(column, "", "You can use other apps, but it's much quicker with WhiteRecomp open. If you stop, what is done is kept.", stop, ended);
        return Ui.below(column, stop, 14);
    }

    /**
     * The same without a way to stop it, where the page has its own.
     *
     * @param first what matters most to who sees it here, under the heading
     * @param help under the bar
     */
    static void show(LinearLayout column, String first, String help, Runnable ended) {
        show(column, first, help, null, ended);
    }

    private static void show(LinearLayout column, String first, String help, LinearLayout stop, Runnable ended) {
        Context c = column.getContext();
        Ui.below(column, Ui.heading(c, "Preparing shaders"), 12);
        if (!first.isEmpty()) Ui.below(column, Ui.text(c, first, 15, R.color.text, 400), 6);
        ProgressMeter meter = new ProgressMeter(column, 12);
        Ui.below(column, Ui.body(c, help), 12);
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
