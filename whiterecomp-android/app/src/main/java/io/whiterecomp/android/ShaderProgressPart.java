// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * How far a preparing of shaders is: a progress bar with the count and the time left, and a way to stop it. A part of a page, for the Shaders
 * tab and, with ticket 73, for the Build's page as the step after a Build. What it shows is {@link ShaderService#status}.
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
        Context c = column.getContext();
        ProgressBar bar = Ui.below(column, new ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal), 14);
        bar.setMax(100);
        bar.setProgressTintList(ColorStateList.valueOf(c.getColor(R.color.ice)));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(c.getColor(R.color.tint)));
        TextView line = Ui.below(column, Ui.text(c, "", 15, R.color.text, 600), 8);
        line.setKeepScreenOn(true);
        Ui.keepUpToDate(line, () -> {
            ShaderService.Status now = ShaderService.status();
            if (!now.running()) return null;
            bar.setProgress(now.progress() == null ? 0 : now.progress().percent());
            return ShaderService.line(now.progress());
        }, ended);
        Ui.below(column, Ui.body(c, "What is done is kept. You can use other apps meanwhile."), 6);
        return Ui.below(column, Ui.control(c, 0, "Stop", Ui.Kind.TONAL, () -> ShaderService.stop(c)), 14);
    }
}
