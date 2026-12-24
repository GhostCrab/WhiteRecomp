// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Typeface;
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
 * What is on the second screen: a tab for each page, the page that is up below them, and under every page the bar with the turbo switch, the speed switch and "Hide".
 * It draws what the core says ({@link Companion.Bar}, the page that is up) and passes taps on; its measures and colors are CompanionStyle's. Made
 * for touch alone: nothing in it takes the focus.
 */
final class CompanionView extends LinearLayout {
    private static final int TAB_HEIGHT_DP = 56;
    private static final int DIM = 0xE0000000; // (black, most of the way)

    /** A finger on a tab, or on one of the bar's three. */
    interface Taps {
        /** A finger came down anywhere here. @return true when that only woke the dimmed screen: the touch does nothing else */
        boolean touched();

        void pick(Companion.Page page);

        void turbo();

        void speed();

        void hide();
    }

    private final Switch turbo;
    private final Switch speed;
    private final List<CompanionPageView> pages;
    private final List<Switch> tabs = new ArrayList<>(); // (one for each of those, in their order)
    private final FrameLayout page;
    private final Map<CompanionPageView, View> views = new HashMap<>(); // (each made when it is first up)
    private CompanionPageView up; // (the page that is up; null: there is none)
    private boolean onScreen;
    private final Taps taps;
    private boolean dimmed;
    private boolean waking; // (the touch that woke it, until its finger is up)

    CompanionView(Context c, Taps taps, List<CompanionPageView> pages) {
        super(c);
        this.taps = taps;
        setOrientation(VERTICAL);
        setBackgroundColor(c.getColor(CompanionStyle.GROUND));
        int margin = Ui.dp(c, CompanionStyle.MARGIN_DP);
        setPadding(margin, margin, margin, margin);
        this.pages = pages.stream().sorted(Comparator.comparing(CompanionPageView::page)).collect(Collectors.toList());
        LinearLayout row = new LinearLayout(c);
        for (CompanionPageView one : this.pages) {
            Switch tab = new Switch(c, one.title(), () -> taps.pick(one.page()));
            row.addView(tab, place(c, 0, 1, tabs.isEmpty() ? 0 : CompanionStyle.GAP_DP));
            tabs.add(tab);
        }
        if (!tabs.isEmpty()) addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, TAB_HEIGHT_DP)));
        page = new FrameLayout(c);
        LayoutParams rest = new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rest.topMargin = rest.bottomMargin = Ui.dp(c, CompanionStyle.GAP_DP);
        addView(page, rest);

        LinearLayout bar = new LinearLayout(c);
        turbo = new Switch(c, "TURBO", taps::turbo);
        speed = new Switch(c, "SPEED", taps::speed);
        Switch hide = new Switch(c, "Hide", taps::hide);
        bar.addView(turbo, place(c, 0, 1, 0));
        bar.addView(speed, place(c, 0, 1, CompanionStyle.GAP_DP));
        bar.addView(hide, place(c, Ui.dp(c, CompanionStyle.HIDE_WIDTH_DP), 0, CompanionStyle.GAP_DP));
        hide.show(false, "", "");
        addView(bar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, CompanionStyle.SWITCH_HEIGHT_DP)));
    }

    private static LayoutParams place(Context c, int width, float weight, int leftDp) {
        LayoutParams at = new LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        at.leftMargin = Ui.dp(c, leftDp);
        return at;
    }

    /** Everything on the second screen dimmed, or lit again. */
    void dim(boolean on) {
        if (on == dimmed) return;
        dimmed = on;
        invalidate();
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (dimmed) canvas.drawColor(DIM);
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

    void update(Companion.Bar bar, Companion.Page now) {
        select(now);
        String note = bar.switches() ? "" : "Needs a new Build";
        turbo.show(bar.turbo(), bar.switches() ? bar.turbo() ? "On" : "Off" : "", note);
        speed.show(bar.fast(), bar.speed(), note);
    }

    private void select(Companion.Page now) {
        for (int i = 0; i < pages.size(); i++) tabs.get(i).show(pages.get(i).page() == now, "", "");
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
            title = text(c, CompanionStyle.NAME_SP);
            value = text(c, CompanionStyle.VALUE_SP);
            note = text(c, CompanionStyle.NOTE_SP);
            title.setText(name);
            setOnClickListener(v -> tap.run());
        }

        private TextView text(Context c, float sp) {
            TextView t = new TextView(c);
            t.setTextSize(sp);
            t.setTypeface(Typeface.create(Typeface.SANS_SERIF, 700, false));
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
            setBackground(Ui.round(c.getColor(lit ? CompanionStyle.LIT : CompanionStyle.SWITCH), Ui.dp(c, CompanionStyle.RADIUS_DP)));
            int ink = c.getColor(unusable ? CompanionStyle.INK_QUIET : lit ? CompanionStyle.INK_ON_LIT : CompanionStyle.INK);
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
