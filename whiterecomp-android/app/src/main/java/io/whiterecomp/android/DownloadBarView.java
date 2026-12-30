// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.graphics.Insets;
import android.os.Build;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import io.whiterecomp.android.core.DownloadBar;
import io.whiterecomp.android.core.DownloadSpeed;
import io.whiterecomp.android.core.GameDownload.Stage;
import java.util.Optional;

/**
 * The Launcher's window: the page, and above it, while a download of the game isn't over, a bar with how far that is (the core's DownloadBar). It stays
 * where it is when the page below changes. Pressed, it opens the download's page. It takes the focus only when the Player goes there.
 */
final class DownloadBarView {
    /** What it takes of the page's height, in dp, for Home's picture. */
    static final int HEIGHT = 72;

    private final Context context;
    private final LinearLayout window;
    private final LinearLayout top; // (the bar, clear of the system's own bars)
    private final LinearLayout bar;
    private final TextView what;
    private final TextView figures;
    private final ProgressBar far;
    private final FrameLayout below;
    private final DownloadSpeed speed = new DownloadSpeed();

    DownloadBarView(Context context, Runnable open) {
        this.context = context;
        window = new LinearLayout(context);
        window.setOrientation(LinearLayout.VERTICAL);
        bar = Ui.control(context, 0, "Download", Ui.Kind.TONAL, open);
        bar.removeAllViews();
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(context, 16), Ui.dp(context, 9), Ui.dp(context, 16), Ui.dp(context, 11));
        LinearLayout words = new LinearLayout(context);
        words.setGravity(Gravity.CENTER_VERTICAL);
        what = Ui.text(context, "", 15, R.color.text, 700);
        what.setMaxLines(2); // (a problem can be a long sentence, and the download's page has all of it)
        what.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(what, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        figures = Ui.text(context, "", 14, R.color.text, 400);
        figures.setGravity(Gravity.END);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        right.leftMargin = Ui.dp(context, 14);
        words.addView(figures, right);
        Ui.below(bar, words, 0);
        far = ProgressMeter.addBar(bar, 6);
        top = Ui.column(context);
        top.addView(bar, Ui.fill());
        top.setVisibility(View.GONE);
        window.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        below = new FrameLayout(context);
        window.addView(below, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        pad(0, 0, 0);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                pad(i.left, i.top, i.right);
                return isShown() ? insets.inset(0, i.top, 0, 0) : insets; // (the page then begins below the bar)
            });
        }
    }

    private void pad(int left, int top, int right) {
        int side = Ui.side(context, left, right);
        this.top.setPadding(left + side, top + Ui.dp(context, 8), right + side, 0);
    }

    View window() {
        return window;
    }

    /** Puts another page below. The focus is where the Player had it on the bar, else on the page's {@code start}. */
    void put(View page, View start) {
        boolean here = bar.isFocused() && isShown();
        below.removeAllViews();
        below.addView(page);
        window.requestApplyInsets();
        if (here) bar.requestFocus();
        else start.requestFocus(); // (takes nothing in touch mode, where Android shows no focus)
    }

    boolean isShown() {
        return top.getVisibility() == View.VISIBLE;
    }

    /**
     * Brings it up to date.
     *
     * @param on whether the page below has it
     * @param start what gets the focus when the bar goes with it; null where another page follows
     * @return whether it came or went
     */
    boolean look(boolean on, View start) {
        DownloadService.Status now = DownloadService.status();
        if (now.running() && now.stage() == Stage.DOWNLOADING) speed.at(SystemClock.elapsedRealtime(), now.done());
        else speed.forget();
        Optional<DownloadBar> said = on ? DownloadBar.of(DownloadService.records(context), new DownloadBar.Run(now.running(), now.stage(), now.done(), now.total(), now.problem()), speed)
                : Optional.empty();
        if (said.isPresent()) {
            DownloadBar is = said.get();
            ProgressMeter.set(what, is.what());
            ProgressMeter.set(figures, is.figures());
            ProgressMeter.fill(far, is.far() == null ? 0 : is.far().done(), is.far() == null ? 0 : is.far().total());
            String all = is.what() + (is.figures().isEmpty() ? "" : ": " + is.figures());
            if (!all.contentEquals(bar.getContentDescription())) bar.setContentDescription(all);
        }
        if (said.isPresent() == isShown()) return false;
        boolean here = bar.isFocused();
        top.setVisibility(said.isPresent() ? View.VISIBLE : View.GONE);
        window.requestApplyInsets();
        if (here && start != null) start.requestFocus();
        return true;
    }
}
