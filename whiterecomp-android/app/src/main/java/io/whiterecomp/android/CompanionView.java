// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Companion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What is on the second screen: a tab for each page, the page that is up below them, and under every page the bar with the turbo
 * switch, the speed switch and "Hide". While the game is held, the Actions page's white "Game paused" block stands in place of
 * the two switches, where the core says so. It draws what the core says ({@link Companion.Bar}, the page that is up) and passes taps
 * on; its measures and colors are CompanionStyle's. Made for touch alone: nothing in it takes the focus.
 */
final class CompanionView extends LinearLayout {
    /** A finger on a tab, on the pin beside them, or on one of the bar's. */
    interface Taps {
        /** A finger came down anywhere here. @return true when that only woke the dimmed screen: the touch does nothing else */
        boolean touched();

        void pick(Companion.Page page);

        void pin();

        void turbo();

        void speed();

        /** "Game paused": the game goes on. */
        void resume();

        void hide();
    }

    private final Switch turbo;
    private final Switch speed;
    private final ActionsPage.Pause resume; // (in their place while the game is held)
    private final List<CompanionPageView> pages;
    private final List<TextView> tabs = new ArrayList<>(); // (one for each of those, in their order)
    private final TextView pin;
    private final FrameLayout page;
    private final Map<CompanionPageView, View> views = new HashMap<>(); // (each made when it is first up)
    private CompanionPageView up; // (the page that is up; null: there is none)
    private boolean onScreen;
    private final Taps taps;
    private boolean waking; // (the touch that woke it, until its finger is up)

    CompanionView(Context window, Taps taps, List<CompanionPageView> pages) {
        super(CompanionStyle.on(window));
        this.taps = taps;
        Context c = getContext(); // (the style's own: every measure on the Companion goes by it)
        setOrientation(VERTICAL);
        setBackgroundColor(c.getColor(CompanionStyle.GROUND));
        int margin = Ui.dp(c, CompanionStyle.MARGIN_DP);
        setPadding(margin, margin, margin, margin);
        this.pages = pages.stream().sorted(Comparator.comparing(CompanionPageView::page)).collect(Collectors.toList());
        LinearLayout row = new LinearLayout(c);
        for (CompanionPageView one : this.pages) {
            TextView tab = CompanionParts.tab(c, one.title(), () -> taps.pick(one.page()));
            row.addView(tab, place(c, 0, 1, tabs.isEmpty() ? 0 : CompanionStyle.GAP_DP));
            tabs.add(tab);
        }
        pin = CompanionParts.pin(c, taps::pin);
        row.addView(pin, place(c, Ui.dp(c, CompanionStyle.PIN_WIDTH_DP), 0, CompanionStyle.GAP_DP));
        if (!tabs.isEmpty()) addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, CompanionStyle.TABS_HEIGHT_DP)));
        page = new FrameLayout(c);
        LayoutParams rest = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rest.topMargin = tabs.isEmpty() ? 0 : margin;
        rest.bottomMargin = margin;
        addView(page, rest);

        LinearLayout bar = new LinearLayout(c);
        turbo = new Switch(c, "Turbo", taps::turbo);
        speed = new Switch(c, "Game speed", taps::speed);
        resume = new ActionsPage.Pause(c, taps::resume);
        resume.show(true);
        resume.setVisibility(View.GONE);
        Switch hide = new Switch(c, "Hide", taps::hide);
        bar.addView(turbo, place(c, 0, 1, 0));
        bar.addView(speed, place(c, 0, 1, CompanionStyle.GAP_DP));
        bar.addView(resume, place(c, 0, 2, 0));
        bar.addView(hide, place(c, Ui.dp(c, CompanionStyle.HIDE_WIDTH_DP), 0, CompanionStyle.GAP_DP));
        hide.show(false, "", "");
        addView(bar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, CompanionStyle.BAR_HEIGHT_DP)));
    }

    private static LayoutParams place(Context c, int width, float weight, int leftDp) {
        LayoutParams at = new LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        at.leftMargin = Ui.dp(c, leftDp);
        return at;
    }

    /** Everything on the second screen dimmed, or lit again. */
    void dim(boolean on) {
        CompanionParts.dim(this, on);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            waking = taps.touched();
            if (waking) dim(false);
        }
        return waking || super.dispatchTouchEvent(e);
    }

    /** The window came on the screen, or left it. */
    void shown(boolean on) {
        onScreen = on;
        if (up != null) up.shown(on);
    }

    /** Ten times a second, for the page that is up alone. */
    void tick() {
        if (up != null) up.update();
    }

    void update(Companion.Bar bar, Companion.Page now, boolean pinned) {
        select(now, pinned);
        CompanionParts.pickPin(pin, pinned);
        String note = bar.switches() ? "" : "Needs a new Build";
        turbo.show(bar.turbo(), bar.switches() ? bar.turbo() ? "On" : "Off" : "", note);
        speed.show(bar.fast(), bar.speed(), note);
        turbo.setVisibility(bar.held() ? View.GONE : View.VISIBLE);
        speed.setVisibility(bar.held() ? View.GONE : View.VISIBLE);
        resume.setVisibility(bar.held() ? View.VISIBLE : View.GONE);
    }

    private void select(Companion.Page now, boolean pinned) {
        for (int i = 0; i < pages.size(); i++) {
            boolean isUp = pages.get(i).page() == now;
            CompanionParts.pickTab(tabs.get(i), isUp, isUp && pinned);
        }
        CompanionPageView next = pages.stream().filter(one -> one.page() == now).findFirst().orElse(null);
        if (next == up) return;
        if (up != null && onScreen) up.shown(false);
        page.removeAllViews();
        up = next;
        if (up == null) return;
        page.addView(views.computeIfAbsent(up, one -> one.view(getContext())));
        if (onScreen) up.shown(true);
        up.update();
    }

    /** A name, what it stands at below, and lit while on. */
    static final class Switch extends LinearLayout {
        private final String name;
        private final TextView title;
        private final TextView value;
        private final TextView note;
        private String shown; // (only a change is drawn)

        Switch(Context c, String name, Runnable tap) {
            super(c);
            this.name = name;
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            title = text(c, CompanionStyle.BODY_SP);
            value = text(c, CompanionStyle.SWITCH_SP);
            note = text(c, CompanionStyle.LABEL_SP);
            title.setText(name);
            CompanionParts.tappable(this, tap);
        }

        private TextView text(Context c, float sp) {
            TextView t = Ui.text(c, "", sp, CompanionStyle.INK_QUIET, CompanionStyle.BOLD);
            t.setIncludeFontPadding(false);
            t.setGravity(Gravity.CENTER);
            addView(t);
            return t;
        }

        void show(boolean lit, String stands, String about) {
            String now = lit + " " + stands + " " + about;
            if (now.equals(shown)) return;
            shown = now;
            Context c = getContext();
            boolean unusable = !about.isEmpty();
            setEnabled(!unusable);
            CompanionParts.look(this, lit ? CompanionParts.Look.LIT : unusable ? CompanionParts.Look.BARE : CompanionParts.Look.CARD);
            int ink = c.getColor(lit ? CompanionStyle.INK_ON_LIT : CompanionStyle.INK_QUIET); // (quiet while off: only what is on calls)
            title.setTextColor(ink);
            value.setTextColor(ink);
            note.setTextColor(ink);
            value.setText(stands);
            value.setVisibility(stands.isEmpty() ? View.GONE : View.VISIBLE);
            note.setText(about);
            note.setVisibility(about.isEmpty() ? View.GONE : View.VISIBLE);
            setContentDescription((name + (stands.isEmpty() ? "" : ": " + stands) + " " + about).trim());
        }
    }
}
