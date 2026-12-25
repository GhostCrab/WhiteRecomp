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
 * strengths changes over when it is pressed; the others open a list to pick from, and B leaves it. The ready-made choice stays in sight
 * while the changes scroll, since each of them can make it another. A choice is written at once, into ff13.cfg, never while the game
 * runs.
 */
final class HardModeSection implements ModSection {
    private static final String PRESET = "Ready-made choice";

    private final Activity activity;
    private final HardMode mode;
    private LinearLayout pane;
    private PaneScroll scroll;
    /** What {@link #shownList} says beside a change's place in {@code HardMode.CHANGES}: the page itself, or the ready-made choices. */
    private static final int THE_PAGE = -2, READY_MADE = -1;
    private int shownList = THE_PAGE;
    private int pageScroll; // (how far down the page was when a list was opened from it)
    private String said = ""; // (why the last choice wasn't written, or what it did beyond itself: over its row)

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
        shownList = THE_PAGE;
        said = "";
        showPage(PRESET);
        scroll.to(0);
    }

    @Override
    public boolean back() {
        if (shownList == THE_PAGE) return false;
        String from = shownList == READY_MADE ? PRESET : HardMode.CHANGES.get(shownList).name();
        shownList = THE_PAGE;
        showPage(from);
        scroll.to(pageScroll);
        return true;
    }

    /** @param focus the name of the row that gets the controller's focus */
    private void showPage(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, mode.name()), 0);
        Ui.below(pane, Ui.body(activity, "For a new game that you begin with HARD on the title. Its saves stay HARD."), 6);
        Ui.below(pane, Ui.body(activity, ModsPane.NEXT_START), 4);
        String preset;
        int[] changes;
        try {
            preset = mode.preset();
            changes = mode.changes();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "Hard Mode can't be read", e);
            Ui.below(pane, Ui.warning(activity, ModsPane.UNREADABLE), 8);
            return;
        }
        List<View> rows = new ArrayList<>();
        if (PRESET.equals(focus)) sayWhatWasSaid();
        // (in a column of the card's color: the changes go away under it)
        LinearLayout top = Ui.below(pane, Ui.column(activity), 4);
        top.setBackgroundColor(activity.getColor(R.color.card));
        top.setPadding(0, Ui.dp(activity, 8), 0, Ui.dp(activity, 8));
        rows.add(focused(Ui.below(top, Ui.leads(Ui.row(activity, PRESET, "Sets all seven changes at once.", preset, () -> list(-1)), R.drawable.ic_chevron), 0),
                PRESET, focus));
        Ui.below(pane, Ui.section(activity, "What HARD changes"), 8);
        for (int i = 0; i < changes.length; i++) {
            int change = i;
            HardMode.Change what = HardMode.CHANGES.get(i);
            int now = changes[i];
            if (what.name().equals(focus)) sayWhatWasSaid();
            LinearLayout row = Ui.row(activity, what.name(), what.note(), what.choices().get(now), () -> press(change, now));
            if (now == 0) Ui.quiet(row);
            if (what.choices().size() > 2) Ui.leads(row, R.drawable.ic_chevron);
            rows.add(focused(Ui.below(pane, row, 8), what.name(), focus));
        }
        Ui.chain(rows);
        scroll.pin(top, rows.get(rows.size() - 1));
    }

    private void sayWhatWasSaid() {
        if (!said.isEmpty()) Ui.below(pane, Ui.warning(activity, said), 10);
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
        choose(change, 1 - now);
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
        shownList = which;
        said = "";
        List<PickList.Choice> choices = new ArrayList<>();
        if (which < 0) {
            int picked = 0;
            boolean custom = preset.equals(HardMode.CUSTOM);
            if (custom) choices.add(new PickList.Choice(HardMode.CUSTOM, "The changes as you set them."));
            for (HardMode.Preset ready : HardMode.PRESETS) {
                if (ready.name().equals(preset)) picked = choices.size();
                choices.add(new PickList.Choice(ready == HardMode.STANDARD ? ready.name() + " (default)" : ready.name(), ready.note()));
            }
            PickList.show(activity, pane, PRESET, "", choices, picked, place -> {
                if (!custom || place > 0) write(() -> mode.choosePreset(HardMode.PRESETS.get(custom ? place - 1 : place).name()));
                back();
            });
        } else {
            HardMode.Change change = HardMode.CHANGES.get(which);
            for (String strength : change.choices()) choices.add(new PickList.Choice(strength, ""));
            PickList.show(activity, pane, change.name(), change.note(), choices, changes[which], strength -> {
                choose(which, strength);
                back();
            });
        }
        scroll.to(0);
    }

    private void choose(int change, int strength) {
        boolean last = false;
        try {
            last = strength == 0 && mode.isLast(change);
        } catch (IOException e) { // (the writing says so)
            Log.w(LauncherActivity.TAG, "Hard Mode can't be read", e);
        }
        write(() -> mode.choose(change, strength));
        if (last && said.isEmpty()) said = "With no change left, HARD is back to the ready-made choice \u201cHard\u201d.";
    }

    private interface Choice {
        boolean write() throws IOException;
    }

    private void write(Choice choice) {
        said = "";
        try {
            if (!choice.write()) said = "Not changed: the game is running. Close it first.";
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "Hard Mode can't be written", e);
            said = "Not changed: the choice can't be saved now. Is the device's storage full?";
        }
    }
}
