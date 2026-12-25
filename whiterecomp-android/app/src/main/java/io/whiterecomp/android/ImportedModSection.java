// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.ImportedMod;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.Mods;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The page of a Mod that comes from a file: what it does, and the steps to get it (its page on Nexus, then the file), or its switch,
 * the way to Nexus and "Remove". A Mod with a choice of its own adds its rows ({@link #rows}).
 */
class ImportedModSection implements ModSection {
    private static final String USE = "Use this mod";
    private static final String PICK = "Pick the file as you downloaded it, or the folder you unpacked it into.";

    final Activity activity;
    private final ImportedMod mod;
    private final RuntimeConfigFile file;
    private final ModAdding adding;
    private LinearLayout pane;
    private View top; // (the page's heading: gone from the screen when another page took its place)
    private String problem = "";
    private boolean removing;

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
        if (!mod.installed()) return mod.away().isPresent() ? "Not here now" : mod.partBytes() > 0 ? "Not finished" : mod.group() == Mod.Group.PC ? "Needs your PC" : "Needs its file";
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

    final LinearLayout pane() {
        return pane;
    }

    /**
     * The page anew.
     *
     * @param focus the name of the row that gets the controller's focus; empty for the first one
     */
    final void page(String focus) {
        pane.removeAllViews();
        top = Ui.below(pane, Ui.heading(activity, mod.name()), 0);
        Ui.below(pane, Ui.body(activity, mod.summary()), 6);
        if (!mod.cost().isEmpty()) Ui.below(pane, Ui.text(activity, mod.cost(), 13, R.color.text_quiet, 400), 4);
        Ui.below(pane, Ui.body(activity, removing ? "Removing it\u2026" : ModsPane.NEXT_START), 4);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 10);
        List<View> rows = new ArrayList<>();
        try {
            java.util.Optional<String> away = mod.away();
            if (away.isPresent()) {
                Ui.below(pane, Ui.warning(activity, mod.name() + " is on " + away.get() + ", which can't be reached now. The game runs "
                        + "without it. Put it in again, or add the mod anew."), 10);
            }
            if (mod.on() && ModsPane.missed(activity).contains(mod.name())) Ui.below(pane, Ui.warning(activity, ModsPane.missedWords(mod.name())), 10);
            if (mod.installed()) installed(rows, focus);
            else missing(rows, focus);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a Mod can't be read: " + mod.name(), e);
            Ui.below(pane, Ui.warning(activity, ModsPane.UNREADABLE), 10);
        }
        Ui.chain(rows);
        if (focus.isEmpty() && !rows.isEmpty()) rows.get(0).requestFocus();
    }

    /** What to do for it: the two steps, or the second alone where a part of it is here. */
    void missing(List<View> rows, String focus) throws IOException {
        if (ImportService.adding().equals(mod.name())) {
            Ui.below(pane, Ui.body(activity, "It is being added now. The list of mods shows how far it is."), 14);
            return;
        }
        long part = mod.partBytes();
        if (part > 0) {
            Ui.below(pane, Ui.section(activity, "Not finished"), 18);
            Ui.below(pane, Ui.body(activity, ModImport.size(part) + " of it is here already. Add the same file again, and it goes on from there."), 4);
            rows.add(add(Ui.leads(Ui.row(activity, "Add the mod", PICK, "", adding::ask), R.drawable.ic_chevron), "Add the mod", focus, 12));
            Ui.below(pane, ends(part, rows), 14);
        } else {
            Ui.below(pane, Ui.section(activity, "How to get it"), 18);
            rows.add(add(Ui.leads(Ui.row(activity, "1. Download the mod", mod.needs().orElse("") + " Downloading needs an account there.", "", this::openPage),
                    R.drawable.ic_open), "1. Download the mod", focus, 8));
            rows.add(add(Ui.leads(Ui.row(activity, "2. Add the mod", PICK, "", adding::ask), R.drawable.ic_chevron), "2. Add the mod", focus, 8));
        }
    }

    private void installed(List<View> rows, String focus) throws IOException {
        boolean on = mod.on();
        LinearLayout use = Ui.row(activity, USE, "Off, the game is as it was. The files stay.", on ? "On" : "Off", () -> change(() -> mod.setOn(!on), USE));
        rows.add(add(on ? use : Ui.quiet(use), USE, focus, 12));
        rows(rows, focus);
        Ui.below(pane, ends(mod.bytes(), rows), 14);
    }

    /** The way to Nexus and "Remove", beside each other: seldom wanted, and the second is never the next one down. */
    final View ends(long bytes, List<View> rows) {
        LinearLayout both = new LinearLayout(activity);
        LinearLayout page = Ui.leads(Ui.control(activity, 0, "Nexus page", Ui.Kind.TONAL, this::openPage), R.drawable.ic_open);
        View remove = Ui.control(activity, 0, "Remove (frees " + ModImport.size(bytes) + ")", Ui.Kind.TONAL, () -> askRemove(bytes));
        both.addView(page);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        rest.leftMargin = Ui.dp(activity, 10);
        both.addView(remove, rest);
        // (beside the last row, whose up and down it shares)
        View above = rows.get(rows.size() - 1);
        if (above.getId() == View.NO_ID) above.setId(View.generateViewId());
        remove.setId(View.generateViewId());
        remove.setNextFocusUpId(above.getId());
        remove.setNextFocusDownId(remove.getId());
        rows.add(page);
        return both;
    }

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

    private void askRemove(long bytes) {
        // (the focus is on leaving it: a second press of A must not delete gigabytes)
        ConfirmDialog.showUnasked(activity, "Remove " + mod.name() + "?", "This frees " + ModImport.size(bytes) + ". To use the mod again, you " + (mod.group() == Mod.Group.PC ? "bring it from your PC again." : "add its file again."), "Remove", "Cancel", () -> {
            String why = ImportService.remove(activity, mod.folder());
            problem = why == null ? "" : why;
            removing = why == null;
            page("");
            if (removing) followRemoving();
        });
    }

    /** Draws the page anew when the removing is over, which takes a moment. */
    private void followRemoving() {
        pane.postDelayed(() -> {
            if (ImportService.running()) {
                followRemoving();
                return;
            }
            removing = false;
            ImportService.Status ended = ImportService.status();
            problem = ended.wrong() ? ended.said() : "";
            ImportService.seen(); // (this page shows it)
            ImportService.forgetSeen();
            if (top.isAttachedToWindow()) page("");
        }, 200);
    }

    final void openPage() {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(mod.page())));
        } catch (ActivityNotFoundException e) {
            problem = "This device has no browser. The page is " + mod.page();
            page("");
        }
    }
}
