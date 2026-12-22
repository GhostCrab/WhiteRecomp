// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * A page of several tabs, one shown at a time: Settings and Builds. The tabs stand in a sidebar at the left or in a
 * row under the header. A (or a tap) picks the focused tab, and L1/R1 step through them from anywhere on the page.
 */
final class TabbedPage implements Page {
    /** A tab's name, and what it says while nothing else is in it. */
    record Tab(String name, String text) {}

    /** From this width on, Settings has its tabs in a sidebar (the spec's Launcher UI). */
    static final int SIDEBAR_FROM_DP = 600;

    private final Activity activity;
    private final View view;
    private final List<Tab> tabs;
    private final List<View> controls = new ArrayList<>();
    private final LinearLayout pane;
    private final IntConsumer onPick;
    private int picked;

    /** @param onPick told each picked tab's place, so that the Launcher can come back to it */
    TabbedPage(Activity a, String title, List<Tab> tabs, boolean sidebar, int picked, IntConsumer onPick, Runnable onBack) {
        activity = a;
        this.tabs = tabs;
        this.onPick = onPick;
        LinearLayout column = Ui.column(a);
        Ui.below(column, Ui.headerWithBack(a, title, onBack), 0);
        pane = Ui.card(a);

        LinearLayout list = new LinearLayout(a);
        list.setOrientation(sidebar ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (int i = 0; i < tabs.size(); i++) {
            int tab = i;
            LinearLayout control = Ui.control(a, 0, tabs.get(i).name(), Ui.Kind.TAB, () -> pick(tab));
            controls.add(control);
            if (sidebar) {
                control.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                Ui.below(list, control, 2);
            } else {
                list.addView(control);
            }
        }
        if (sidebar) {
            LinearLayout row = new LinearLayout(a);
            row.addView(list, new LinearLayout.LayoutParams(Ui.dp(a, 176), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            rest.leftMargin = Ui.dp(a, 16);
            row.addView(pane, rest);
            Ui.below(column, row, 12);
        } else {
            HorizontalScrollView scroll = new HorizontalScrollView(a); // (a narrow phone doesn't fit every tab)
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setFocusable(false);
            scroll.addView(list);
            Ui.below(column, scroll, 12);
            Ui.below(column, pane, 12);
        }
        view = Ui.page(a, column);
        show(Math.min(picked, tabs.size() - 1));
    }

    private void show(int tab) {
        picked = tab;
        for (int i = 0; i < controls.size(); i++) {
            controls.get(i).setSelected(i == tab);
        }
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, tabs.get(tab).name()), 0);
        Ui.below(pane, Ui.body(activity, tabs.get(tab).text()), 6);
    }

    private void pick(int tab) {
        show(tab);
        onPick.accept(tab);
    }

    /** Stops at the first and last tab. The focus goes along, which scrolls the tab into view too. */
    @Override
    public void stepTab(int step) {
        int tab = Math.max(0, Math.min(tabs.size() - 1, picked + step));
        pick(tab);
        controls.get(tab).requestFocusFromTouch();
    }

    @Override
    public View view() {
        return view;
    }

    @Override
    public View firstFocus() {
        return controls.get(picked);
    }
}
