// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Option;
import io.whiterecomp.android.core.OptionsTable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Settings' Options tab, over the core's OptionsTable: the first options, the rest behind Advanced, and a list of values
 * to pick from. One of these three is shown at a time, or the Buttons page (ButtonsPane), and B goes back through them. An
 * option with two values only changes over when it is pressed.
 *
 * Every time a list of options is shown it is read from ff13.cfg again, so what the game's own menu changed is there. A
 * choice is written at once, and never while the game runs (OptionsTable.choose).
 */
final class OptionsPane implements TabbedPage.Content {
    private static final String BUTTONS = "Buttons";

    private final Activity activity;
    private final OptionsTable table;
    private final OptionsTable.ConfigFile file; // (null while the App's folder on shared storage can't be reached)
    private LinearLayout pane;
    private PaneScroll scroll;
    private ButtonsPane buttons; // (while the Buttons page is shown)
    private boolean advanced;
    private Option picking; // (the option whose values are shown; null: a list of options)
    private int listScroll; // (how far down the list of options was when something was opened from it)
    private String problem = ""; // (why the last choice wasn't written: shown over its option)

    OptionsPane(Activity activity, OptionsTable table, OptionsTable.ConfigFile file) {
        this.activity = activity;
        this.table = table;
        this.file = file;
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        scroll = new PaneScroll(pane);
        buttons = null;
        advanced = false;
        picking = null;
        problem = "";
        showOptions(null);
    }

    @Override
    public boolean back() {
        if (buttons != null) {
            if (buttons.back()) return true;
            buttons = null;
            showOptions(BUTTONS);
            scroll.to(listScroll);
            return true;
        }
        if (picking != null) {
            Option from = picking;
            picking = null;
            showOptions(from.label());
            scroll.to(listScroll);
            return true;
        }
        if (advanced) {
            advanced = false;
            showOptions("Advanced");
            return true;
        }
        return false;
    }

    @Override
    public boolean takesKey(KeyEvent e) {
        return buttons != null && buttons.takesKey(e);
    }

    @Override
    public boolean takesMotion(MotionEvent e) {
        return buttons != null && buttons.takesMotion(e);
    }

    /** @param focus the name of the row that gets the controller's focus; null: none does */
    private void showOptions(String focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, advanced ? "Advanced options" : "Options"), 0);
        Map<Option, Option.Value> values;
        try {
            if (file == null) throw new IOException("the App's folder on shared storage isn't there now");
            values = table.read(file);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the options can't be read", e);
            Ui.below(pane, Ui.body(activity, "The options can't be read now: this device's storage can't be reached."), 6);
            return;
        }
        Ui.below(pane, Ui.body(activity, "A change applies the next time the game starts."), 6);
        Option.Group group = null;
        for (Option option : table.options()) {
            if (option.advanced() != advanced) continue;
            if (option.group() != group) {
                group = option.group();
                Ui.below(pane, Ui.section(activity, group.label), 18);
            }
            if (!problem.isEmpty() && option.label().equals(focus)) Ui.below(pane, Ui.warning(activity, problem), 8);
            String note = option.needsRebuild() ? option.note() + " Takes a new Build." : option.note();
            View row = Ui.below(pane, Ui.row(activity, option.label(), note, values.get(option).label(), () -> press(option)), 8);
            if (option.label().equals(focus)) row.requestFocus();
        }
        if (!advanced) {
            Ui.below(pane, Ui.section(activity, Option.Group.CONTROLS.label), 18);
            View own = Ui.below(pane, Ui.control(activity, 0, BUTTONS, Ui.Kind.TONAL, this::openButtons), 8);
            if (BUTTONS.equals(focus)) own.requestFocus();
            View more = Ui.below(pane, Ui.control(activity, 0, "Advanced", Ui.Kind.TONAL, this::openAdvanced), 18);
            if ("Advanced".equals(focus)) more.requestFocus();
        }
    }

    private void openButtons() {
        problem = "";
        listScroll = scroll.now();
        buttons = new ButtonsPane(activity, file, pane);
    }

    private void openAdvanced() {
        advanced = true;
        problem = "";
        showOptions(table.options().stream().filter(Option::advanced).findFirst().map(Option::label).orElse(null));
        scroll.to(0);
    }

    private void press(Option option) {
        problem = "";
        if (option.values().size() > 2) {
            listScroll = scroll.now();
            picking = option;
            showValues(false);
            return;
        }
        try {
            Option.Value now = table.read(file).get(option);
            choose(option, option.values().get(option.values().indexOf(now) == 0 ? 1 : 0));
        } catch (IOException e) {
            notWritten(e);
        }
        int at = scroll.now();
        showOptions(option.label());
        scroll.to(at);
    }

    /** @param all with the values that are shown only when asked for */
    private void showValues(boolean all) {
        Option option = picking;
        Option.Value now;
        try {
            now = table.read(file).get(option);
        } catch (IOException e) {
            picking = null;
            showOptions(null); // (which says so)
            return;
        }
        List<Option.Value> values = new ArrayList<>(option.values());
        boolean extended = all || option.others().contains(now);
        if (extended) values.addAll(option.others());
        if (!values.contains(now)) values.add(0, now); // (set by hand in the file: it can be kept)
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, option.label()), 0);
        Ui.below(pane, Ui.body(activity, option.note()), 6);
        View focus = null;
        for (Option.Value value : values) {
            boolean firstOfTheOthers = !option.others().isEmpty() && value.equals(option.others().get(0));
            if (firstOfTheOthers) Ui.below(pane, Ui.section(activity, "Other shapes, with black bars"), 18);
            String label = value.equals(option.standard()) ? value.label() + " (default)" : value.label();
            View control = Ui.below(pane, Ui.control(activity, 0, label, Ui.Kind.TAB, () -> {
                choose(option, value);
                back();
            }), focus == null ? 12 : firstOfTheOthers ? 8 : 2);
            control.setSelected(value.equals(now));
            if (focus == null || (all && firstOfTheOthers) || (!all && value.equals(now))) focus = control;
        }
        if (!extended && !option.others().isEmpty()) {
            Ui.below(pane, Ui.control(activity, 0, "Show other shapes", Ui.Kind.TONAL, () -> showValues(true)), 12);
        }
        if (!all) scroll.to(0);
        if (focus != null) focus.requestFocus();
    }

    private void choose(Option option, Option.Value value) {
        try {
            if (!table.choose(file, option, value)) problem = "Not changed: the game is running. Close it first.";
        } catch (IOException e) {
            notWritten(e);
        }
    }

    private void notWritten(IOException e) {
        Log.w(LauncherActivity.TAG, "an option can't be written", e);
        problem = "Not changed: the options can't be saved now. Is the device's storage full?";
    }
}
