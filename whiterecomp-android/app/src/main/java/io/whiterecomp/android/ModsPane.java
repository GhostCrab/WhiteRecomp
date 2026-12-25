// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.ButtonIcons;
import io.whiterecomp.android.core.HardMode;
import io.whiterecomp.android.core.HdTextures;
import io.whiterecomp.android.core.ImportedMod;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.Translations;
import java.io.IOException;

/**
 * Settings' Mods tab, over the core's Mods: a row for each Mod, and behind it that Mod's own page (ModSection), from which B
 * comes back to the list. Each time the list is shown it is read anew.
 */
final class ModsPane implements TabbedPage.Content {
    private final Activity activity;
    private final RuntimeConfigFile file;
    private final ModAdding adding;
    private LinearLayout pane;
    private PaneScroll scroll;
    private ModSection open; // (the Mod whose page is shown; null: the list)
    private int listScroll; // (how far down the list was when a Mod was opened from it)

    ModsPane(Activity activity, RuntimeConfigFile file, ModAdding adding) {
        this.activity = activity;
        this.file = file;
        this.adding = adding;
    }

    /** An import began, or adding has something to say: the page is drawn anew, as far as it is shown. */
    void changed() {
        if (pane == null || !pane.isAttachedToWindow()) return;
        if (ImportService.running()) open = null; // (the list shows how far it is)
        if (open == null) showList(null);
        else open(open);
    }

    /** The App's part for one of the core's Mods: a new Mod adds its line here (and in the core's Mods.of). */
    private ModSection section(Mod mod) {
        if (mod instanceof HardMode) return new HardModeSection(activity, (HardMode) mod);
        if (mod instanceof RandomizerMod) return new RandomizerSection(activity, (RandomizerMod) mod);
        if (mod instanceof ButtonIcons) return new ButtonIconsSection(activity, (ButtonIcons) mod, file, adding);
        if (mod instanceof Translations) return new TranslationSection(activity, (Translations) mod, file, adding);
        if (mod instanceof HdTextures) return new HdTexturesSection(activity, (HdTextures) mod, file, adding);
        if (mod instanceof ImportedMod) return new ImportedModSection(activity, (ImportedMod) mod, file, adding);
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
        showFiles();
        adding(focus);
        for (Mod mod : DeviceMods.mods(activity, file).all()) {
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

    /** What there is to say about the changed set of the game's data, which belongs to no one Mod: the Seventh Ark's fixes have no row. */
    private void showFiles() {
        ModService.Status making = ModService.status();
        if (making.running()) {
            TextView line = Ui.below(pane, Ui.body(activity, making(making)), 6);
            Ui.keepUpToDate(line, () -> {
                ModService.Status now = ModService.status();
                return now.running() ? making(now) : null;
            }, () -> {
                if (open == null) showList(null);
            });
        } else if (!making.problem().isEmpty()) {
            Ui.below(pane, Ui.warning(activity, "The Mods' files couldn't be made. " + making.problem()), 6);
        }
        try {
            String refused = ModWork.taken(activity).problem();
            if (refused != null) {
                Ui.below(pane, Ui.warning(activity, "The game didn't take the Mods' files when it last started (" + refused + ")."), 6);
            }
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "what the game's log said can't be read", e);
        }
    }

    private static String making(ModService.Status status) {
        return status.paused() ? "The Mods' files are paused: the battery is low." : "Making the Mods' files: " + status.percent() + " %";
    }

    /** "Add a mod", or how far the one being added is; and how the last one ended. */
    private void adding(String focus) {
        ImportService.Status now = ImportService.status();
        if (now.running()) {
            ProgressMeter meter = new ProgressMeter(pane, 12);
            meter.show("Adding a mod", now.percent() + " %", now.done(), now.total());
            Ui.below(pane, Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, ImportService::cancel), 8);
            follow(meter);
            return;
        }
        if (!adding.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, adding.problem()), 8);
        else if (!now.said().isEmpty()) Ui.below(pane, now.wrong() ? Ui.warning(activity, now.said()) : Ui.body(activity, now.said()), 8);
        Ui.below(pane, Ui.control(activity, 0, "Add a mod", Ui.Kind.PRIMARY, adding::ask), 12);
    }

    private void follow(ProgressMeter meter) {
        meter.line.postDelayed(() -> {
            if (!meter.line.isAttachedToWindow()) return;
            ImportService.Status now = ImportService.status();
            if (!now.running()) {
                showList(null);
                return;
            }
            meter.show("Adding a mod", now.percent() + " %", now.done(), now.total());
            follow(meter);
        }, 500);
    }

    private void open(ModSection section) {
        listScroll = scroll.now();
        open = section;
        pane.removeAllViews();
        section.show(pane);
    }
}
