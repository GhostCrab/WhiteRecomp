// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.Translations;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The translation packs' pages: a row for each pack, and behind it that pack's own page with its switch (one is on, or none), who made
 * it, the lines of it that the game can't show, and "Remove". A change writes ff13.cfg and has the changed set looked at.
 */
final class TranslationSection implements ModSection {
    private static final String ADD = "Add a pack", USE = "Use this pack", REMOVE = "Remove";

    private final Activity activity;
    private final Translations translations;
    private final RuntimeConfigFile file;
    private final ModAdding adding;
    private LinearLayout pane;
    private PageStack pages;
    private List<View> rows = new ArrayList<>(); // (of the page that is shown, from top to bottom)
    private String problem = "";
    private boolean removing;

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
        if (translations.away().isPresent()) return "Not here now";
        if (translations.packs().isEmpty()) return "Needs its file";
        return translations.chosen().map(pack -> "On: " + pack.name()).orElse("Off");
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        problem = "";
        pages = new PageStack(pane, this::first);
    }

    @Override
    public boolean back() {
        problem = "";
        return pages.back();
    }

    private void begin(String title, String about) {
        pane.removeAllViews();
        rows = new ArrayList<>();
        Ui.below(pane, Ui.heading(activity, title), 0);
        Ui.below(pane, Ui.body(activity, about), 6);
        Ui.below(pane, Ui.body(activity, removing ? "Removing it\u2026" : ModsPane.NEXT_START), 4);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 10);
    }

    private void end(String focus) {
        Ui.chain(rows);
        View to = rows.isEmpty() ? null : rows.get(0);
        for (View row : rows) if (focus.equals(row.getTag())) to = row;
        if (to != null) to.requestFocus();
    }

    private void add(String name, View control, int gap) {
        control.setTag(name);
        Ui.below(pane, control, gap);
        rows.add(control);
    }

    private void unreadable(IOException e) {
        Log.w(LauncherActivity.TAG, "the translation packs can't be read", e);
        Ui.below(pane, Ui.warning(activity, ModsPane.UNREADABLE), 10);
    }

    private void first(String focus) {
        begin(translations.name(), translations.summary());
        try {
            String on = translations.chosen().map(Translations.Pack::folder).orElse("");
            List<Translations.Pack> packs = translations.packs();
            java.util.Optional<String> away = translations.away();
            if (away.isPresent()) {
                Ui.below(pane, Ui.warning(activity, "Your translation pack is on " + away.get() + ", which can't be reached now. The game runs "
                        + "without it. Put it in again, or add the pack anew."), 10);
            }
            Ui.below(pane, Ui.section(activity, packs.isEmpty() ? "How to get one" : "Your packs, one at a time"), 18);
            for (Translations.Pack pack : packs) {
                boolean chosen = pack.folder().equals(on);
                LinearLayout row = Ui.row(activity, pack.name(), about(pack), chosen ? "On" : "Off", () -> pages.open(pack.folder(), f -> pack(pack, f)));
                add(pack.folder(), Ui.leads(chosen ? row : Ui.quiet(row), R.drawable.ic_chevron), 8);
            }
            add(ADD, Ui.leads(Ui.row(activity, ADD, "Pick its ZIP, or the folder you unpacked it into. It has a file translation.txt in it.", "", adding::ask),
                    R.drawable.ic_chevron), 8);
        } catch (IOException e) {
            unreadable(e);
        }
        end(focus);
    }

    /** "In place of French, by Somebody, version 2". */
    private static String about(Translations.Pack pack) {
        return "In place of " + language(pack.base()) + (pack.author().isEmpty() ? "" : ", by " + pack.author()) + (pack.version().isEmpty() ? "" : ", version " + pack.version());
    }

    private void pack(Translations.Pack pack, String focus) {
        begin(pack.name(), about(pack) + ".");
        try {
            boolean on = translations.chosen().map(Translations.Pack::folder).filter(pack.folder()::equals).isPresent();
            String language = language(pack.base());
            LinearLayout use = Ui.row(activity, USE, on ? "The option Text is set to " + language + " meanwhile." : "Sets the option Text to " + language + ", which it replaces.",
                    on ? "On" : "Off", () -> change(on ? "" : pack.folder()));
            add(USE, on ? use : Ui.quiet(use), 12);
            add(REMOVE, Ui.control(activity, 0, "Remove (frees " + ModImport.size(translations.bytes(pack)) + ")", Ui.Kind.TONAL, () -> askRemove(pack)), 14);
            unshown(pack);
        } catch (IOException e) {
            unreadable(e);
        }
        end(focus);
    }

    /** The lines of it that stay the game's, the first of them by name: for whoever made the pack. */
    private void unshown(Translations.Pack pack) throws IOException {
        long count = translations.unshown(pack);
        if (count == 0) return;
        Ui.below(pane, Ui.section(activity, count == 1 ? "1 line can't be shown" : count + " lines can't be shown"), 18);
        Ui.below(pane, Ui.body(activity, "The game has no letters for something in them, and shows its own text there. The rest of the pack works."), 4);
        List<String> named = translations.problems(pack);
        if (named.isEmpty()) return;
        String lines = String.join("\n", named) + (count > named.size() ? "\nand " + (count - named.size()) + " more" : "");
        ScrollView box = Ui.log(activity, lines, "Lines that can't be shown");
        box.post(() -> box.scrollTo(0, 0)); // (the box opens at its end by itself)
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, named.size() > 4 ? Ui.LOG_HEIGHT : 24 + 16 * (named.size() + 1)));
        size.topMargin = Ui.dp(activity, 8);
        pane.addView(box, size);
        rows.add(box);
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

    private void change(String folder) {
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
        pages.drawAnew();
    }

    private void askRemove(Translations.Pack pack) {
        ConfirmDialog.showUnasked(activity, "Remove " + pack.name() + "?", "To use the pack again, you add its file again.", "Remove", "Cancel", () -> {
            String why = ImportService.remove(activity, pack.folder());
            problem = why == null ? "" : why;
            removing = why == null;
            pages.drawAnew();
            if (removing) followRemoving();
        });
    }

    /** Goes back to the packs when the removing is over, which takes a moment. */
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
            if (pane.getTag() != this) return; // (another page took its place)
            if (ended.wrong()) pages.drawAnew();
            else pages.back();
        }, 200);
    }
}
