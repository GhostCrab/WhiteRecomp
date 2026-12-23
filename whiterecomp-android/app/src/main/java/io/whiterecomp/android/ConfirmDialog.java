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
 * A question over the page that has to be answered before anything else: a button that does it, which has the focus, and one
 * that doesn't. A presses the focused one; B, Android's Back and a tap beside it leave everything as it is.
 */
final class ConfirmDialog {
    private ConfirmDialog() {}

    static Dialog show(Activity a, String question, String explanation, String yes, Runnable onYes) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = Ui.card(a);
        Ui.below(card, Ui.heading(a, question), 0);
        Ui.below(card, Ui.body(a, explanation), 8);
        LinearLayout buttons = new LinearLayout(a);
        buttons.setGravity(Gravity.END);
        View cancel = Ui.control(a, 0, "Cancel", Ui.Kind.TONAL, dialog::cancel);
        View confirm = Ui.control(a, 0, yes, Ui.Kind.TONAL, () -> {
            dialog.dismiss();
            onYes.run();
        });
        buttons.addView(cancel);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.leftMargin = Ui.dp(a, 10);
        buttons.addView(confirm, at);
        Ui.below(card, buttons, 18);
        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(true);
        // (a dialog is a window of its own: the Launcher's keys don't come through LauncherActivity here. A button that was
        // held as the question came up is let go here too: only one pressed here answers it)
        Set<Integer> pressedHere = new HashSet<>();
        dialog.setOnKeyListener((d, code, e) -> {
            if (code != KeyEvent.KEYCODE_BUTTON_A && code != KeyEvent.KEYCODE_BUTTON_B) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) pressedHere.add(code);
            if (e.getAction() == KeyEvent.ACTION_UP && pressedHere.remove(code) && !e.isCanceled()) {
                if (code == KeyEvent.KEYCODE_BUTTON_B) dialog.cancel();
                else if (cancel.isFocused()) cancel.performClick();
                else confirm.performClick();
            }
            return true;
        });
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); // (the card has its own edge)
        dialog.show();
        window.setLayout(Math.min(Ui.dp(a, 420), a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 40)), ViewGroup.LayoutParams.WRAP_CONTENT);
        confirm.requestFocus();
        return dialog;
    }
}
