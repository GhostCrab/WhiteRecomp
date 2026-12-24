// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.Option;
import io.whiterecomp.android.core.QuickActions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The Companion's page "Actions": the speed the speed switch uses (the common ones at a tap, every other by a slower and a
 * faster), a switch for each booster, Pause and Options. While the game is held, Pause is the page's one white block. What it shows and what a tap does is the core's QuickActions; its Views are
 * CompanionParts', its measures and colors CompanionStyle's.
 */
final class ActionsPage implements CompanionPageView {
    /** The speeds with a button of their own; the others are reached a step at a time. */
    private static final List<String> COMMON = Arrays.asList("1.5", "2", "3", "4", "6", "8");

    private static final int STEP_DP = 54, VALUE_DP = 72, BOOSTERS_IN_A_ROW = 3;
    private static final int HEADING_DP = 24, UNDER_HEADING_DP = 4, GROUP_GAP_DP = 8, ICON_DP = 36;

    private final QuickActions actions;
    private final Runnable changed;
    private LinearLayout page; // (null: not on a window)
    private List<String> built; // (the boosters the buttons were made for; null: none yet)
    private View anySpeed; // (the one picked, with a slower and a faster; its edge says "picked" when no button below does)
    private TextView speed, slower, faster;
    private Pause pause;
    private final List<TextView> speeds = new ArrayList<>();
    private final List<Booster> boosters = new ArrayList<>();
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
            say("The options can't be read.", () -> CompanionParts.empty(page.getContext(), "The options can't be read."));
            return;
        }
        failed = false;
        if (!shown.usable()) {
            say("new Build", () -> CompanionParts.needsNewBuild(page.getContext()));
            return;
        }
        List<String> now = shown.boosters().stream().map(b -> b.option().label()).collect(Collectors.toList());
        if (!now.equals(built)) build(shown, now);
        int common = 0;
        boolean onAButton = false;
        for (QuickActions.Speed one : shown.speeds()) {
            if (one.picked()) speed.setText(one.value().label());
            if (!COMMON.contains(one.value().id())) continue;
            CompanionParts.pick(speeds.get(common++), one.picked());
            onAButton |= one.picked();
        }
        if (anySpeed.isSelected() == onAButton) {
            anySpeed.setSelected(!onAButton);
            CompanionParts.look(anySpeed, onAButton ? CompanionParts.Look.CARD : CompanionParts.Look.PICKED);
        }
        CompanionParts.usable(slower, !shown.speeds().get(0).picked());
        CompanionParts.usable(faster, !shown.speeds().get(shown.speeds().size() - 1).picked());
        for (int i = 0; i < boosters.size(); i++) boosters.get(i).show(shown.boosters().get(i));
        pause.show(shown.paused());
    }

    /** @param which of the sentences it is, so that it is made once */
    private void say(String which, Supplier<View> sentence) {
        if (which.equals(said)) return;
        said = which;
        built = null;
        page.removeAllViews();
        page.addView(sentence.get(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void build(QuickActions.Shown shown, List<String> names) {
        Context c = page.getContext();
        page.removeAllViews();
        speeds.clear();
        boosters.clear();
        said = null;
        built = names;

        heading("Game speed", "for the switch below", 0);
        LinearLayout row = new LinearLayout(c);
        for (QuickActions.Speed one : shown.speeds()) {
            if (!COMMON.contains(one.value().id())) continue;
            TextView button = CompanionParts.button(c, one.value().label(), () -> tap(() -> actions.pickSpeed(one.value())));
            speeds.add(button);
            add(row, button, 0);
        }
        add(row, anySpeed(c), 2 * STEP_DP + VALUE_DP);
        below(row, UNDER_HEADING_DP);

        heading("Boosters", "", GROUP_GAP_DP);
        LinearLayout line = null;
        for (int i = 0; i < shown.boosters().size(); i++) {
            Option option = shown.boosters().get(i).option();
            if (i % BOOSTERS_IN_A_ROW == 0) {
                line = new LinearLayout(c);
                below(line, i == 0 ? UNDER_HEADING_DP : CompanionStyle.GAP_DP);
            }
            Booster one = new Booster(c, option, () -> tap(() -> actions.tapBooster(option)));
            boosters.add(one);
            add(line, one, 0);
        }

        LinearLayout last = new LinearLayout(c);
        pause = new Pause(c, () -> tap(actions::tapPause));
        add(last, pause, 0);
        ((LinearLayout.LayoutParams) pause.getLayoutParams()).weight = 2;
        add(last, CompanionParts.button(c, "Options", () -> tap(actions::tapOptions)), 0);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rest.topMargin = Ui.dp(c, CompanionStyle.MARGIN_DP);
        page.addView(last, rest);
    }

    /** A group's name, and in quieter words beside it what it is for. */
    private void heading(String name, String about, int gapDp) {
        Context c = page.getContext();
        LinearLayout l = new LinearLayout(c);
        TextView head = CompanionParts.heading(c, name);
        head.setIncludeFontPadding(false);
        l.addView(head);
        TextView more = CompanionParts.label(c, about);
        more.setIncludeFontPadding(false);
        more.setPadding(Ui.dp(c, CompanionStyle.GAP_DP), 0, 0, 0);
        l.addView(more);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, HEADING_DP));
        at.topMargin = Ui.dp(c, gapDp);
        page.addView(l, at);
    }

    /** The speed picked between a slower and a faster, on one ground. */
    private View anySpeed(Context c) {
        LinearLayout l = new LinearLayout(c);
        slower = step(c, "\u2212", "Slower", -1);
        faster = step(c, "+", "Faster", 1);
        speed = CompanionParts.number(c, CompanionStyle.LARGE_NUMBER_SP);
        speed.setMaxLines(1);
        speed.setHorizontallyScrolling(false); // (a single line would leave a centered word out of the preview's picture)
        speed.setGravity(Gravity.CENTER);
        l.addView(slower, new LinearLayout.LayoutParams(Ui.dp(c, STEP_DP), ViewGroup.LayoutParams.MATCH_PARENT));
        l.addView(speed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        l.addView(faster, new LinearLayout.LayoutParams(Ui.dp(c, STEP_DP), ViewGroup.LayoutParams.MATCH_PARENT));
        CompanionParts.look(l, CompanionParts.Look.CARD);
        anySpeed = l;
        return l;
    }

    private TextView step(Context c, String sign, String name, int by) {
        TextView t = CompanionParts.button(c, sign, () -> tap(() -> actions.stepSpeed(by)));
        t.setTextSize(CompanionStyle.LARGE_NUMBER_SP);
        t.setIncludeFontPadding(false);
        t.setContentDescription(name);
        CompanionParts.look(t, CompanionParts.Look.NONE);
        return t;
    }

    /** A booster's name and what it stands at, lit while on; one with more than two values has a dash for each of them. */
    private static final class Booster extends LinearLayout {
        private final TextView name, state;
        private final CompanionParts.Steps steps; // (null: only on and off)
        private QuickActions.Booster shown;

        Booster(Context c, Option option, Runnable tap) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            name = words(c, option.label(), CompanionStyle.LABEL_SP);
            state = words(c, "", CompanionStyle.NUMBER_SP);
            addView(name);
            addView(state);
            steps = option.values().size() > 2 ? new CompanionParts.Steps(c, option.values().size()) : null;
            if (steps != null) {
                LayoutParams at = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                at.topMargin = Ui.dp(c, 3);
                addView(steps, at);
            }
            CompanionParts.tappable(this, tap);
        }

        void show(QuickActions.Booster now) {
            if (now.equals(shown)) return;
            shown = now;
            Context c = getContext();
            CompanionParts.look(this, now.lit() ? CompanionParts.Look.LIT : CompanionParts.Look.CARD);
            name.setTextColor(c.getColor(now.lit() ? CompanionStyle.INK_ON_LIT : CompanionStyle.INK));
            int ink = c.getColor(now.lit() ? CompanionStyle.INK_ON_LIT : CompanionStyle.INK_QUIET); // (as in the bar: only what is on calls)
            state.setTextColor(ink);
            state.setText(now.state());
            int at = 0;
            while (at < now.option().values().size() - 1 && !now.option().values().get(at).label().equals(now.state())) at++;
            if (steps != null) steps.show(at, ink);
            setContentDescription(now.option().label() + ": " + now.state());
        }
    }

    /** Pause, and while the game is held the way back in white; the bar has that way back on the other pages (CompanionView). */
    static final class Pause extends LinearLayout {
        private final ImageView sign;
        private final TextView name, more;
        private Boolean shown;

        Pause(Context c, Runnable tap) {
            super(c);
            setGravity(Gravity.CENTER);
            sign = new ImageView(c);
            LayoutParams at = new LayoutParams(Ui.dp(c, ICON_DP), Ui.dp(c, ICON_DP));
            at.rightMargin = Ui.dp(c, CompanionStyle.GAP_DP);
            addView(sign, at);
            LinearLayout column = Ui.column(c);
            name = words(c, "", CompanionStyle.LARGE_NUMBER_SP);
            more = words(c, "Tap to resume", CompanionStyle.BODY_SP);
            name.setGravity(Gravity.START);
            more.setGravity(Gravity.START);
            column.addView(name);
            column.addView(more);
            addView(column);
            CompanionParts.tappable(this, tap);
        }

        void show(boolean held) {
            if (shown != null && shown == held) return;
            shown = held;
            Context c = getContext();
            CompanionParts.Look look = held ? CompanionParts.Look.HELD : CompanionParts.Look.CARD;
            CompanionParts.look(this, look);
            sign.setImageDrawable(Ui.icon(c, held ? R.drawable.ic_play : R.drawable.ic_pause, look.ink));
            name.setText(held ? "Game paused" : "Pause");
            name.setTextSize(held ? CompanionStyle.LARGE_NUMBER_SP : CompanionStyle.HEADING_SP);
            name.setTextColor(c.getColor(look.ink));
            more.setTextColor(c.getColor(look.ink));
            more.setVisibility(held ? VISIBLE : GONE);
            setContentDescription(held ? "Game paused. Tap to resume" : "Pause");
        }
    }

    private static TextView words(Context c, String s, float sp) {
        TextView t = Ui.text(c, s, sp, CompanionStyle.INK, CompanionStyle.BOLD);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        return t;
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
