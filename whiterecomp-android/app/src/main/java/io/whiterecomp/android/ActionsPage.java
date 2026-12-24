// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.QuickActions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The Companion's page "Actions": the speed the speed switch uses (a slower and a faster, and the common ones at a tap), a switch
 * for each booster, Pause and Options. What it shows and what a tap does is the core's QuickActions; its tiles are the bar's
 * (CompanionView.Switch), its measures CompanionStyle's.
 */
final class ActionsPage implements CompanionPageView {
    /** The speeds with a tile of their own; the others are reached a step at a time. */
    private static final List<String> COMMON = Arrays.asList("1.5", "2", "3", "4", "6", "8");

    private static final int ROW_DP = 64, STEP_DP = 56, BOOSTERS_IN_A_ROW = 3;

    private final QuickActions actions;
    private final Runnable changed;
    private LinearLayout page; // (null: not on a window)
    private List<String> built; // (the boosters the tiles were made for; null: none yet)
    private CompanionView.Switch speed;
    private CompanionView.Switch pause;
    private final List<CompanionView.Switch> speeds = new ArrayList<>();
    private final List<CompanionView.Switch> boosters = new ArrayList<>();
    private boolean failed; // (said once)

    /** @param changed told after a tap, for what else shows it: the bar, the Dock */
    ActionsPage(QuickActions actions, Runnable changed) {
        this.actions = actions;
        this.changed = changed;
    }

    @Override
    public Companion.Page page() {
        return Companion.Page.ACTIONS;
    }

    @Override
    public String title() {
        return "Actions";
    }

    @Override
    public View view(Context window) {
        page = new LinearLayout(window);
        page.setOrientation(LinearLayout.VERTICAL);
        built = null;
        return page;
    }

    @Override
    public void shown(boolean on) {}

    @Override
    public void update() {
        if (page == null) return;
        QuickActions.Shown shown;
        try {
            shown = actions.shown();
        } catch (IOException e) {
            if (!failed) Log.w(LauncherActivity.TAG, "the options can't be read for the Companion", e);
            failed = true;
            say("The options can't be read");
            return;
        }
        failed = false;
        if (!shown.usable()) {
            say("Needs a new Build");
            return;
        }
        List<String> now = shown.boosters().stream().map(b -> b.option().label()).collect(Collectors.toList());
        if (!now.equals(built)) build(shown, now);
        int common = 0;
        for (QuickActions.Speed one : shown.speeds()) {
            if (one.picked()) speed.show(false, one.value().label(), "");
            if (COMMON.contains(one.value().id())) speeds.get(common++).show(one.picked(), "", "");
        }
        for (int i = 0; i < boosters.size(); i++) boosters.get(i).show(shown.boosters().get(i).lit(), shown.boosters().get(i).state(), "");
        pause.show(shown.paused(), shown.paused() ? "Game paused" : "", "");
    }

    private void say(String words) {
        if (built == null && page.getChildCount() == 1 && words.contentEquals(((TextView) page.getChildAt(0)).getText())) return;
        built = null;
        page.removeAllViews();
        TextView text = Ui.text(page.getContext(), words, CompanionStyle.NAME_SP, CompanionStyle.INK_QUIET, 700);
        text.setGravity(Gravity.CENTER);
        page.addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void build(QuickActions.Shown shown, List<String> names) {
        Context c = page.getContext();
        page.removeAllViews();
        speeds.clear();
        boosters.clear();
        built = names;

        page.addView(Ui.text(c, "Speed of the speed switch", CompanionStyle.NOTE_SP, CompanionStyle.INK_QUIET, 700));
        LinearLayout row = new LinearLayout(c);
        add(row, new CompanionView.Switch(c, "\u2212", () -> tap(() -> actions.stepSpeed(-1))), STEP_DP);
        speed = new CompanionView.Switch(c, "", () -> {});
        add(row, speed, ROW_DP + 8);
        add(row, new CompanionView.Switch(c, "+", () -> tap(() -> actions.stepSpeed(1))), STEP_DP);
        for (QuickActions.Speed one : shown.speeds()) {
            if (!COMMON.contains(one.value().id())) continue;
            CompanionView.Switch tile = new CompanionView.Switch(c, one.value().label(), () -> tap(() -> actions.pickSpeed(one.value())));
            speeds.add(tile);
            add(row, tile, 0);
        }
        below(row, 4);

        LinearLayout line = null;
        for (int i = 0; i < shown.boosters().size(); i++) {
            QuickActions.Booster one = shown.boosters().get(i);
            if (i % BOOSTERS_IN_A_ROW == 0) {
                line = new LinearLayout(c);
                below(line, CompanionStyle.GAP_DP);
            }
            CompanionView.Switch tile = new CompanionView.Switch(c, one.option().label(), () -> tap(() -> actions.tapBooster(one.option())));
            boosters.add(tile);
            add(line, tile, 0);
        }

        LinearLayout last = new LinearLayout(c);
        pause = new CompanionView.Switch(c, "Pause", () -> tap(actions::tapPause));
        add(last, pause, 0);
        CompanionView.Switch options = new CompanionView.Switch(c, "Options", () -> tap(actions::tapOptions));
        add(last, options, 0);
        options.show(false, "", "");
        below(last, CompanionStyle.GAP_DP);
    }

    /** @param widthDp 0 to share what is left */
    private static void add(LinearLayout row, View tile, int widthDp) {
        Context c = row.getContext();
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(Ui.dp(c, widthDp), ViewGroup.LayoutParams.MATCH_PARENT, widthDp == 0 ? 1 : 0);
        if (row.getChildCount() > 0) at.leftMargin = Ui.dp(c, CompanionStyle.GAP_DP / 2);
        row.addView(tile, at);
    }

    private void below(View row, int gapDp) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(page.getContext(), ROW_DP));
        at.topMargin = Ui.dp(page.getContext(), gapDp);
        page.addView(row, at);
    }

    private interface Tap {
        void run() throws IOException;
    }

    private void tap(Tap what) {
        try {
            what.run();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the option can't be changed from the Companion", e);
        }
        update();
        changed.run();
    }
}
