// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The Views that the Companion's bar and pages share, plain ones in CompanionStyle's measures and colors. They show what they
 * are told and decide nothing. Every Context here is the one CompanionView gives a page ({@link CompanionStyle#on}). None
 * takes the focus.
 */
final class CompanionParts {
    /** What a card, a button, a tab or a switch looks like. */
    enum Look {
        /** Words alone: a tab whose page isn't up; and the one whose page is. */
        NONE(0, 0, 0, CompanionStyle.INK_QUIET),
        TAB(CompanionStyle.TAB, 0, 0, CompanionStyle.LIT),
        /** Only an edge: a switch that can't be used, or is off on a card. */
        BARE(0, CompanionStyle.CARD_EDGE, CompanionStyle.EDGE_DP, CompanionStyle.INK_QUIET),
        CARD(CompanionStyle.CARD, CompanionStyle.CARD_EDGE, CompanionStyle.EDGE_DP, CompanionStyle.INK),
        /** The one of several that counts now: the active paradigm, the speed picked, the pin while it holds. */
        PICKED(CompanionStyle.PICKED, CompanionStyle.LIT, CompanionStyle.STRONG_EDGE_DP, CompanionStyle.INK),
        /** A switch that is on. */
        LIT(CompanionStyle.LIT, CompanionStyle.LIT, CompanionStyle.EDGE_DP, CompanionStyle.INK_ON_LIT),
        /** A member below a third of their HP; one who is down. */
        WARNING(CompanionStyle.WARNING_GROUND, CompanionStyle.WARNING, CompanionStyle.STRONG_EDGE_DP, CompanionStyle.INK),
        BAD(CompanionStyle.BAD_GROUND, CompanionStyle.BAD, CompanionStyle.STRONG_EDGE_DP, CompanionStyle.INK);

        private final int fill, edge, edgeDp;
        /** The color of the words on it. */
        final int ink;

        Look(int fill, int edge, int edgeDp, int ink) {
            this.fill = fill;
            this.edge = edge;
            this.edgeDp = edgeDp;
            this.ink = ink;
        }
    }

    private CompanionParts() {}

    /** Gives {@code v} that look, and a sign of the finger on it if it can be tapped. Set the tap first, and call this for a change alone. */
    static void look(View v, Look look) {
        Context c = v.getContext();
        int radius = Ui.dp(c, CompanionStyle.RADIUS_DP);
        GradientDrawable shape = Ui.round(look.fill == 0 ? Color.TRANSPARENT : c.getColor(look.fill), radius);
        if (look.edge != 0) shape.setStroke(Ui.dp(c, look.edgeDp), c.getColor(look.edge));
        v.setBackground(!v.hasOnClickListeners() ? shape
                : new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.ice_deep)), shape, Ui.round(Color.BLACK, radius)));
    }

    // ---- words and numbers

    static TextView heading(Context c, CharSequence s) {
        TextView t = Ui.text(c, s, CompanionStyle.HEADING_SP, CompanionStyle.INK, CompanionStyle.BOLD);
        t.setAccessibilityHeading(true);
        return t;
    }

    /** A name, or a line of a list. */
    static TextView body(Context c, CharSequence s) {
        return Ui.text(c, s, CompanionStyle.BODY_SP, CompanionStyle.INK, CompanionStyle.MEDIUM);
    }

    /** What names or explains a thing. */
    static TextView label(Context c, CharSequence s) {
        return Ui.text(c, s, CompanionStyle.LABEL_SP, CompanionStyle.INK_QUIET, CompanionStyle.MEDIUM);
    }

    /** @param sp CompanionStyle's NUMBER_SP, LARGE_NUMBER_SP or HUGE_NUMBER_SP */
    static TextView number(Context c, float sp) {
        TextView t = Ui.text(c, "", sp, CompanionStyle.INK, CompanionStyle.BOLD);
        t.setSingleLine(true);
        t.setFontFeatureSettings("tnum"); // (every digit as wide as the others: a changing number stands still)
        t.setIncludeFontPadding(false);
        return t;
    }

    /** A role's word in its color, to be put together with others by {@code TextUtils.concat}; {@code role} as in CompanionStyle.ROLES. */
    static CharSequence role(Context c, String word, int role) {
        SpannableString s = new SpannableString(word);
        int color = role >= 0 && role < CompanionStyle.ROLES.length ? CompanionStyle.ROLES[role] : CompanionStyle.INK_QUIET;
        s.setSpan(new ForegroundColorSpan(c.getColor(color)), 0, s.length(), 0);
        return s;
    }

    /** All that is on a page with nothing to show: why, in a sentence. */
    static TextView empty(Context c, CharSequence sentence) {
        TextView t = Ui.text(c, sentence, CompanionStyle.HEADING_SP, CompanionStyle.INK_QUIET, CompanionStyle.REGULAR);
        t.setGravity(Gravity.CENTER);
        int side = Ui.dp(c, 60);
        t.setPadding(side, 0, side, 0);
        return t;
    }

    // ---- cards, buttons, rows

    /** A column on a calm ground; {@link #look} gives it another. */
    static LinearLayout card(Context c) {
        LinearLayout l = Ui.column(c);
        int pad = Ui.dp(c, CompanionStyle.CARD_PAD_DP);
        l.setPadding(pad, pad, pad, pad);
        look(l, Look.CARD);
        return l;
    }

    /** Something to tap with a word on it. One of several to pick from is shown by {@link #pick}. */
    static TextView button(Context c, String word, Runnable tap) {
        TextView t = Ui.text(c, word, CompanionStyle.BODY_SP, CompanionStyle.INK, CompanionStyle.BOLD);
        t.setMaxLines(1); // (setSingleLine would leave a centered word out of the preview's picture)
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(Ui.dp(c, CompanionStyle.TOUCH_DP));
        tappable(t, tap);
        look(t, Look.CARD);
        return t;
    }

    /** A {@link #button} that is the one picked, or no longer. */
    static void pick(TextView button, boolean picked) {
        mark(button, picked, Look.PICKED, Look.CARD);
    }

    static void tappable(View v, Runnable tap) {
        v.setOnClickListener(x -> tap.run());
        v.setFocusable(false); // (a View with a tap takes the focus by itself)
    }

    /** What can't be tapped now is paler, and takes no tap. */
    static void usable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1 : CompanionStyle.UNUSABLE_ALPHA);
    }

    /** A line of a list: what it is at the left, how it stands ({@code value}) at the right. */
    static LinearLayout row(Context c, String name, View value) {
        LinearLayout l = ends(c, label(c, name), value);
        l.setMinimumHeight(Ui.dp(c, CompanionStyle.ROW_DP));
        return l;
    }

    /** Two on one line, at its ends. */
    static LinearLayout ends(Context c, View left, View right) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        l.addView(right);
        return l;
    }

    /** A setting that is on or off, to tap anywhere on it. */
    static final class SwitchRow extends LinearLayout {
        private final String name;
        private final TextView state;
        private Boolean shown;

        SwitchRow(Context c, String name, Runnable tap) {
            super(c);
            this.name = name;
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(Ui.dp(c, CompanionStyle.TOUCH_DP));
            int pad = Ui.dp(c, CompanionStyle.CARD_PAD_DP);
            setPadding(pad, 0, pad, 0);
            tappable(this, tap);
            look(this, Look.CARD);
            addView(body(c, name), new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            state = body(c, "");
            state.setGravity(Gravity.CENTER);
            addView(state, new LayoutParams(Ui.dp(c, 60), Ui.dp(c, 36)));
            show(false);
        }

        void show(boolean on) {
            if (shown != null && shown == on) return;
            shown = on;
            Look as = on ? Look.LIT : Look.BARE;
            look(state, as);
            state.setTextColor(getContext().getColor(as.ink));
            state.setText(on ? "On" : "Off");
            setContentDescription(name + ": " + state.getText());
        }
    }

    // ---- the tabs

    /** A page's name in the row over the pages. */
    static TextView tab(Context c, String title, Runnable tap) {
        TextView t = button(c, title, tap);
        t.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_selected}, {}},
                new int[] {c.getColor(CompanionStyle.LIT), c.getColor(CompanionStyle.INK_QUIET)}));
        look(t, Look.NONE);
        return t;
    }

    /** The {@link #tab} of the page that is up, or not any more. */
    static void pickTab(TextView tab, boolean picked) {
        mark(tab, picked, Look.TAB, Look.NONE);
    }

    /** At the right end of the tabs, CompanionStyle.PIN_WIDTH_DP wide: holds the page that is up. */
    static TextView pin(Context c, Runnable tap) {
        TextView t = button(c, "Pin", tap);
        t.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_selected}, {}},
                new int[] {c.getColor(CompanionStyle.INK), c.getColor(CompanionStyle.INK_QUIET)}));
        look(t, Look.BARE);
        return t;
    }

    static void pickPin(TextView pin, boolean pinned) {
        mark(pin, pinned, Look.PICKED, Look.BARE);
        pin.setText(pinned ? "Pinned" : "Pin");
    }

    private static void mark(TextView t, boolean on, Look as, Look otherwise) {
        if (t.isSelected() == on) return;
        t.setSelected(on);
        look(t, on ? as : otherwise);
    }

    // ---- HP

    /** How much is left of something, as a bar: give it the width there is and CompanionStyle.HP_BAR_DP. */
    static final class Bar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float share;
        private int color = CompanionStyle.HP;

        Bar(Context c) {
            super(c);
        }

        /** @param share 0 to 1; {@code color} CompanionStyle's HP, HP_LOW or HP_DOWN */
        void show(float share, int color) {
            float now = share > 0 ? Math.min(1, share) : 0; // (what isn't a number is 0 too)
            if (now == this.share && color == this.color) return;
            this.share = now;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float round = getHeight() / 2f;
            paint.setColor(getContext().getColor(CompanionStyle.TRACK));
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), round, round, paint);
            if (share <= 0) return;
            paint.setColor(getContext().getColor(color));
            canvas.drawRoundRect(0, 0, Math.max(getHeight(), share * getWidth()), getHeight(), round, round, paint); // (what is left is seen, however little)
        }
    }

    // ---- the whole Companion

    /** Dims {@code whole}, the lit switches too, or wakes it. */
    static void dim(View whole, boolean on) {
        if (on == (whole.getForeground() != null)) return;
        whole.setForeground(on ? new ColorDrawable(CompanionStyle.DIM) : null);
    }
}
