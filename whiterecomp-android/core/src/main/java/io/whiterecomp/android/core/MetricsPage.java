// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.MetricsDisplay.Choice;
import java.util.function.Consumer;

/**
 * The Companion's metrics page (app/.../CompanionMetricsPage.java draws it): what it shows, and that the Metrics display over the
 * game is hidden while the page is up and lit, and back as it was picked otherwise. It stands between whoever picks the
 * display's choice (the options, the Dock, the button) and the display, so the choice itself is never changed. One lives as long
 * as the game's Activity.
 *
 * <p>The page reads only while {@link #reads}, and the display, hidden then, not: the numbers are read once. A dimmed page
 * therefore shows none. All its methods are for one thread, the App's main one.
 */
public final class MetricsPage {
    /** The page's items: those of the Metrics display's table at Full, by its own rules of what is left out. */
    public static final Choice SHOWS = new Choice(MetricsDisplay.Style.TABLE, MetricsDisplay.Level.FULL);

    private final Consumer<Choice> display;
    private Choice picked; // (null: not said yet)
    private boolean upAndLit;

    /** @param display the Metrics display over the game, told what it is to show */
    public MetricsPage(Consumer<Choice> display) {
        this.display = display;
    }

    /** What the Player picked for the Metrics display, or picked anew. */
    public void picked(Choice choice) {
        picked = choice;
        tell();
    }

    /** Whether this page is on the second screen, and not dimmed. */
    public void upAndLit(boolean is) {
        if (is == upAndLit) return;
        upAndLit = is;
        if (picked != null && picked.shown()) tell();
    }

    /** Whether the page is to read the numbers and show them. */
    public boolean reads() {
        return upAndLit;
    }

    private void tell() {
        display.accept(upAndLit ? new Choice(picked.style(), MetricsDisplay.Level.OFF) : picked);
    }
}
