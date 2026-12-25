// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.widget.LinearLayout;
import io.whiterecomp.android.core.Mod;
import java.io.IOException;

/**
 * One Mod on the page "Mods" (ModsPane): its row in the list, and what opens from it. Each Mod has a class of its own, such as
 * HardModeSection.
 */
interface ModSection {
    Mod mod();

    /** What stands at the right of its row: its choice, or how far it is. */
    String state() throws IOException;

    /** Its own page, into the pane, which is empty. */
    void show(LinearLayout pane);

    /** B pressed: true when it had something of its own to go back from; false: back to the list of Mods. */
    boolean back();
}
