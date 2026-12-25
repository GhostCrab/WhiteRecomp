// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.ImportedMod;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.Mods;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The page of a Mod that comes from a file: what it does, what it still needs and the way to its page on Nexus, or its switch and
 * "Remove". A Mod with a choice of its own adds its rows ({@link #rows}).
 */
class ImportedModSection implements ModSection {
    final Activity activity;
    private final ImportedMod mod;
    private final RuntimeConfigFile file;
    private final ModAdding adding;
    private LinearLayout pane;
    private String problem = "";

    ImportedModSection(Activity activity, ImportedMod mod, RuntimeConfigFile file, ModAdding adding) {
        this.activity = activity;
        this.mod = mod;
        this.file = file;
        this.adding = adding;
    }

    @Override
    public Mod mod() {
        return mod;
    }

    @Override
    public String state() throws IOException {
        if (!mod.installed()) return mod.partBytes() > 0 ? "Not finished" : "Needs its file";
        return mod.on() ? "On" : "Off";
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        problem = "";
        page("");
    }

    @Override
    public boolean back() {
        return false;
    }

    /** The page anew, with the row of that name focused. */
    final void page(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, mod.name()), 0);
        Ui.below(pane, Ui.body(activity, mod.summary()), 6);
        Ui.below(pane, Ui.body(activity, "A change counts the next time the game starts."), 4);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        List<View> rows = new ArrayList<>();
        try {
            about(rows, focus);
            if (!mod.installed()) {
                Ui.below(pane, Ui.body(activity, "Needs: " + mod.needs().orElse("")), 10);
                long part = mod.partBytes();
                if (part > 0) {
                    Ui.below(pane, Ui.body(activity, ModImport.size(part) + " of it is here already, from an import that didn't finish. Add the same file again to go on."), 6);
                }
                rows.add(add(Ui.control(activity, 0, "Add a mod", Ui.Kind.PRIMARY, adding::ask), "Add a mod", focus, 14));
                if (part > 0) rows.add(add(removeControl(part), removeLabel(part), focus, 8));
            } else {
                boolean on = mod.on();
                rows.add(add(Ui.row(activity, "Use it", "Off, the game is as it was.", on ? "On" : "Off", () -> change(() -> mod.setOn(!on), "Use it")),
                        "Use it", focus, 12));
                rows(rows, focus);
                rows.add(add(removeControl(mod.bytes()), removeLabel(mod.bytes()), focus, 14));
            }
            rows.add(add(Ui.control(activity, 0, "Its page on Nexus", Ui.Kind.TONAL, this::openPage), "Its page on Nexus", focus, 8));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a Mod can't be read: " + mod.name(), e);
            Ui.below(pane, Ui.body(activity, "It can't be read now: this device's storage can't be reached."), 6);
        }
        Ui.chain(rows);
    }

    private static String removeLabel(long bytes) {
        return "Remove (frees " + ModImport.size(bytes) + ")";
    }

    private View removeControl(long bytes) {
        return Ui.control(activity, 0, removeLabel(bytes), Ui.Kind.TONAL, this::askRemove);
    }

    /** What the Mod has to say and offer above the rest, installed or not. */
    void about(List<View> rows, String focus) throws IOException {}

    /** The Mod's own rows, between its switch and "Remove". */
    void rows(List<View> rows, String focus) throws IOException {}

    final View add(View control, String name, String focus, int gap) {
        Ui.below(pane, control, gap);
        if (name.equals(focus)) control.requestFocus();
        return control;
    }

    interface Change {
        void make() throws IOException;
    }

    /** Makes a change and writes what it means into ff13.cfg, never while the game runs. */
    final void change(Change change, String focus) {
        problem = "";
        try {
            if (file.gameRuns()) {
                problem = "Not changed: the game is running. Close it first.";
            } else {
                change.make();
                Mods mods = DeviceMods.mods(activity, file);
                mods.writeLines(file);
            }
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a Mod can't be changed: " + mod.name(), e);
            problem = "Not changed: the choice can't be saved now. Is the device's storage full?";
        }
        page(focus);
    }

    private void askRemove() {
        ConfirmDialog.show(activity, "Remove " + mod.name() + "?", "Its files are deleted. The file you added it from stays.", "Remove", () -> {
            String why = ImportService.remove(activity, mod.folder());
            if (why != null) {
                problem = why;
                page("");
            } else {
                removing();
            }
        });
    }

    /** Draws the page anew when the removing is over, which takes a moment. */
    private void removing() {
        pane.postDelayed(() -> {
            if (ImportService.running()) removing();
            else if (pane.isAttachedToWindow()) page("");
        }, 200);
    }

    private void openPage() {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(mod.page())));
        } catch (ActivityNotFoundException e) {
            problem = "This device has no browser. The page: " + mod.page();
            page("");
        }
    }
}
