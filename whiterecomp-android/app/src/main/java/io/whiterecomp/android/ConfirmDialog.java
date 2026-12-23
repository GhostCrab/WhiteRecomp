// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import java.util.HashSet;
import java.util.Set;

/**
 * A question over the page that has to be answered before anything else: a button that does it, which has the focus, one
 * that doesn't and, where there is another way to do it, one for that. A presses the focused one; B, Android's Back and a tap beside it leave everything as it is.
 * A question that comes up by itself has the focus on the button that doesn't.
 */
final class ConfirmDialog {
    private ConfirmDialog() {}

    static Dialog show(Activity a, String question, String explanation, String yes, Runnable onYes) {
        return show(a, question, explanation, yes, onYes, null, null);
    }

    /** @param other the other way to do it; null for none */
    static Dialog show(Activity a, String question, String explanation, String yes, Runnable onYes, String other, Runnable onOther) {
        return show(a, question, explanation, yes, onYes, other, onOther, "Cancel", true);
    }

    /** One that no press of the Player's brought up: A, on its way to something else, must not say yes. */
    static Dialog showUnasked(Activity a, String question, String explanation, String yes, String no, Runnable onYes) {
        return show(a, question, explanation, yes, onYes, null, null, no, false);
    }

    private static Dialog show(Activity a, String question, String explanation, String yes, Runnable onYes, String other, Runnable onOther, String no, boolean yesFirst) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = Ui.card(a);
        Ui.below(card, Ui.heading(a, question), 0);
        Ui.below(card, Ui.body(a, explanation), 8);
        LinearLayout buttons = new LinearLayout(a);
        buttons.setGravity(Gravity.END);
        View cancel = Ui.control(a, 0, no, Ui.Kind.TONAL, dialog::cancel);
        View confirm = Ui.control(a, 0, yes, Ui.Kind.TONAL, () -> {
            dialog.dismiss();
            onYes.run();
        });
        buttons.addView(cancel);
        View otherWay = other == null ? null : Ui.control(a, 0, other, Ui.Kind.TONAL, () -> {
            dialog.dismiss();
            onOther.run();
        });
        if (otherWay != null) buttons.addView(otherWay, gapBefore(a));
        buttons.addView(confirm, gapBefore(a));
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
                if (code == KeyEvent.KEYCODE_BUTTON_B) dialog.cancel();
                else if (cancel.isFocused()) cancel.performClick();
                else if (otherWay != null && otherWay.isFocused()) otherWay.performClick();
                else confirm.performClick();
            }
            return true;
        });
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); // (the card has its own edge)
        dialog.show();
        window.setLayout(Math.min(Ui.dp(a, 420), a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 40)), ViewGroup.LayoutParams.WRAP_CONTENT);
        (yesFirst ? confirm : cancel).requestFocus();
        return dialog;
    }

    private static LinearLayout.LayoutParams gapBefore(Activity a) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.leftMargin = Ui.dp(a, 10);
        return at;
    }
}
