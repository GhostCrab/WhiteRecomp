// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Companion;
import java.util.List;

/**
 * What is on the second screen: the page above, and under every page the bar with the turbo switch, the speed switch and "Hide".
 * It draws what the core says ({@link Companion.Bar}) and passes taps on; its measures and colors are CompanionStyle's. Made
 * for touch alone: nothing in it takes the focus.
 */
final class CompanionView extends LinearLayout {
    /** A finger on one of the bar's three. */
    interface Taps {
        void turbo();

        void speed();

        void hide();
    }

    private final Switch turbo;
    private final Switch speed;
    private final CompanionPageView up; // (the page that is up; null: there is none)

    CompanionView(Context c, Taps taps, List<CompanionPageView> pages) {
        super(c);
        setOrientation(VERTICAL);
        setBackgroundColor(c.getColor(CompanionStyle.GROUND));
        int margin = Ui.dp(c, CompanionStyle.MARGIN_DP);
        setPadding(margin, margin, margin, margin);
        FrameLayout page = new FrameLayout(c);
        // (the first: the tabs that pick another come with ticket 53)
        up = pages.isEmpty() ? null : pages.get(0);
        if (up != null) page.addView(up.view(c));
        addView(page, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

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

    /** The window came on the screen, or left it. */
    void shown(boolean on) {
        if (up != null) up.shown(on);
    }

    /** Ten times a second, for the page that is up alone. */
    void tick() {
        if (up != null) up.update();
    }

    void update(Companion.Bar bar) {
        String note = bar.switches() ? "" : "Needs a new Build";
        turbo.show(bar.turbo(), bar.switches() ? bar.turbo() ? "On" : "Off" : "", note);
        speed.show(bar.fast(), bar.speed(), note);
    }

    /** A name, what it stands at below, and lit while on. */
    private static final class Switch extends LinearLayout {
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
