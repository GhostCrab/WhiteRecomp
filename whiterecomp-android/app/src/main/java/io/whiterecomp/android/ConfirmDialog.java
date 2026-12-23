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
        return show(a, question, explanation, null, null, choices, "Cancel", false, false);
    }

    /** One that no press of the Player's brought up: A, on its way to something else, must not say yes. */
    static Dialog showUnasked(Activity a, String question, String explanation, String yes, String no, Runnable onYes) {
        return show(a, question, explanation, null, null, List.of(new Choice(yes, onYes)), no, true, false);
    }

    /**
     * For a question where no answer is the usual one. It has no Cancel: the first choice, which has the focus, is the one that changes
     * nothing.
     *
     * @param about what is chosen from, below the explanation
     * @param stacked the choices one below the other, for a narrow screen
     */
    static Dialog choose(Activity a, String question, String explanation, View about, List<Choice> choices, boolean stacked) {
        return show(a, question, explanation, about, null, choices, null, true, stacked);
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
        show(a, question, explanation, field, field, List.of(new Choice(label, () -> onText.accept(field.getText().toString()))), "Cancel", false, false);
    }

    /**
     * @param about what stands above the buttons; null for nothing
     * @param field the same, when it is to be typed in; null when it isn't
     * @param no the button that leaves everything as it is, before the choices; null when one of them does
     * @param firstHasFocus the first button, not the last
     * @param stacked the buttons one below the other
     */
    private static Dialog show(Activity a, String question, String explanation, View about, EditText field, List<Choice> choices, String no, boolean firstHasFocus,
            boolean stacked) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = Ui.card(a);
        Ui.below(card, Ui.heading(a, question), 0);
        Ui.below(card, Ui.body(a, explanation), 8);
        if (about != null) Ui.below(card, about, 12);
        LinearLayout buttons = new LinearLayout(a);
        buttons.setGravity(Gravity.END);
        if (stacked) buttons.setOrientation(LinearLayout.VERTICAL);
        if (no != null) buttons.addView(Ui.control(a, 0, no, Ui.Kind.TONAL, dialog::cancel));
        for (Choice choice : choices) {
            View button = Ui.control(a, 0, choice.label(), Ui.Kind.TONAL, () -> {
                dialog.dismiss();
                choice.onPress().run();
            });
            if (stacked) Ui.below(buttons, button, 8);
            else buttons.addView(button, gapBefore(a, buttons.getChildCount() == 0));
        }
        View confirm = buttons.getChildAt(buttons.getChildCount() - 1);
        View first = firstHasFocus ? buttons.getChildAt(0) : confirm; // (also what A presses after a touch, when nothing has the focus)
        Ui.below(card, buttons, 18);
        dialog.setContentView(card);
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
        window.setLayout(Math.min(Ui.dp(a, no == null ? (choices.size() > 3 ? 700 : 620) : choices.size() > 3 ? 600 : choices.size() > 2 ? 480 : 420), a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 40)), ViewGroup.LayoutParams.WRAP_CONTENT);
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

    private static LinearLayout.LayoutParams gapBefore(Activity a, boolean first) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.leftMargin = first ? 0 : Ui.dp(a, 10);
        return at;
    }
}
