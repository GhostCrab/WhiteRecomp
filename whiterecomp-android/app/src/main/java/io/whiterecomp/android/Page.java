// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.view.View;

/** One of the Launcher's screens, as LauncherActivity shows it. */
interface Page {
    View view();

    /** The control that has the controller's focus when the page opens. */
    View firstFocus();

    /** L1 (-1) or R1 (+1) pressed: the previous or next tab, on a page that has tabs. */
    default void stepTab(int step) {}

    /** B pressed: true when the page itself had something to go back from. */
    default boolean back() {
        return false;
    }
}
