// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A question over the page that has to be answered before anything else: a button that does it, which has the focus, one
 * that doesn't and, where there are other ways to do it, one for each; or something to type, or to choose from. A presses the focused one;
 * B, Android's Back and a tap beside it leave everything as it is, once the keyboard is away. In a question that comes up by itself,
 * or that has no usual answer, the button that changes nothing has the focus.
 */
final class ConfirmDialog {
    private ConfirmDialog() {}

    /** A button, and what it does once the question is gone. */
    record Choice(String label, Runnable onPress) {}

    static Dialog show(Activity a, String question, String explanation, String yes, Runnable onYes) {
        return show(a, question, explanation, List.of(new Choice(yes, onYes)));
    }

    /** @param other the other way to do it; null for none */
    static Dialog show(Activity a, String question, String explanation, String yes, Runnable onYes, String other, Runnable onOther) {
        Choice does = new Choice(yes, onYes);
        return show(a, question, explanation, other == null ? List.of(does) : List.of(new Choice(other, onOther), does));
    }

    /** @param choices from left to right, beside Cancel; the last one has the focus */
    static Dialog show(Activity a, String question, String explanation, List<Choice> choices) {
        return show(a, question, explanation, null, null, choices, "Cancel", false);
    }

    /** Something to know, and nothing to decide. */
    static Dialog tell(Activity a, String what, String explanation) {
        return show(a, what, explanation, null, null, List.of(), "OK", false);
    }

    /**
     * What a press waits for. Its one button, Cancel, ends the waiting, as B does.
     *
     * @param about how far it is
     */
    static Dialog waitFor(Activity a, String what, String explanation, View about) {
        return show(a, what, explanation, about, null, List.of(), "Cancel", false);
    }

    /** One that no press of the Player's brought up: A, on its way to something else, must not say yes. */
    static Dialog showUnasked(Activity a, String question, String explanation, String yes, String no, Runnable onYes) {
        return showUnasked(a, question, explanation, no, List.of(new Choice(yes, onYes)));
    }

    /** The same with more than one way to say yes, beside {@code no}, which has the focus. */
    static Dialog showUnasked(Activity a, String question, String explanation, String no, List<Choice> choices) {
        return show(a, question, explanation, null, null, choices, no, true);
    }

    /**
     * For a question where no answer is the usual one. It has no Cancel: the first choice, which has the focus, is the one that changes
     * nothing.
     *
     * @param about what is chosen from, below the explanation
     */
    static Dialog choose(Activity a, String question, String explanation, View about, List<Choice> choices) {
        return show(a, question, explanation, about, null, choices, null, true);
    }

    /**
     * Asks for a line of text, with the keyboard open.
     *
     * @param label what the field and the button that takes it are called
     * @param text what is in it at first
     */
    static void ask(Activity a, String question, String explanation, String label, String text, int longest, Consumer<String> onText) {
        EditText field = Ui.field(a, label, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, null);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(longest)});
        field.setText(text);
        field.setSelection(field.length());
        show(a, question, explanation, field, field, List.of(new Choice(label, () -> onText.accept(field.getText().toString()))), "Cancel", false);
    }

    /**
     * @param about what stands above the buttons; null for nothing
     * @param field the same, when it is to be typed in; null when it isn't
     * @param no the button that leaves everything as it is, before the choices; null when one of them does
     * @param firstHasFocus the first button, not the last
     */
    private static Dialog show(Activity a, String question, String explanation, View about, EditText field, List<Choice> choices, String no, boolean firstHasFocus) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = Ui.card(a);
        Ui.below(card, Ui.heading(a, question), 0);
        Ui.below(card, Ui.body(a, explanation), 8);
        if (about != null) Ui.below(card, about, 12);
        int width = Math.min(Ui.dp(a, no == null ? (choices.size() > 3 ? 700 : 620) : choices.size() > 3 ? 600 : choices.size() > 2 ? 480 : 420),
                a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 40));
        List<View> buttons = new ArrayList<>();
        if (no != null) buttons.add(Ui.control(a, 0, no, Ui.Kind.TONAL, dialog::cancel));
        for (Choice choice : choices) {
            View button = Ui.control(a, 0, choice.label(), Ui.Kind.TONAL, () -> {
                dialog.dismiss();
                choice.onPress().run();
            });
            buttons.add(button);
        }
        View confirm = buttons.get(buttons.size() - 1);
        View first = firstHasFocus ? buttons.get(0) : confirm; // (also what A presses after a touch, when nothing has the focus)
        Ui.below(card, rows(a, buttons, width - card.getPaddingLeft() - card.getPaddingRight()), 18);
        // (a low screen may not hold all of it: what has the focus is scrolled to)
        ScrollView scroll = new ScrollView(a);
        scroll.setFocusable(false);
        scroll.addView(card);
        dialog.setContentView(scroll);
        dialog.setCanceledOnTouchOutside(true);
        // (a dialog is a window of its own: the Launcher's keys don't come through LauncherActivity here. A button that was
        // held as the question came up is let go here too: only one pressed here answers it)
        Set<Integer> pressedHere = new HashSet<>();
        dialog.setOnKeyListener((d, code, e) -> {
            // (Android makes a press of an X or Y that nobody takes, of whatever has the focus)
            if (code == KeyEvent.KEYCODE_BUTTON_X || code == KeyEvent.KEYCODE_BUTTON_Y) return true;
            if (code != KeyEvent.KEYCODE_BUTTON_A && code != KeyEvent.KEYCODE_BUTTON_B) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) pressedHere.add(code);
            if (e.getAction() == KeyEvent.ACTION_UP && pressedHere.remove(code) && !e.isCanceled()) {
                View focused = dialog.getCurrentFocus();
                if (code == KeyEvent.KEYCODE_BUTTON_A && focused != null && focused == field) openKeyboard(field);
                else if (code == KeyEvent.KEYCODE_BUTTON_A) (focused == null ? first : focused).performClick();
                else if (field == null || !Ui.hideKeyboard(dialog.getWindow())) dialog.cancel();
            }
            return true;
        });
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); // (the card has its own edge)
        if (field != null) window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
        window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (field != null) Ui.whenDone(field, confirm::performClick);
        if (field != null) field.requestFocus();
        // (a new window takes Android's word for whether the screen was touched last, which can be yes after the controller's buttons too:
        // docs/android-constraints.md. Nothing would show what A presses then. The page knows better; before the window is there, it's ignored)
        else first.post(() -> {
            if (a.getWindow().getDecorView().isInTouchMode()) first.requestFocus();
            else first.requestFocusFromTouch();
        });
        return dialog;
    }

    private static void openKeyboard(EditText field) {
        ((InputMethodManager) field.getContext().getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, 0);
    }

    /** The buttons at the right of one row where they fit; else as wide as the question, in pairs or one below the other. */
    private static View rows(Activity a, List<View> buttons, int width) {
        int gap = Ui.dp(a, 10);
        int all = -gap;
        int widest = 0;
        for (View b : buttons) {
            b.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            all += b.getMeasuredWidth() + gap;
            widest = Math.max(widest, b.getMeasuredWidth());
        }
        boolean oneRow = all <= width;
        int inRow = oneRow ? buttons.size() : 2 * widest + gap <= width ? 2 : 1;
        LinearLayout rows = Ui.column(a);
        for (int i = 0; i < buttons.size(); i += inRow) {
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.END);
            for (View b : buttons.subList(i, Math.min(i + inRow, buttons.size()))) {
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(oneRow ? ViewGroup.LayoutParams.WRAP_CONTENT : 0, ViewGroup.LayoutParams.WRAP_CONTENT, oneRow ? 0 : 1);
                at.leftMargin = row.getChildCount() == 0 ? 0 : gap;
                row.addView(b, at);
            }
            Ui.below(rows, row, 8);
        }
        return rows;
    }
}
