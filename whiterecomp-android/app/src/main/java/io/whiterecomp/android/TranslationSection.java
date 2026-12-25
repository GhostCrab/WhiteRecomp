// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.Translations;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The translation packs' page: a row for each pack, which switches it on or off (one is on, or none), "Remove" under it, and
 * the lines of it that the game can't show. A change writes ff13.cfg and has the changed set looked at.
 */
final class TranslationSection implements ModSection {
    /** How many of a pack's lines that can't be shown the page names. */
    private static final int NAMED = 8;

    private final Activity activity;
    private final Translations translations;
    private final RuntimeConfigFile file;
    private final ModAdding adding;
    private LinearLayout pane;
    private String problem = "";

    TranslationSection(Activity activity, Translations translations, RuntimeConfigFile file, ModAdding adding) {
        this.activity = activity;
        this.translations = translations;
        this.file = file;
        this.adding = adding;
    }

    @Override
    public Mod mod() {
        return translations;
    }

    @Override
    public String state() throws IOException {
        if (translations.packs().isEmpty()) return "No pack yet";
        return translations.chosen().map(pack -> "On: " + pack.name()).orElse("Off");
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

    private void page(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, translations.name()), 0);
        Ui.below(pane, Ui.body(activity, translations.summary()), 6);
        Ui.below(pane, Ui.body(activity, "A pack that is on sets the game's Text option to the language it replaces. A change applies the next time the game starts."), 4);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        List<View> rows = new ArrayList<>();
        try {
            String on = translations.chosen().map(Translations.Pack::folder).orElse("");
            List<Translations.Pack> packs = translations.packs();
            if (packs.isEmpty()) Ui.below(pane, Ui.body(activity, "Needs: " + translations.needs().orElse("")), 10);
            for (Translations.Pack pack : packs) add(rows, pack, pack.folder().equals(on), focus);
            View add = Ui.below(pane, Ui.control(activity, 0, "Add a mod", Ui.Kind.PRIMARY, adding::ask), 14);
            rows.add(add);
            if ("add".equals(focus)) add.requestFocus();
            else if (focus.isEmpty()) rows.get(0).requestFocus();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the translation packs can't be read", e);
            Ui.below(pane, Ui.body(activity, "They can't be read now: this device's storage can't be reached."), 6);
        }
        Ui.chain(rows);
    }

    private void add(List<View> rows, Translations.Pack pack, boolean on, String focus) throws IOException {
        StringBuilder about = new StringBuilder("Replaces the " + language(pack.base()) + " text");
        if (!pack.author().isEmpty()) about.append(", by ").append(pack.author());
        if (!pack.version().isEmpty()) about.append(", version ").append(pack.version());
        View row = Ui.below(pane, Ui.row(activity, pack.name(), about.toString(), on ? "On" : "Off",
                () -> change(on ? "" : pack.folder(), pack.folder())), 12);
        rows.add(row);
        if (pack.folder().equals(focus)) row.requestFocus();
        long unshown = translations.unshown(pack);
        if (unshown > 0) {
            List<String> named = translations.problems(pack);
            String lines = unshown == 1 ? "1 line of it can't be shown and stays as the game has it:"
                    : unshown + " lines of it can't be shown and stay as the game has them:";
            for (String line : named.subList(0, Math.min(NAMED, named.size()))) lines += "\n" + line;
            if (unshown > NAMED) lines += "\nand " + (unshown - Math.min(NAMED, named.size())) + " more.";
            Ui.below(pane, Ui.warning(activity, lines), 4);
        }
        String remove = "Remove " + pack.name() + " (frees " + ModImport.size(translations.bytes(pack)) + ")";
        rows.add(Ui.below(pane, Ui.control(activity, 0, remove, Ui.Kind.TONAL, () -> askRemove(pack)), 4));
    }

    private static String language(String base) {
        if (base.equals("tchinese")) return "Traditional Chinese";
        if (base.equals("koreana")) return "Korean";
        return base.substring(0, 1).toUpperCase(Locale.ROOT) + base.substring(1);
    }

    /** Why nothing of the packs can be changed now; null when it can. */
    private String inTheWay() {
        if (file.gameRuns()) return "Not changed: the game is running. Close it first.";
        if (ModService.status().running()) return "Not changed: your mods are being made ready. Wait for that to end.";
        if (ImportService.running()) return "Not changed: a mod is being added. Wait for it to finish.";
        return null;
    }

    private void change(String folder, String focus) {
        problem = "";
        try {
            String why = inTheWay();
            if (why != null) {
                problem = why;
            } else {
                translations.choose(folder);
                DeviceMods.mods(activity, file).writeLines(file);
                ModWork.look(activity);
            }
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a translation pack can't be switched", e);
            problem = "Not changed: the choice can't be saved now. Is the device's storage full?";
        }
        page(focus);
    }

    private void askRemove(Translations.Pack pack) {
        ConfirmDialog.show(activity, "Remove " + pack.name() + "?", "Its files are deleted. The file you added it from stays.", "Remove", () -> {
            String why = ImportService.remove(activity, pack.folder());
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
            else if (pane.isAttachedToWindow()) page("add");
        }, 200);
    }
}
