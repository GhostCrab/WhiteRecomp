// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.build.BuildHistory;
import io.whiterecomp.android.core.build.BuildHistory.Entry;
import io.whiterecomp.android.core.build.BuildHistory.Result;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** The Builds page's History tab: the last Builds with their results and times. One that is pressed opens with its log, to read and to share. */
final class BuildHistoryPane implements TabbedPage.Content {
    private static final int LOG_BYTES = 60_000;

    private final Activity activity;
    private LinearLayout pane;
    private PaneScroll scroll;
    private int listScroll;
    private Entry open; // (null: the list)

    BuildHistoryPane(Activity activity) {
        this.activity = activity;
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        scroll = new PaneScroll(pane);
        open = null;
        showList(null);
    }

    @Override
    public boolean back() {
        if (open == null) return false;
        Entry from = open;
        open = null;
        showList(from);
        scroll.to(listScroll);
        return true;
    }

    /** @param focus the Build whose row gets the controller's focus; null: none does */
    private void showList(Entry focus) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, "History"), 0);
        List<Entry> builds = Collections.emptyList();
        try {
            builds = BuildService.history(activity).entries();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Builds' history can't be read", e);
        }
        if (builds.isEmpty()) Ui.below(pane, Ui.body(activity, "Past Builds are listed here."), 6);
        boolean running = BuildService.running(activity);
        for (Entry b : builds) {
            boolean runs = running && b == builds.get(0);
            View row = Ui.below(pane, Ui.row(activity, when(b), about(b), runs ? "Running" : b.result().label, () -> open(b)), 8);
            if (focus != null && focus.began() == b.began()) row.requestFocus();
        }
    }

    private String when(Entry b) {
        return DateUtils.formatDateTime(activity, b.began(), DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
    }

    private static String about(Entry b) {
        String from = b.madeFrom() == null ? "" : b.madeFrom().upstreamTag() + (b.madeFrom().options() == null ? "" : ", " + b.madeFrom().options().words());
        if (b.result() == Result.FAILED) return from + "\n" + b.problem();
        return from + (b.times().isEmpty() ? "" : "\n" + b.times());
    }

    private void open(Entry b) {
        listScroll = scroll.now();
        open = b;
        BuildHistory history = BuildService.history(activity);
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(activity, when(b)), 0);
        Ui.below(pane, Ui.body(activity, b.result().label + "."
                + (b.units() == 0 ? "" : " " + b.compiled() + " of " + b.units() + " files compiled, " + b.jobs() + " at a time.") + "\n" + about(b)), 6);
        BuildPane.addLog(pane, Ui.log(activity, BuildLog.end(history.log(b.began()), LOG_BYTES), "The Build's log"));
        View share = Ui.below(pane, Ui.control(activity, 0, "Share the log", Ui.Kind.TONAL, () -> BuildLog.share(activity, history.log(b.began()))), 12);
        scroll.to(0);
        share.requestFocus();
    }
}
