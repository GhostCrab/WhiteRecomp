// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Mod;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.mods.rando.RandoChoices;
import io.whiterecomp.android.core.mods.rando.RandoPart;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Randomizer's page, over the core's RandomizerMod: the switch, the seed, and each part with its strength, which a press
 * steps through. Every change backs up the saves first, on a thread of its own; a press meanwhile does nothing.
 */
final class RandomizerSection implements ModSection {
    private static final String USE = "Use it", SEED = "Seed", NEW = "New seed", COPY = "Copy seed";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> new Thread(work, "randomizer"));
    private static volatile boolean busy;

    private final Activity activity;
    private final RandomizerMod mod;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout pane;
    private PaneScroll scroll;
    private String problem = "";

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
        scroll = new PaneScroll(pane);
        problem = "";
        page("");
        scroll.to(0);
    }

    @Override
    public boolean back() {
        return false;
    }

    /** The page anew, with the row of that name focused. */
    private void page(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, mod.name()), 0);
        Ui.below(pane, Ui.body(activity, mod.summary()), 6);
        Ui.below(pane, Ui.body(activity, "Begin a new game with it. A change counts the next time the game starts."), 4);
        Ui.below(pane, Ui.body(activity, "Before each change, all your saves are backed up. While it is on, the automatic sync with Steam pauses;"
                + " after you switch it off, it goes on, and saves made with it go to Steam then."), 4);
        if (busy) Ui.below(pane, Ui.body(activity, "Backing up your saves\u2026"), 8);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        RandoChoices now;
        try {
            now = mod.choices();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Randomizer can't be read", e);
            Ui.below(pane, Ui.body(activity, "It can't be read now: this device's storage can't be reached."), 6);
            return;
        }
        List<View> rows = new ArrayList<>();
        row(rows, USE, "Off, the game is as it was.", now.on() ? "On" : "Off", focus, 12, () -> change(USE, () -> mod.setOn(!now.on())));
        row(rows, SEED, "Friends with the same seed and choices play the same game. Press to type one.", now.seed() == 0 ? "None yet" : now.seedText(),
                focus, 8, () -> type(now));
        row(rows, NEW, "Another game with the same choices.", "", focus, 8, () -> change(NEW, () -> mod.setSeed(RandoChoices.newSeed())));
        if (now.seed() != 0) row(rows, COPY, "Puts the seed on the clipboard.", "", focus, 8, () -> copy(now));
        Ui.below(pane, Ui.section(activity, "What it shuffles"), 18);
        for (RandoPart part : Randomizer.PARTS) {
            int strength = now.strength(part);
            String value = strength < 0 ? "Off" : part.strengths().isEmpty() ? "On" : part.strengths().get(strength);
            int next = strength + 1 < Math.max(1, part.strengths().size()) ? strength + 1 : -1;
            row(rows, part.name(), part.tip(), value, focus, 8, () -> change(part.name(), () -> mod.setPart(part, next)));
        }
        Ui.chain(rows);
    }

    private void row(List<View> rows, String name, String note, String value, String focus, int gap, Runnable onPress) {
        View row = Ui.below(pane, Ui.row(activity, name, note, value, onPress), gap);
        if (name.equals(focus)) row.requestFocus();
        rows.add(row);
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
                problem = said;
                ModWork.look(activity);
                if (!pane.isAttachedToWindow()) return;
                int now = scroll.now();
                page(focus);
                scroll.to(now);
            });
        });
    }
}
