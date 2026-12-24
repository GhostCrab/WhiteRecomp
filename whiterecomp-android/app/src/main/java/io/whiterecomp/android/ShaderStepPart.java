// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;

/**
 * The preparing of shaders as a step that can be skipped: at Play (ShaderPlayPage), after a Build (BuildPane) and in setup (SetupPage). Its
 * progress (ShaderProgressPart), or what ended it and a way to try again, and the way to skip. It comes up by itself or right after a press,
 * so the controller's focus is on a row that does nothing: A pressed twice skips nothing.
 */
final class ShaderStepPart {
    /** A second tap of a double tap doesn't skip either. */
    private static final long EARLY_MILLIS = 700;

    private ShaderStepPart() {}

    /**
     * Adds it below what {@code column} holds.
     *
     * @param first under the heading: what the Player gets when it is done, or has already; empty for none
     * @param help under the progress bar
     * @param again tries once more after a stop or a fault; null where nothing shows that
     * @param ended called when the preparing is over, for the page to be drawn anew
     * @return the control for the controller's focus
     */
    static View show(LinearLayout column, String first, String help, String skipLabel, Runnable skip, Runnable again, Runnable ended) {
        Context c = column.getContext();
        if (ShaderService.running()) {
            ShaderProgressPart.show(column, first, help, ended);
        } else {
            String problem = ShaderService.status().problem();
            Ui.below(column, Ui.heading(c, "Shaders"), 12);
            Ui.below(column, Ui.warning(c, problem.isEmpty() ? "Preparing was stopped. What is made is kept." : problem), 8);
            if (again != null) Ui.below(column, Ui.control(c, 0, "Try again", Ui.Kind.TONAL, again), 14);
        }
        View safe = Ui.below(column, Ui.fact(c, "You can skip this",
                "Until you prepare the rest in Settings, new things may pop in late."), 14);
        long shown = SystemClock.elapsedRealtime();
        Ui.below(column, Ui.control(c, 0, skipLabel, Ui.Kind.TONAL, () -> {
            if (SystemClock.elapsedRealtime() - shown >= EARLY_MILLIS) skip.run();
        }), 10);
        return safe;
    }
}
