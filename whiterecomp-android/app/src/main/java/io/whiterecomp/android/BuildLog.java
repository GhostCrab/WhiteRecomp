// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/** A Build's log on the Builds page: its end to read, and the button to share it (LogShare). */
final class BuildLog {
    private BuildLog() {}

    /** The log's end; empty when there is none, or none that can be read. */
    static String end(Path log, int most) {
        try {
            return new String(new LogFile(log.toFile()).end(most), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Build's log can't be read", e);
            return "";
        }
    }

    /** The button, and below it a line for what goes wrong. */
    static View shareButton(Activity a, LinearLayout pane, Path log, int gap) {
        TextView problem = Ui.warning(a, "");
        problem.setVisibility(View.GONE);
        View share = Ui.below(pane, Ui.control(a, 0, "Share the log", Ui.Kind.TONAL, () -> LogShare.shareBuild(a, log, why -> {
            problem.setText(why);
            problem.setVisibility(View.VISIBLE);
        })), gap);
        Ui.below(pane, problem, 8);
        return share;
    }
}
