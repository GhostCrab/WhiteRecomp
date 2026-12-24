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
 * for each booster, Pause and Options. What it shows and what a tap does is the core's QuickActions; its Views are
 * CompanionParts', its measures and colors CompanionStyle's.
 */
final class ActionsPage implements CompanionPageView {
    /** The speeds with a button of their own; the others are reached a step at a time. */
    private static final List<String> COMMON = Arrays.asList("1.5", "2", "3", "4", "6", "8");

    private static final int STEP_DP = 52, VALUE_DP = 72, BOOSTERS_IN_A_ROW = 3;

    private final QuickActions actions;
    private final Runnable changed;
    private LinearLayout page; // (null: not on a window)
    private List<String> built; // (the boosters the buttons were made for; null: none yet)
    private TextView speed;
    private TextView pause;
    private final List<TextView> speeds = new ArrayList<>();
    private final List<TextView> boosters = new ArrayList<>();
    private String said; // (the sentence shown instead of the buttons; null: none)
    private boolean failed; // (logged once)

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
        said = null;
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
            if (one.picked()) speed.setText(one.value().label());
            if (COMMON.contains(one.value().id())) CompanionParts.pick(speeds.get(common++), one.picked());
        }
        for (int i = 0; i < boosters.size(); i++) {
            QuickActions.Booster one = shown.boosters().get(i);
            show(boosters.get(i), one.option().label() + "\n" + one.state(), one.lit());
        }
        show(pause, shown.paused() ? "Game paused\nTap to go on" : "Pause", shown.paused());
    }

    /** A switch's words, and lit while on; drawn anew only for a change. */
    private static void show(TextView button, String words, boolean on) {
        String now = on + words;
        if (now.equals(button.getTag())) return;
        button.setTag(now);
        CompanionParts.Look look = on ? CompanionParts.Look.LIT : CompanionParts.Look.CARD;
        CompanionParts.look(button, look);
        button.setTextColor(button.getContext().getColor(on ? look.ink : CompanionStyle.INK_QUIET));
        button.setText(words);
    }

    private void say(String words) {
        if (words.equals(said)) return;
        said = words;
        built = null;
        page.removeAllViews();
        page.addView(CompanionParts.empty(page.getContext(), words), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void build(QuickActions.Shown shown, List<String> names) {
        Context c = page.getContext();
        page.removeAllViews();
        speeds.clear();
        boosters.clear();
        said = null;
        built = names;

        page.addView(CompanionParts.label(c, "Speed of the speed switch"));
        LinearLayout row = new LinearLayout(c);
        add(row, CompanionParts.button(c, "\u2212", () -> tap(() -> actions.stepSpeed(-1))), STEP_DP);
        speed = CompanionParts.number(c, CompanionStyle.LARGE_NUMBER_SP);
        speed.setMaxLines(1);
        speed.setHorizontallyScrolling(false); // (a single line would leave a centered word out of the preview's picture)
        speed.setGravity(Gravity.CENTER);
        add(row, speed, VALUE_DP);
        add(row, CompanionParts.button(c, "+", () -> tap(() -> actions.stepSpeed(1))), STEP_DP);
        for (QuickActions.Speed one : shown.speeds()) {
            if (!COMMON.contains(one.value().id())) continue;
            TextView button = CompanionParts.button(c, one.value().label(), () -> tap(() -> actions.pickSpeed(one.value())));
            speeds.add(button);
            add(row, button, 0);
        }
        below(row, CompanionStyle.GAP_DP / 2);

        LinearLayout line = null;
        for (int i = 0; i < shown.boosters().size(); i++) {
            QuickActions.Booster one = shown.boosters().get(i);
            if (i % BOOSTERS_IN_A_ROW == 0) {
                line = new LinearLayout(c);
                below(line, CompanionStyle.GAP_DP);
            }
            TextView button = twoLines(CompanionParts.button(c, "", () -> tap(() -> actions.tapBooster(one.option()))));
            boosters.add(button);
            add(line, button, 0);
        }

        LinearLayout last = new LinearLayout(c);
        pause = twoLines(CompanionParts.button(c, "", () -> tap(actions::tapPause)));
        add(last, pause, 0);
        add(last, CompanionParts.button(c, "Options", () -> tap(actions::tapOptions)), 0);
        below(last, CompanionStyle.GAP_DP);
    }

    private static TextView twoLines(TextView button) {
        button.setMaxLines(2);
        button.setIncludeFontPadding(false);
        return button;
    }

    /** @param widthDp 0 to share what is left */
    private static void add(LinearLayout row, View view, int widthDp) {
        Context c = row.getContext();
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(Ui.dp(c, widthDp), ViewGroup.LayoutParams.MATCH_PARENT, widthDp == 0 ? 1 : 0);
        if (row.getChildCount() > 0) at.leftMargin = Ui.dp(c, CompanionStyle.GAP_DP);
        row.addView(view, at);
    }

    private void below(View row, int gapDp) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(page.getContext(), CompanionStyle.TOUCH_DP));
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
