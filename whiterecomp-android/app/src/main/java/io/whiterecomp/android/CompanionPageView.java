// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.view.View;
import io.whiterecomp.android.core.Companion;

/**
 * One page of the Companion, above the bar (CompanionView). Each page is a file of its own, over a core class that decides what is
 * on it, and is named in {@link CompanionPages}. Its View takes its measures and colors from CompanionStyle and no focus.
 * All methods are for the main thread.
 */
interface CompanionPageView {
    /** Which page it is: the core says which one is up, and the tabs stand in that enum's order. */
    Companion.Page page();

    /** Its word on the tab. */
    String title();

    /** Its View, made anew each time the window is: the window goes with the screen, on Home and at Hide. */
    View view(Context window);

    /** Ten times a second while the View is on the second screen. Nothing is read for a page that isn't. */
    void update();

    /** The View came on the screen, or left it: what a page reads by itself, on a thread of its own, starts and stops here. */
    void shown(boolean on);
}
