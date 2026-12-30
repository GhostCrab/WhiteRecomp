// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.List;
import java.util.function.Supplier;

/**
 * The Launcher's building blocks, plain Views made in code, so that every page looks the same. Sizes, shapes and
 * spacing follow peanuts-native's launcher (its Ui.java, GPL-3.0-or-later); the colours are this App's own
 * (res/values/colors.xml).
 *
 * <p>Everything a Player can press comes from {@link #control}: it takes the controller's focus and draws the same
 * ring round itself while it has it.
 */
final class Ui {
    /** How a control stands out: PRIMARY white (the page's one big action), TONAL a soft fill, TAB filled once picked. */
    enum Kind { PRIMARY, TONAL, TAB }

    /** A page's widest column; a wider screen gets margins. */
    private static final int PAGE_WIDTH = 760;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    // ---- text

    static TextView text(Context c, CharSequence s, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(c.getColor(color));
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    static TextView title(Context c, CharSequence s) {
        TextView t = text(c, s, 24, R.color.text, 800);
        t.setSingleLine(true);
        t.setAccessibilityHeading(true);
        return t;
    }

    static TextView heading(Context c, CharSequence s) {
        TextView t = text(c, s, 18, R.color.text, 700);
        t.setAccessibilityHeading(true);
        return t;
    }

    /**
     * Makes up and down go from each of these controls to the next and back, in this order. Android's own search takes a sidebar's tab
     * beside them for nearer, where text stands between two controls (seen on the Nova, ticket 58). Above the first and below the last
     * there is nothing: up from there would end on a tab too, which the next A opens.
     */
    static void chain(List<View> controls) {
        for (View control : controls) {
            if (control.getId() == View.NO_ID) control.setId(View.generateViewId());
        }
        for (int i = 1; i < controls.size(); i++) {
            controls.get(i - 1).setNextFocusDownId(controls.get(i).getId());
            controls.get(i).setNextFocusUpId(controls.get(i - 1).getId());
        }
        if (controls.isEmpty()) return;
        View first = controls.get(0), last = controls.get(controls.size() - 1);
        first.setNextFocusUpId(first.getId());
        last.setNextFocusDownId(last.getId());
    }

    static TextView body(Context c, CharSequence s) {
        return text(c, s, 15, R.color.text_quiet, 400);
    }

    /** The heading over a group of rows. */
    static TextView section(Context c, CharSequence s) {
        TextView t = text(c, s, 13, R.color.ice, 700);
        t.setAccessibilityHeading(true);
        return t;
    }

    /** Something that didn't work. */
    static TextView warning(Context c, CharSequence s) {
        return text(c, s, 15, R.color.text, 700);
    }

    // ---- shapes

    static GradientDrawable round(int fill, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static Drawable icon(Context c, int drawable, int color) {
        Drawable d = c.getDrawable(drawable).mutate();
        d.setTint(c.getColor(color));
        return d;
    }

    /** A card: a vertical column on a rounded surface with a thin edge. */
    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        GradientDrawable g = round(c.getColor(R.color.card), dp(c, 20));
        g.setStroke(dp(c, 1), c.getColor(R.color.card_edge));
        l.setBackground(g);
        l.setPadding(dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 18));
        return l;
    }

    /** A part of a card that stands for itself, such as a graphics driver's or what is being done now: darker, with a thin edge. */
    static LinearLayout inset(Context c) {
        LinearLayout l = column(c);
        GradientDrawable ground = round(c.getColor(R.color.background), dp(c, 14));
        ground.setStroke(dp(c, 1), c.getColor(R.color.card_edge));
        l.setBackground(ground);
        l.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14));
        return l;
    }

    /** The focus ring: ice blue outside, dark inside, so that it shows on the white button and on the dark page alike. */
    static Drawable focusRing(Context c, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, ringShape(c, radiusDp));
        return states;
    }

    /** Draws the ring round a TONAL control for good: the Dock's focus is the core's, not Android's. */
    static void ring(View control) {
        control.setForeground(ringShape(control.getContext(), 14));
    }

    private static Drawable ringShape(Context c, int radiusDp) {
        GradientDrawable outer = round(Color.TRANSPARENT, dp(c, radiusDp));
        outer.setStroke(dp(c, 3), c.getColor(R.color.ice));
        GradientDrawable inner = round(Color.TRANSPARENT, dp(c, radiusDp - 3));
        inner.setStroke(dp(c, 3), c.getColor(R.color.background));
        LayerDrawable ring = new LayerDrawable(new Drawable[] {outer, inner});
        ring.setLayerInset(1, dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
        return ring;
    }

    // ---- controls

    /**
     * Something to press: an optional icon and a label, centered. Its label is its content description too, which is
     * what a screen reader says and what device-checks/home-check.sh finds the focus by.
     *
     * @param onPress null for something that is only read ({@link #fact})
     */
    static LinearLayout control(Context c, int icon, String label, Kind kind, Runnable onPress) {
        boolean big = kind == Kind.PRIMARY;
        int radius = big ? 16 : 14;
        LinearLayout l = new LinearLayout(c) {
            @Override
            public CharSequence getAccessibilityClassName() {
                return onPress == null ? super.getAccessibilityClassName() : Button.class.getName();
            }
        };
        l.setGravity(Gravity.CENTER);
        l.setMinimumHeight(dp(c, big ? 60 : 48));
        l.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        int ink = big ? R.color.on_white : R.color.text;
        if (icon != 0) {
            ImageView i = new ImageView(c);
            i.setImageDrawable(icon(c, icon, ink));
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22));
            at.rightMargin = dp(c, 10);
            l.addView(i, at);
        }
        TextView t = text(c, label, big ? 18 : 15, ink, big ? 700 : 600);
        t.setSingleLine(true);
        l.addView(t);

        Drawable shape;
        if (kind == Kind.TAB) {
            StateListDrawable picked = new StateListDrawable();
            picked.addState(new int[] {android.R.attr.state_selected}, round(c.getColor(R.color.tint), dp(c, radius)));
            picked.addState(new int[0], round(Color.TRANSPARENT, dp(c, radius)));
            shape = picked;
            t.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_selected}, {}},
                    new int[] {c.getColor(R.color.ice), c.getColor(R.color.text_quiet)}));
        } else {
            shape = round(big ? Color.WHITE : c.getColor(R.color.tint), dp(c, radius));
        }
        // (a ripple only while pressed: it would tint a focused control too, and the ring shows that)
        ColorStateList ripple = new ColorStateList(new int[][] {{android.R.attr.state_pressed}, {}},
                new int[] {c.getColor(R.color.ice_deep), Color.TRANSPARENT});
        l.setBackground(new RippleDrawable(ripple, shape, round(Color.BLACK, dp(c, radius))));
        l.setForeground(focusRing(c, radius));
        l.setDefaultFocusHighlightEnabled(false); // (Android's own grey one, under the ring)
        l.setContentDescription(label);
        l.setFocusable(true);
        if (onPress != null) l.setOnClickListener(v -> onPress.run());
        return l;
    }

    /**
     * A setting to press: its name and a line about it at the left, its value at the right. Its content description is
     * "name: value".
     */
    static LinearLayout row(Context c, String label, String note, String value, Runnable onPress) {
        LinearLayout l = control(c, 0, label, Kind.TONAL, onPress);
        l.removeAllViews();
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        LinearLayout words = column(c);
        words.addView(text(c, label, 15, R.color.text, 600));
        if (!note.isEmpty()) words.addView(text(c, note, 13, R.color.text_quiet, 400));
        l.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView v = text(c, value, 15, R.color.ice, 600);
        v.setGravity(Gravity.END);
        v.setMaxWidth(dp(c, 170));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.leftMargin = dp(c, 14);
        l.addView(v, at);
        l.setContentDescription(label + ": " + value);
        return l;
    }

    /**
     * Marks a {@link #row} by where a press leads: an arrow for a page of its own, another one for the browser. Without either, a press
     * changes the value in place.
     */
    static LinearLayout leads(LinearLayout row, int icon) {
        Context c = row.getContext();
        ImageView mark = new ImageView(c);
        mark.setImageDrawable(icon(c, icon, R.color.text_quiet));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20));
        at.leftMargin = dp(c, 6);
        at.rightMargin = -dp(c, 6); // (into the row's own air, which would cut it off otherwise)
        row.setClipToPadding(false);
        row.addView(mark, at);
        return row;
    }

    /** A {@link #row}'s value without the ice blue: nothing of it is in the game now. */
    static LinearLayout quiet(LinearLayout row) {
        ((TextView) row.getChildAt(1)).setTextColor(row.getContext().getColor(R.color.text_quiet));
        return row;
    }

    /** One of several to pick from, with a line about it; the picked one is filled. */
    static LinearLayout choice(Context c, String label, String note, boolean picked, Runnable onPick) {
        LinearLayout l = control(c, 0, label, Kind.TAB, onPick);
        TextView name = (TextView) l.getChildAt(0);
        name.setTextColor(c.getColor(picked ? R.color.ice : R.color.text));
        l.removeAllViews();
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        below(l, name, 0);
        if (!note.isEmpty()) below(l, text(c, note, 13, R.color.text_quiet, 400), 0);
        l.setSelected(picked);
        return l;
    }

    /**
     * Something to read that looks like a {@link #row} and takes the controller's focus, so that the D-pad reaches it and scrolls
     * there; there is nothing to press.
     */
    static LinearLayout fact(Context c, String label, String note) {
        LinearLayout l = row(c, label, note, "", null);
        l.setContentDescription(label + ": " + note);
        return l;
    }

    /**
     * A setting for a narrow drawer: its name and value on one line, the note about it across the whole width below.
     *
     * @param mark something about it that must not be missed, below the note; empty for none
     */
    static LinearLayout narrowRow(Context c, String label, String note, String mark, String value, Runnable onPress) {
        LinearLayout l = row(c, label, note, value, onPress);
        View v = l.getChildAt(1);
        l.removeAllViews();
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
        LinearLayout line = new LinearLayout(c);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(text(c, label, 15, R.color.text, 600), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ((TextView) v).setMaxWidth(dp(c, 130));
        line.addView(v);
        below(l, line, 0);
        below(l, text(c, note, 13, R.color.text_quiet, 400), 1);
        if (!mark.isEmpty()) below(l, text(c, mark, 13, R.color.ice, 600), 1);
        return l;
    }

    /** The height of {@link #log}, in dp. */
    static final int LOG_HEIGHT = 120;

    /**
     * Lines of a log to read, in a box of their own that opens at the last ones. It takes the controller's focus, and the
     * D-pad scrolls it then.
     */
    static View log(Context c, String lines) {
        return log(c, lines, "The game's log");
    }

    /** @param name what a screen reader calls it */
    static ScrollView log(Context c, String lines, String name) {
        TextView t = text(c, lines, 11, R.color.text_quiet, 400);
        t.setTypeface(Typeface.MONOSPACE);
        ScrollView box = new ScrollView(c);
        box.addView(t);
        int pad = dp(c, 12);
        box.setPadding(pad, pad, pad, pad);
        // (the ring is part of the background: Android scrolls a foreground away with the text)
        box.setBackground(new LayerDrawable(new Drawable[] {round(c.getColor(R.color.background), dp(c, 14)), focusRing(c, 14)}));
        box.setDefaultFocusHighlightEnabled(false);
        box.setContentDescription(name);
        box.setFocusable(true);
        box.setNestedScrollingEnabled(true); // (or a swipe on it would scroll the page round it)
        box.setScrollbarFadingEnabled(false);
        box.post(() -> box.scrollTo(0, t.getHeight()));
        return box;
    }

    /**
     * Keeps {@code text} up to date while it is on the screen, twice a second.
     *
     * @param line what it says now; null when there is nothing more to follow, and {@code ended} is called
     */
    static void keepUpToDate(TextView text, Supplier<String> line, Runnable ended) {
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable look = new Runnable() {
            @Override
            public void run() {
                String now = line.get();
                if (now == null) {
                    ended.run();
                    return;
                }
                // (only a new text: Android takes the same one for a change of the screen too, and what reads screens waits for a still one)
                if (!now.contentEquals(text.getText())) text.setText(now);
                handler.postDelayed(this, 500);
            }
        };
        text.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                handler.post(look);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                handler.removeCallbacksAndMessages(null);
            }
        });
        if (text.isAttachedToWindow()) handler.post(look); // (a tab picked on a page that is on the screen already)
    }

    // ---- something to type

    /** @param autofill what Android's password manager may fill in; null for nothing */
    static EditText field(Activity activity, String label, int type, String autofill) {
        EditText field = new EditText(activity);
        field.setHint(label);
        field.setSingleLine(true);
        field.setInputType(type);
        field.setTextSize(16);
        field.setTextColor(activity.getColor(R.color.text));
        field.setHintTextColor(activity.getColor(R.color.text_quiet));
        field.setBackground(round(activity.getColor(R.color.background), dp(activity, 14)));
        field.setForeground(focusRing(activity, 14));
        field.setDefaultFocusHighlightEnabled(false);
        field.setPadding(dp(activity, 16), 0, dp(activity, 16), 0);
        field.setMinHeight(dp(activity, 52));
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (autofill != null) field.setAutofillHints(autofill);
        else field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return field;
    }

    /** Done on the keyboard, or Enter, does {@code go}. */
    static void whenDone(EditText field, Runnable go) {
        field.setOnEditorActionListener((v, action, e) -> {
            boolean enter = e != null && e.getAction() == KeyEvent.ACTION_DOWN; // (a keyboard with keys)
            if (action != EditorInfo.IME_ACTION_DONE && !enter) return false;
            go.run();
            return true;
        });
    }

    /** Puts the keyboard away. Whether it was there; before Android 11 nobody can tell, and its own Back key closes it. */
    static boolean hideKeyboard(Activity activity) {
        return hideKeyboard(activity.getWindow());
    }

    /** @param window the page's, or a dialog's own */
    static boolean hideKeyboard(Window window) {
        View decor = window.getDecorView();
        WindowInsets insets = decor.getRootWindowInsets();
        boolean shown = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && insets != null && insets.isVisible(WindowInsets.Type.ime());
        InputMethodManager keyboard = (InputMethodManager) window.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(decor.getWindowToken(), 0);
        return shown;
    }

    // ---- layout

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** Adds {@code v} below what {@code column} holds, as wide as it, {@code gapDp} apart. */
    static <V extends View> V below(LinearLayout column, V v, int gapDp) {
        LinearLayout.LayoutParams at = fill();
        at.topMargin = column.getChildCount() == 0 ? 0 : dp(column.getContext(), gapDp);
        column.addView(v, at);
        return v;
    }

    /** A page's header: its title, with room for controls before and after it. */
    static LinearLayout header(Context c, String title) {
        LinearLayout h = new LinearLayout(c);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setMinimumHeight(dp(c, 56));
        h.addView(title(c, title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return h;
    }

    /** The header of a page that B leaves, with a Back control for touch. */
    static LinearLayout headerWithBack(Context c, String title, Runnable onBack) {
        LinearLayout h = header(c, title);
        LinearLayout back = control(c, R.drawable.ic_back, "Back", Kind.TONAL, onBack);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.rightMargin = dp(c, 14);
        h.addView(back, 0, at);
        return h;
    }

    /**
     * {@code column} as a whole page: scrolling when it doesn't fit, centered at a readable width, clear of the system
     * bars, a camera cutout and the keyboard.
     */
    static View page(Activity a, LinearLayout column) {
        ScrollView scroll = new ScrollView(a) {
            /** Android takes the whole height for visible, and left a focused row half under the bars at the page's lower edge. */
            @Override
            protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
                int now = getScrollY(), height = getHeight();
                int over = rect.top - getPaddingTop() - now, under = rect.bottom + getPaddingBottom() - now - height;
                int delta = over < 0 ? over : Math.min(over, Math.max(0, under)); // (of one that is too high, the upper part)
                int most = getChildAt(0).getHeight() + getPaddingTop() + getPaddingBottom() - height;
                return Math.max(0, Math.min(most, now + delta)) - now;
            }
        };
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setFocusable(false); // (its controls take the focus, never the page itself)
        scroll.addView(column);
        pad(a, scroll, 0, 0, 0, 0);
        // (before Android 11 the window keeps its content clear of the bars by itself)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            a.getWindow().setDecorFitsSystemWindows(false);
            // (what is scrolled away goes under the edge of the bars, not behind their icons)
            Rect clear = new Rect();
            scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.setClipBounds(new Rect(0, clear.top, r - l, b - t - clear.bottom)));
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                clear.set(i.left, i.top, i.right, i.bottom);
                pad(a, v, i.left, i.top, i.right, i.bottom);
                v.requestLayout();
                return insets;
            });
        }
        return scroll;
    }

    private static void pad(Activity a, View page, int left, int top, int right, int bottom) {
        int side = side(a, left, right);
        page.setPadding(left + side, top + dp(a, 8), right + side, bottom + dp(a, 20));
    }

    /** What a page leaves free at each side, between those insets. */
    static int side(Context c, int left, int right) {
        int free = c.getResources().getDisplayMetrics().widthPixels - left - right - dp(c, PAGE_WIDTH);
        return Math.max(dp(c, 20), free / 2);
    }
}
