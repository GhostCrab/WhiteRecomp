// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.view.KeyEvent;
import android.view.MotionEvent;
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

    /** Every key before anybody else has it: true when the page takes it (the Buttons page, while it asks for one). */
    default boolean takesKey(KeyEvent e) {
        return false;
    }

    /** The same for a controller's sticks, triggers and D-pad. */
    default boolean takesMotion(MotionEvent e) {
        return false;
    }
}
