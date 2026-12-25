// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.HardMode;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.OptionsTable;
import java.io.IOException;

/**
 * Settings' Mods tab, over the core's Mods: a row for each Mod, and behind it that Mod's own page (ModSection), from which B
 * comes back to the list. Each time the list is shown it is read anew.
 */
final class ModsPane implements TabbedPage.Content {
    private final Activity activity;
    private final OptionsTable.ConfigFile file;
    private LinearLayout pane;
    private PaneScroll scroll;
    private ModSection open; // (the Mod whose page is shown; null: the list)
    private int listScroll; // (how far down the list was when a Mod was opened from it)

    ModsPane(Activity activity, OptionsTable.ConfigFile file) {
        this.activity = activity;
        this.file = file;
    }

    /** The App's part for one of the core's Mods: a new Mod adds its line here (and in the core's Mods.of). */
    private ModSection section(Mod mod) {
        if (mod instanceof HardMode) return new HardModeSection(activity, (HardMode) mod);
        throw new IllegalStateException("no page for " + mod.name());
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        scroll = new PaneScroll(pane);
        open = null;
        showList(null);
    }

    @Override
    public boolean back() {
        if (open == null) return false;
        if (open.back()) return true;
        Mod from = open.mod();
        open = null;
        showList(from.name());
        scroll.to(listScroll);
        return true;
    }

    /** @param focus the Mod whose row gets the controller's focus; null: none does */
    private void showList(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, "Mods"), 0);
        Ui.below(pane, Ui.body(activity, "A change counts the next time the game starts."), 6);
        for (Mod mod : Mods.of(file).all()) {
            ModSection section = section(mod);
            String state;
            try {
                state = section.state();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "a Mod can't be read: " + mod.name(), e);
                state = "Can't be read now";
            }
            View row = Ui.below(pane, Ui.row(activity, mod.name(), mod.summary(), state, () -> open(section)), 8);
            if (mod.name().equals(focus)) row.requestFocus();
        }
    }

    private void open(ModSection section) {
        listScroll = scroll.now();
        open = section;
        pane.removeAllViews();
        section.show(pane);
    }
}
