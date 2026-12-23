// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Save;
import java.io.IOException;
import java.util.List;

/** The Saves tab's list of the game's Saves on this device, by number as the game names them. It needs no Steam sign-in. */
final class SaveListSection implements SavesPane.Section {
    private final SavesPane page;

    SaveListSection(SavesPane page) {
        this.page = page;
    }

    @Override
    public void show(LinearLayout pane) {
        Ui.below(pane, Ui.section(page.activity, "On this device"), 22);
        List<Save> saves = null;
        try {
            saves = page.sync.saves();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's saves can't be listed", e);
        }
        if (saves == null) {
            Ui.below(pane, Ui.warning(page.activity, "Your saves can't be read now: this device's storage can't be reached."), 4);
            return;
        }
        if (saves.isEmpty()) Ui.below(pane, Ui.body(page.activity, "No saves yet. Each one you make in the game is listed here."), 4);
        for (Save s : saves) Ui.below(pane, Ui.fact(page.activity, s.title(), s.description().text("Saved " + page.time(s.writtenAt()))), 8);
    }
}
