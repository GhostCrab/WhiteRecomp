// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.util.Log;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.ButtonMap;
import io.whiterecomp.android.core.ButtonPress;
import io.whiterecomp.android.core.OptionsTable;
import java.io.IOException;

/**
 * The Buttons page, opened from the Options tab (OptionsPane) into the same pane, over the core's ButtonMap: every
 * operation with its button. Pressing one asks "Press a button", and the next button pressed is given to it. Every button
 * can be given, those the Launcher itself uses too, so while it asks, all of them come here first (takesKey, takesMotion),
 * and it is left by touch, by Android's Back, or by waiting.
 *
 * In the list, X on an operation that has a button clears it, and so does a long press on the screen, once the Player has
 * said yes (ConfirmDialog). B goes back, as on every page.
 *
 * Which press counts, and what becomes of buttons still held, is the core's ButtonPress.
 */
final class ButtonsPane {
    /** How long it waits for a button. */
    private static final int WAIT_SECONDS = 10;

    private final Activity activity;
    private final ButtonMap map = new ButtonMap();
    private final OptionsTable.ConfigFile file;
    private final LinearLayout pane;
    private final PaneScroll scroll;
    private ButtonMap.Row asking; // (the operation waiting for a button; null: the list is shown)
    private final ButtonPress press = new ButtonPress();
    private boolean clearPressed; // (X went down on the list: a release alone, of one held under a question, clears nothing)
    private int listScroll; // (how far down the list was when an operation was pressed)
    private Dialog question; // (the last one asked over the page)
    private String problem = ""; // (why the last change wasn't made: shown over its operation)

    /** @param pane empty, or with something to replace; the page stays in it until its owner puts something else there */
    ButtonsPane(Activity activity, OptionsTable.ConfigFile file, LinearLayout pane) {
        this.activity = activity;
        this.file = file;
        this.pane = pane;
        scroll = new PaneScroll(pane);
        pane.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {}

            @Override
            public void onViewDetachedFromWindow(View v) { // (a rotation: the question would outlive its page)
                if (question != null) question.dismiss();
            }
        });
        showList(null);
        scroll.to(0);
    }

    /** B or Android's Back: true when there was something to go back from here. */
    boolean back() {
        if (asking == null) return false;
        stopAsking("");
        return true;
    }

    /** @param focus the operation whose row gets the controller's focus; null: the first */
    private void showList(ButtonMap.Operation focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, "Buttons"), 0);
        try {
            Ui.below(pane, Ui.body(activity, "What each button does in the game. Pick a line, then press the button for it. "
                    + "X or a long press clears a line. The game's own hints go on showing the usual buttons."), 6);
            if (!problem.isEmpty() && focus == null) Ui.below(pane, Ui.warning(activity, problem), 8);
            ButtonMap.Group group = null;
            boolean anyChanged = false;
            for (ButtonMap.Row row : map.read(file)) {
                ButtonMap.Operation operation = row.operation();
                if (operation.group() != group) {
                    group = operation.group();
                    Ui.below(pane, Ui.section(activity, group.label), 18);
                }
                boolean first = focus == null && pane.findFocus() == null;
                if (!problem.isEmpty() && operation.equals(focus)) Ui.below(pane, Ui.warning(activity, problem), 8);
                View control = Ui.row(activity, operation.label(), row.note(), row.value(), () -> ask(row));
                control.setTag(row);
                control.setOnLongClickListener(v -> clear(row));
                Ui.below(pane, row.changed() && operation.usual() != null ? withReset(control, operation) : control, 8);
                if (first || operation.equals(focus)) control.requestFocus();
                anyChanged |= row.changed();
            }
            if (anyChanged) Ui.below(pane, Ui.control(activity, 0, "All back to the usual buttons", Ui.Kind.TONAL, this::askToResetAll), 18);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the buttons can't be read", e);
            Ui.below(pane, Ui.body(activity, "The buttons can't be read now: this device's storage can't be reached."), 6);
        }
    }

    /** The row with a control beside it that takes the operation back to its usual button. */
    private View withReset(View row, ButtonMap.Operation operation) {
        LinearLayout line = new LinearLayout(activity);
        line.addView(row, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        View reset = Ui.control(activity, 0, "Reset", Ui.Kind.TONAL, () -> change(operation, () -> map.reset(file, operation)));
        reset.setContentDescription("Reset " + operation.label());
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        at.leftMargin = Ui.dp(activity, 8);
        line.addView(reset, at);
        return line;
    }

    // ---- clearing

    /** @return false when there is nothing to clear */
    private boolean clear(ButtonMap.Row row) {
        if (row.button() == null) return false;
        ButtonMap.Operation operation = row.operation();
        if (!row.clearable()) {
            change(operation, () -> map.clear(file, operation)); // (which says why not)
            return true;
        }
        question = ConfirmDialog.show(activity, "Clear " + operation.label() + "?", "It is on " + row.value() + " now, and will have no button.",
                "Clear", () -> change(operation, () -> map.clear(file, operation)));
        return true;
    }

    /** X on an operation in the list, which it clears; true also when there is nothing to clear, or Android would make a press of it. */
    private boolean clears(KeyEvent e) {
        View focused = pane.findFocus();
        if (e.getKeyCode() != KeyEvent.KEYCODE_BUTTON_X || focused == null || !(focused.getTag() instanceof ButtonMap.Row)) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            clearPressed = true;
        } else if (clearPressed) {
            clearPressed = false;
            if (!e.isCanceled()) clear((ButtonMap.Row) focused.getTag());
        }
        return true;
    }

    // ---- asking for a button

    private void ask(ButtonMap.Row row) {
        problem = "";
        listScroll = scroll.now();
        asking = row;
        press.start();
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, row.operation().label()), 0);
        LinearLayout box = Ui.column(activity);
        box.setGravity(Gravity.CENTER);
        box.setMinimumHeight(Ui.dp(activity, 160));
        TextView press = Ui.title(activity, "Press a button");
        press.setGravity(Gravity.CENTER);
        TextView wait = Ui.body(activity, "");
        wait.setGravity(Gravity.CENTER);
        Ui.below(box, press, 0);
        Ui.below(box, wait, 8);
        // (it has the focus while it asks, unseen: a ring on Cancel would say that A presses that)
        box.setFocusable(true);
        box.setDefaultFocusHighlightEnabled(false);
        Ui.below(pane, box, 12);
        View cancel = Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, this::back);
        cancel.setFocusable(false);
        Ui.below(pane, cancel, 12);
        scroll.to(0);
        box.requestFocus();
        countDown(row, wait, WAIT_SECONDS);
    }

    private void countDown(ButtonMap.Row row, TextView wait, int seconds) {
        if (asking != row || !wait.isAttachedToWindow() && seconds < WAIT_SECONDS) return; // (answered, or the page is gone)
        if (seconds == 0) {
            stopAsking("");
            return;
        }
        String now = row.button() == null ? "It has no button now." : "It is on " + row.value() + " now.";
        wait.setText(now + " Stays as it is in " + seconds + (seconds == 1 ? " second." : " seconds."));
        wait.postDelayed(() -> countDown(row, wait, seconds - 1), 1000);
    }

    private void stopAsking(String why) {
        ButtonMap.Operation from = asking.operation();
        asking = null;
        press.stop();
        problem = why;
        showList(from);
        scroll.to(listScroll);
    }

    /** While it asks, every key but Android's own, and after it what is still held (ButtonPress). In the list, the X that clears. */
    boolean takesKey(KeyEvent e) {
        ButtonPress.Result result = press.key(new ButtonPress.Key(e.getKeyCode(), e.getScanCode(),
                e.isFromSource(InputDevice.SOURCE_GAMEPAD) || e.isFromSource(InputDevice.SOURCE_JOYSTICK),
                e.getAction() == KeyEvent.ACTION_DOWN, e.getRepeatCount() > 0, e.isCanceled()));
        if (result.chosen() != null) give(result.chosen());
        return result.taken() || asking == null && clears(e);
    }

    /** The triggers and the D-pad of a controller that reports them as axes; the sticks are nobody's button. */
    boolean takesMotion(MotionEvent e) {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false;
        // (the triggers as the Runtime reads them: some controllers have them as BRAKE and GAS)
        ButtonPress.Result result = press.axes(e.getAxisValue(MotionEvent.AXIS_HAT_X), e.getAxisValue(MotionEvent.AXIS_HAT_Y),
                Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)),
                Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)));
        if (result.chosen() != null) give(result.chosen());
        return result.taken();
    }

    private void give(ButtonMap.Button button) {
        ButtonMap.Operation operation = asking.operation();
        stopAsking(problemOf(() -> map.give(file, operation, button)));
    }

    // ---- changes

    private interface Change {
        ButtonMap.Answer make() throws IOException;
    }

    /** What to tell the Player; empty when it is done. */
    private String problemOf(Change change) {
        try {
            switch (change.make()) {
                case GAME_RUNS: return "Not changed: the game is running. Close it first.";
                case ACCEPT_NEEDS_ONE: return "Not changed: Accept always needs a button. You can give it another one.";
                default: return "";
            }
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the buttons can't be written", e);
            return "Not changed: the buttons can't be saved now. Is the device's storage full?";
        }
    }

    private void change(ButtonMap.Operation focus, Change change) {
        problem = problemOf(change);
        int at = scroll.now();
        showList(focus);
        scroll.to(at);
    }

    private void askToResetAll() {
        question = ConfirmDialog.show(activity, "All back to the usual buttons?", "Turbo, the boosters' switches and Metrics on screen will have no button.",
                "Put back", this::resetAll);
    }

    private void resetAll() {
        change(null, () -> map.resetAll(file));
        if (problem.isEmpty()) scroll.to(0);
    }
}
