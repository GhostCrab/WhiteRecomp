// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPart;
import io.whiterecomp.android.core.mods.rando.RandoPresets;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Randomizer's page, over the core's RandomizerMod: the switch, the seed, the ready-made choice, and each part with its
 * strength, which a press steps through, under Upstream's groups. Every change backs up the saves first, on a thread of its
 * own; a press meanwhile does nothing. Behind a question is the list of what moved where, which is a file of the changed set,
 * read away from the screen's thread, and can be shared. B comes back from the list and from the ready-made choices.
 */
final class RandomizerSection implements ModSection {
    private static final String USE = "Use this mod", SEED = "Seed", NEW = "New seed", COPY = "Copy seed", READY = "Ready-made choice",
            MOVED = "What moved where", OVER = "Start the run over";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> new Thread(work, "randomizer"));
    private static volatile boolean busy;
    /** The page shown last, which a change that ends draws anew: the Player may have left and come back meanwhile. */
    private static RandomizerSection shown;

    private final Activity activity;
    private final RandomizerMod mod;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout pane;
    private PaneScroll scroll;
    private String problem = "";
    private String from = ""; // (the row a list was opened from; empty on the page itself)
    private View top; // (the page's first view: attached while the page is what the pane shows)
    private int pageScroll; // (how far down the page was when a list was opened from it)

    RandomizerSection(Activity activity, RandomizerMod mod) {
        this.activity = activity;
        this.mod = mod;
    }

    @Override
    public Mod mod() {
        return mod;
    }

    @Override
    public String state() throws IOException {
        RandoChoices now = mod.choices();
        return now.on() ? "On: " + now.seedText() : "Off";
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        shown = this;
        scroll = new PaneScroll(pane);
        problem = "";
        from = "";
        page("");
        scroll.to(0);
    }

    @Override
    public boolean back() {
        if (from.isEmpty()) return false;
        String focus = from;
        from = "";
        page(focus);
        scroll.to(pageScroll);
        return true;
    }

    /** The page anew, with the row of that name focused. */
    private void page(String focus) {
        pane.removeAllViews();
        top = Ui.below(pane, Ui.heading(activity, mod.name()), 0);
        Ui.below(pane, Ui.body(activity, mod.summary()), 6);
        Ui.below(pane, Ui.body(activity, "Begin a new game with it. " + ModsPane.NEXT_START), 4);
        Ui.below(pane, Ui.body(activity, "Before each change, all your saves are backed up. While it is on, the automatic sync with Steam pauses;"
                + " after you switch it off, it goes on, and saves made with it go to Steam then."), 4);
        if (busy) Ui.below(pane, Ui.body(activity, "Backing up your saves\u2026"), 8);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        RandoChoices now;
        boolean unknown;
        try {
            now = mod.choices();
            unknown = mod.runsByUnknownRules();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Randomizer can't be read", e);
            Ui.below(pane, Ui.body(activity, ModsPane.UNREADABLE), 6);
            return;
        }
        List<View> rows = new ArrayList<>();
        if (unknown) {
            Ui.below(pane, Ui.warning(activity, "This run was begun with rules that this version of WhiteRecomp doesn't have, so the game it"
                    + " made can't be made again. Start it over with the same seed and choices, which gives another game, or switch it off."), 8);
            row(rows, OVER, "The same seed and choices, by this version's rules.", "", focus, 8, () -> change(OVER, mod::startOver));
        }
        row(rows, USE, "Off, the game is as it was.", now.on() ? "On" : "Off", focus, 12, () -> change(USE, () -> mod.setOn(!now.on())));
        row(rows, SEED, "Friends with the same seed and choices play the same game. Press to type one.", now.seed() == 0 ? "None yet" : now.seedText(),
                focus, 8, () -> type(now));
        row(rows, NEW, "Another game with the same choices.", "", focus, 8, () -> change(NEW, () -> mod.setSeed(RandoChoices.newSeed())));
        if (now.seed() != 0) row(rows, COPY, "Puts the seed on the clipboard.", "", focus, 8, () -> copy(now));
        row(rows, READY, "Light, Standard or Chaos. A change of your own makes it Custom.", now.untouched() ? "None yet" : RandoPresets.of(now),
                focus, 8, () -> presets(now));
        if (now.on() && !unknown) row(rows, MOVED, "The list of what is where now. It can spoil the game.", "", focus, 8, this::askForList);
        String group = "";
        for (RandoPart part : Randomizer.PARTS) {
            if (!part.group().equals(group)) {
                group = part.group();
                Ui.below(pane, Ui.section(activity, group), 18);
            }
            int strength = now.strength(part);
            String value = strength < 0 ? "Off" : part.strengths().isEmpty() ? "On" : part.strengths().get(strength);
            int next = strength + 1 < Math.max(1, part.strengths().size()) ? strength + 1 : -1;
            row(rows, part.name(), part.tip(), value, focus, 8, () -> change(part.name(), () -> mod.setPart(part, next)));
        }
        Ui.chain(rows);
        if (focus.isEmpty()) rows.get(0).requestFocus();
    }

    private void row(List<View> rows, String name, String note, String value, String focus, int gap, Runnable onPress) {
        View row = Ui.below(pane, Ui.row(activity, name, note, value, onPress), gap);
        if (name.equals(focus)) row.requestFocus();
        rows.add(row);
    }

    /** A list takes the page's place; B comes back to the row it was opened from. */
    private void openList(String row) {
        from = row;
        pageScroll = scroll.now();
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, row), 0);
    }

    private void presets(RandoChoices now) {
        openList(READY);
        Ui.below(pane, Ui.body(activity, "A ready-made choice sets all the parts at once."), 6);
        String current = now.untouched() ? "" : RandoPresets.of(now);
        List<String> labels = new ArrayList<>();
        if (current.equals(RandoPresets.CUSTOM)) labels.add(current);
        labels.addAll(RandoPresets.NAMES);
        View start = null;
        for (int i = 0; i < labels.size(); i++) {
            String label = labels.get(i);
            View control = Ui.below(pane, Ui.control(activity, 0, label, Ui.Kind.TAB, () -> {
                from = "";
                if (label.equals(RandoPresets.CUSTOM)) page(READY);
                else change(READY, () -> mod.setPreset(label));
            }), i == 0 ? 12 : 2);
            control.setSelected(label.equals(current));
            if (label.equals(current) || start == null) start = control;
        }
        scroll.to(0);
        if (start != null) start.requestFocus();
    }

    private void askForList() {
        ConfirmDialog.showUnasked(activity, "Show what moved where?", "It says where everything is now, and can spoil the game.", "Show it", "Cancel",
                this::readList);
    }

    /** The list is a file of the set: read on the worker's thread, and only from a set that is as it would be made now. */
    private void readList() {
        openList(MOVED);
        TextView waiting = Ui.below(pane, Ui.body(activity, "Reading the list\u2026"), 8);
        scroll.to(0);
        WORKER.execute(() -> {
            String list = null;
            try {
                ModFiles files = ModWork.files(activity);
                if (files != null && files.state(Collections.emptySet()) == ModFiles.State.CURRENT) {
                    Path file = files.set().resolve(Randomizer.LIST);
                    if (Files.isRegularFile(file)) list = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                }
            } catch (IOException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "the Randomizer's list can't be read", e);
            }
            String read = list;
            handler.post(() -> {
                if (!waiting.isAttachedToWindow()) return;
                showList(waiting, read);
            });
        });
    }

    private void showList(View waiting, String list) {
        pane.removeView(waiting);
        if (list == null) {
            Ui.below(pane, Ui.body(activity, "There is no list yet: it is made with the game's changed files, after a change or when you press"
                    + " Play. Come back then."), 8);
            return;
        }
        ScrollView box = Ui.log(activity, list, "What moved where");
        box.post(() -> box.scrollTo(0, 0)); // (the box opens at its end by itself)
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(activity, 260));
        size.topMargin = Ui.dp(activity, 8);
        pane.addView(box, size);
        View share = Ui.below(pane, Ui.control(activity, 0, "Share the list", Ui.Kind.TONAL,
                () -> LogShare.shareList(activity, list, said -> Ui.below(pane, Ui.warning(activity, said), 8))), 10);
        Ui.chain(Arrays.asList(box, share));
        box.requestFocus();
    }

    private void type(RandoChoices now) {
        ConfirmDialog.ask(activity, "Seed", "Up to eight characters, 0 to 9 and A to F.", "Set seed", now.seed() == 0 ? "" : now.seedText(), 10, typed -> {
            int seed = RandoChoices.seed(typed);
            if (seed == 0) {
                problem = "That is no seed: it has 1 to 8 characters, 0 to 9 and A to F, and isn't 0.";
                page(SEED);
            } else {
                change(SEED, () -> mod.setSeed(seed));
            }
        });
    }

    private void copy(RandoChoices now) {
        activity.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Randomizer seed", now.seedText()));
    }

    private interface Change {
        String make() throws IOException;
    }

    /** A change ended: the page is drawn anew if the pane still shows it, and not over the list of Mods or a list of its own. */
    private void changed(String focus, String said) {
        problem = said;
        if (top == null || !top.isAttachedToWindow()) return;
        int now = scroll.now();
        page(focus);
        scroll.to(now);
    }

    /** Backs up and changes, away from the screen's thread. */
    private void change(String focus, Change change) {
        if (busy) return;
        busy = true;
        problem = "";
        int at = scroll.now();
        page(focus);
        scroll.to(at);
        WORKER.execute(() -> {
            String why;
            try {
                why = change.make();
            } catch (IOException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "the Randomizer can't be changed", e);
                why = "Not changed: the choice can't be saved now. Is the device's storage full?";
            }
            String said = why;
            handler.post(() -> {
                busy = false;
                ModWork.look(activity);
                if (shown != null) shown.changed(focus, said);
            });
        });
    }
}
