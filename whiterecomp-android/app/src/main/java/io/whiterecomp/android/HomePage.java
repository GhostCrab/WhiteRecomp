// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Home;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.SyncNeed;

/**
 * Home: the game's card with one big button for the next action, as the core decided it (Home.java), and the ways to
 * the Builds page and Settings in the header, with one more while there is a newer WhiteRecomp. Under the button is a line when the
 * saves' sync needs the Player (SyncNeed), one while cutscenes are missing (CutscenesLine), and after a game that ended badly the lines to read about it, in a box.
 */
final class HomePage implements Page {
    /** What Home's controls do. */
    interface Actions {
        void next(Home.Action action);

        void openBuilds();

        void openSettings();

        void openUpdates();

        /** Where the saves' sync can be helped (SyncNeed), and the Cutscenes page. */
        void open(LauncherPage page);
    }

    /** The height of everything on Home but the banner, in dp. */
    private static final int REST_OF_HOME = 290;
    private static final int LOG_GAP = 12;
    /** Of the line about the saves, with the gap before it. */
    private static final int SAVES_LINE = 76;
    /** The same of the line about the cutscenes, which can be longer. */
    private static final int CUTSCENES_LINE = 94;

    private final View view;
    private final View buildsButton;
    private final View settingsButton;
    private final View nextButton;
    private final View saves; // (null when their sync needs nothing)
    private final View cutscenes; // (null when there is nothing to say of them)
    private final View log; // (null when there is nothing to read)
    private View firstFocus;

    /**
     * @param newerApp there is a newer WhiteRecomp to install
     * @param above what the download's bar takes of the screen's height, in dp
     */
    HomePage(Activity a, Home home, boolean newerApp, int above, Actions actions) {
        LinearLayout column = Ui.column(a);

        LinearLayout header = Ui.below(column, Ui.header(a, "WhiteRecomp"), 0);
        buildsButton = Ui.control(a, R.drawable.ic_build, "Builds", Ui.Kind.TONAL, actions::openBuilds);
        settingsButton = Ui.control(a, R.drawable.ic_settings, "Settings", Ui.Kind.TONAL, actions::openSettings);
        if (newerApp) {
            LinearLayout.LayoutParams before = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            before.rightMargin = Ui.dp(a, 10);
            header.addView(Ui.control(a, R.drawable.ic_download, "Update", Ui.Kind.TONAL, actions::openUpdates), before);
        }
        header.addView(buildsButton);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gap.leftMargin = Ui.dp(a, 10);
        header.addView(settingsButton, gap);

        LinearLayout card = Ui.below(column, Ui.card(a), 12);
        boolean hasLog = !home.log().isEmpty();
        boolean needed = home.saves() != SyncNeed.NOTHING;
        boolean missing = !home.cutscenes().isEmpty();
        Ui.below(card, banner(a, REST_OF_HOME + above + (hasLog ? Ui.LOG_HEIGHT + LOG_GAP : 0) + (needed ? SAVES_LINE : 0) + (missing ? CUTSCENES_LINE : 0)), 0);
        Ui.below(card, Ui.heading(a, "FINAL FANTASY XIII"), 14);
        Ui.below(card, Ui.body(a, home.line()), 4);
        nextButton = Ui.control(a, icon(home.next()), home.next().label, Ui.Kind.PRIMARY, () -> actions.next(home.next()));
        firstFocus = nextButton;
        Ui.below(card, nextButton, 16);
        saves = needed ? Ui.below(card, Ui.row(a, "Your saves on Steam", home.saves().line, "Open", () -> actions.open(home.saves().page)), 12) : null;
        cutscenes = missing ? Ui.below(card, Ui.row(a, "Cutscenes", home.cutscenes(), "Open", () -> actions.open(LauncherPage.CUTSCENES)), 12) : null;
        log = hasLog ? Ui.log(a, String.join("\n", home.log())) : null;
        if (hasLog) {
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, Ui.LOG_HEIGHT));
            at.topMargin = Ui.dp(a, LOG_GAP);
            card.addView(log, at);
        }

        view = Ui.page(a, column);
    }

    /** Home drawn anew while {@code before} was on the screen: the focus stays on Builds, Settings or the line about the saves or the cutscenes if it was there. */
    void startAsOn(HomePage before) {
        if (before.buildsButton.isFocused()) startOnBuilds();
        if (before.settingsButton.isFocused()) startOnSettings();
        if (before.saves != null && before.saves.isFocused() && saves != null) firstFocus = saves;
        if (before.cutscenes != null && before.cutscenes.isFocused() && cutscenes != null) firstFocus = cutscenes;
    }

    /** Back from the Builds page: the focus is where the Player left. */
    void startOnBuilds() {
        firstFocus = buildsButton;
    }

    /** Back from Settings, likewise. */
    void startOnSettings() {
        firstFocus = settingsButton;
    }

    /** The XIII mark on ice, as high as the screen leaves room for with the rest of Home, the button included, on it. */
    private static View banner(Activity a, int restOfHome) {
        FrameLayout banner = new FrameLayout(a);
        GradientDrawable ice = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFFFFFFFF, a.getColor(R.color.ice), a.getColor(R.color.ice_deep)});
        ice.setCornerRadius(Ui.dp(a, 14));
        banner.setBackground(ice);
        ImageView mark = new ImageView(a);
        mark.setImageResource(R.drawable.xiii_mark); // (assets/icon.png at the repo root, its white made clear)
        int spare = a.getResources().getConfiguration().screenHeightDp - restOfHome;
        int height = Ui.dp(a, Math.max(56, Math.min(220, spare)));
        mark.setPadding(0, height / 8, 0, height / 8);
        banner.addView(mark, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height, Gravity.CENTER));
        return banner;
    }

    private static int icon(Home.Action action) {
        switch (action) {
            case SET_UP: return R.drawable.ic_forward;
            case DOWNLOAD: return R.drawable.ic_download;
            case BUILD: return R.drawable.ic_build;
            default: return R.drawable.ic_play;
        }
    }

    @Override
    public View view() {
        return view;
    }

    @Override
    public View firstFocus() {
        return firstFocus;
    }

    /** Out of the log, which the D-pad only leaves at its top. */
    @Override
    public boolean back() {
        return log != null && log.isFocused() && nextButton.requestFocus();
    }
}
