// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Readiness;

/** Settings' Help tab: whether this device can run the game, looked at afresh each time, and the logs to share (LogShare). */
final class HelpPane implements TabbedPage.Content {
    private final Activity activity;
    private final DeviceStorage storage;

    HelpPane(Activity a, DeviceStorage storage) {
        activity = a;
        this.storage = storage;
    }

    @Override
    public void show(LinearLayout pane) {
        Readiness readiness = DeviceFacts.readiness(activity, storage);
        Ui.below(pane, Ui.heading(activity, "This device"), 0);
        Ui.below(pane, verdict(activity, readiness), 6);
        for (Readiness.Check check : readiness.checks()) {
            LinearLayout line = Ui.below(pane, new LinearLayout(activity), 8);
            line.addView(Ui.text(activity, check.name(), 15, R.color.text, 600), new LinearLayout.LayoutParams(Ui.dp(activity, 130), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout said = Ui.column(activity);
            Ui.below(said, Ui.body(activity, check.value()), 0);
            if (!check.problem().isEmpty()) Ui.below(said, Ui.warning(activity, check.problem()), 1);
            line.addView(said, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }

        Ui.below(pane, Ui.heading(activity, "Share the logs"), 22);
        TextView about = Ui.below(pane, Ui.body(activity, "One text file for whoever helps you: this page, the last Build's log, the last game's, and that of the last game "
                + "that ended badly. Your Steam account and your saves aren't in it. You choose where it goes."), 6);
        Ui.below(pane, Ui.control(activity, 0, "Share the logs", Ui.Kind.TONAL, () -> LogShare.share(activity, about::setText)), 12);
    }

    /** The level in its sentence; one that isn't "supported" stands out. */
    static TextView verdict(Context c, Readiness readiness) {
        String sentence = readiness.level().sentence;
        return readiness.level() == Readiness.Level.SUPPORTED ? Ui.body(c, sentence) : Ui.warning(c, sentence);
    }
}
