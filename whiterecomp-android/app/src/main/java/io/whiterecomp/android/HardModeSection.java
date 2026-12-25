// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.HardMode;
import io.whiterecomp.android.core.Mod;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Hard Mode's page, over the core's HardMode: the ready-made choice, and below it each change of its own. An entry with two
 * strengths changes over when it is pressed; the others open a list to pick from, and B leaves it. A choice is written at once,
 * into ff13.cfg, never while the game runs.
 */
final class HardModeSection implements ModSection {
    private static final String PRESET = "Ready-made choice";

    private final Activity activity;
    private final HardMode mode;
    private LinearLayout pane;
    private PaneScroll scroll;
    private int picking = -2; // (which list is shown: -1 the ready-made choices, else a change's strengths; -2: the page)
    private int pageScroll; // (how far down the page was when a list was opened from it)
    private String problem = ""; // (why the last choice wasn't written)

    HardModeSection(Activity activity, HardMode mode) {
        this.activity = activity;
        this.mode = mode;
    }

    @Override
    public Mod mod() {
        return mode;
    }

    @Override
    public String state() throws IOException {
        return mode.preset();
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        scroll = new PaneScroll(pane);
        picking = -2;
        problem = "";
        showPage(PRESET);
        scroll.to(0);
    }

    @Override
    public boolean back() {
        if (picking == -2) return false;
        String from = picking < 0 ? PRESET : HardMode.CHANGES.get(picking).name();
        picking = -2;
        showPage(from);
        scroll.to(pageScroll);
        return true;
    }

    /** @param focus the name of the row that gets the controller's focus */
    private void showPage(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, mode.name()), 0);
        Ui.below(pane, Ui.body(activity, "Pick HARD with a new game on the title. That game's Saves stay HARD."), 6);
        Ui.below(pane, Ui.body(activity, "A change counts the next time the game starts."), 4);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        String preset;
        int[] changes;
        try {
            preset = mode.preset();
            changes = mode.changes();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "Hard Mode can't be read", e);
            Ui.below(pane, Ui.body(activity, "It can't be read now: this device's storage can't be reached."), 6);
            return;
        }
        List<View> rows = new ArrayList<>();
        rows.add(focused(Ui.below(pane, Ui.row(activity, PRESET, "From mild to everything. A change of your own makes it Custom.", preset,
                () -> list(-1)), 12), PRESET, focus));
        Ui.below(pane, Ui.section(activity, "What HARD changes"), 18);
        Ui.below(pane, Ui.body(activity, "With all of them off, HARD does what the choice Hard does."), 4);
        for (int i = 0; i < changes.length; i++) {
            int change = i;
            HardMode.Change what = HardMode.CHANGES.get(i);
            int now = changes[i];
            rows.add(focused(Ui.below(pane, Ui.row(activity, what.name(), what.note(), what.choices().get(now), () -> press(change, now)), 8),
                    what.name(), focus));
        }
        Ui.chain(rows);
    }

    private View focused(View row, String name, String focus) {
        if (name.equals(focus)) row.requestFocus();
        return row;
    }

    private void press(int change, int now) {
        if (HardMode.CHANGES.get(change).choices().size() > 2) {
            list(change);
            return;
        }
        int at = scroll.now();
        choose(() -> mode.choose(change, 1 - now));
        showPage(HardMode.CHANGES.get(change).name());
        scroll.to(at);
    }

    /** The list of the ready-made choices (-1), or of a change's strengths. */
    private void list(int which) {
        String preset;
        int[] changes;
        try {
            preset = mode.preset();
            changes = mode.changes();
        } catch (IOException e) {
            showPage(PRESET); // (which says so)
            return;
        }
        pageScroll = scroll.now();
        picking = which;
        problem = "";
        List<String> labels = new ArrayList<>();
        String now;
        if (which < 0) {
            now = preset;
            if (preset.equals(HardMode.CUSTOM)) labels.add(HardMode.CUSTOM);
            for (HardMode.Preset ready : HardMode.PRESETS) labels.add(ready.name());
        } else {
            now = HardMode.CHANGES.get(which).choices().get(changes[which]);
            labels.addAll(HardMode.CHANGES.get(which).choices());
        }
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, which < 0 ? PRESET : HardMode.CHANGES.get(which).name()), 0);
        Ui.below(pane, Ui.body(activity, which < 0 ? "A ready-made choice sets all the changes at once." : HardMode.CHANGES.get(which).note()), 6);
        View start = null;
        for (int i = 0; i < labels.size(); i++) {
            String label = labels.get(i);
            int strength = i;
            View control = Ui.below(pane, Ui.control(activity, 0, label, Ui.Kind.TAB, () -> {
                if (which < 0) {
                    if (!label.equals(HardMode.CUSTOM)) choose(() -> mode.choosePreset(label));
                } else {
                    choose(() -> mode.choose(which, strength));
                }
                back();
            }), i == 0 ? 12 : 2);
            control.setSelected(label.equals(now));
            if (label.equals(now)) start = control;
        }
        scroll.to(0);
        if (start != null) start.requestFocus();
    }

    private interface Choice {
        boolean write() throws IOException;
    }

    private void choose(Choice choice) {
        problem = "";
        try {
            if (!choice.write()) problem = "Not changed: the game is running. Close it first.";
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "Hard Mode can't be written", e);
            problem = "Not changed: the choice can't be saved now. Is the device's storage full?";
        }
    }
}
