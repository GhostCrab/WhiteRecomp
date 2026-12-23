// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.update.UpdateCheck;
import io.whiterecomp.android.core.update.UpdateSettings;
import java.io.IOException;

/**
 * Settings' Updates tab: this App's version and a newer one, with a press to download it and another to install it; whether beta
 * versions count; and the token for private releases. It draws Updates' status, and itself anew, in place, as that changes.
 */
final class UpdatesPane implements TabbedPage.Content {
    private final Activity activity;
    private final UpdateSettings settings;
    private LinearLayout pane;
    private View first;
    private boolean typing; // (the form for the token is shown)
    private String problem = ""; // (with what was typed, or with Android's settings)
    private Dialog open; // (the last question; null: none yet)

    UpdatesPane(Activity activity) {
        this.activity = activity;
        settings = Updates.settings(activity);
    }

    /** The page is left: nothing typed is kept. */
    void leave() {
        typing = false;
        problem = "";
    }

    /** The Launcher goes, with a rotation too: a question over it would outlive it. */
    void close() {
        if (open != null) open.dismiss();
    }

    @Override
    public void show(LinearLayout into) {
        pane = into;
        first = null;
        if (typing) {
            tokenForm();
            return;
        }
        Updates.Status now = Updates.status();
        boolean released = Updates.installed(activity).isPresent();
        Ui.below(pane, Ui.heading(activity, "WhiteRecomp " + Updates.installedName(activity)), 0);
        Ui.keepUpToDate(Ui.below(pane, Ui.body(activity, line(now, released)), 6), () -> {
            Updates.Status later = Updates.status();
            boolean onlyFurther = later.stage() == Updates.Stage.DOWNLOADING && now.stage() == Updates.Stage.DOWNLOADING;
            return later == now || onlyFurther ? line(later, released) : null;
        }, this::drawAnew);
        if (!now.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, now.problem()), 10);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 10);
        if (now.found() != null) newer(now, now.found());
        if (released && (now.stage() == Updates.Stage.IDLE || now.stage() == Updates.Stage.DOWNLOADED)) {
            add(Ui.control(activity, 0, now.checked() ? "Check again" : "Check now", Ui.Kind.TONAL, () -> act(() -> Updates.check(activity))), now.found() == null ? 14 : 10);
        }
        settingsRows(now);
    }

    private static String line(Updates.Status now, boolean released) {
        if (!released) return "This is a test build. Android puts no released version over it: they are signed with another key.";
        switch (now.stage()) {
            case CHECKING: return "Looking for a newer version\u2026";
            case DOWNLOADING:
                if (Metered.asks(Metered.What.UPDATE)) return Metered.WAITS;
                return "Downloading version " + now.found().version().name() + ": " + mb(now.done()) + " of " + mb(now.found().apk().size()) + " MB";
            case INSTALLING: return "Android asks you now whether to install version " + now.found().version().name() + ".";
            default:
                if (now.found() != null) return "Version " + now.found().version().name() + " is out.";
                return now.checked() ? "This is the newest version." : "WhiteRecomp looks for a newer version when it is opened.";
        }
    }

    private static long mb(long bytes) {
        return Math.round(bytes / 1e6);
    }

    private void newer(Updates.Status now, UpdateCheck.Update update) {
        if (!update.whatsNew().isEmpty()) {
            Ui.below(pane, Ui.section(activity, "What's new"), 14);
            Ui.below(pane, Ui.body(activity, update.whatsNew()), 4);
        }
        switch (now.stage()) {
            case IDLE:
                add(Ui.control(activity, R.drawable.ic_download, "Download (" + mb(update.apk().size()) + " MB)", Ui.Kind.PRIMARY, () -> act(() -> UpdateService.run(activity))), 18);
                break;
            case DOWNLOADED:
                Ui.below(pane, Ui.body(activity, "It is downloaded and checked. Android asks you once more, then closes WhiteRecomp to put the new version in its place: open it again afterwards. "
                        + "The game, your saves and your options stay."), 10);
                add(Ui.control(activity, 0, "Install", Ui.Kind.PRIMARY, () -> act(this::install)), 18);
                break;
            case INSTALLING:
                add(Ui.control(activity, 0, "Don't install it now", Ui.Kind.TONAL, () -> act(() -> UpdateInstaller.takeBack(activity))), 14);
                break;
            default: // (nothing to press while it is on its way)
        }
    }

    private void install() {
        if (activity.getPackageManager().canRequestPackageInstalls()) {
            UpdateInstaller.install(activity);
            return;
        }
        open = ConfirmDialog.show(activity, "Let WhiteRecomp install its updates?",
                "Android calls this \u201cInstall unknown apps\u201d. Switch it on for WhiteRecomp in Android's settings, which open next, then come back and press Install again.",
                "Open settings", () -> {
                    try {
                        activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.getPackageName())));
                    } catch (ActivityNotFoundException e) {
                        problem = "This device has no settings page for installing unknown apps.";
                        drawAnew();
                    }
                });
    }

    // ---- what the Player sets

    private void settingsRows(Updates.Status now) {
        boolean busy = now.stage() == Updates.Stage.CHECKING || now.stage() == Updates.Stage.DOWNLOADING || now.stage() == Updates.Stage.INSTALLING;
        LinearLayout beta = Ui.row(activity, "Beta versions", "Offers versions too that are still being tried out", settings.beta() ? "On" : "Off", () -> {
            keep(() -> settings.beta(!settings.beta()));
            Updates.checkAnew(activity);
            drawAnew("Beta versions");
        });
        LinearLayout token = Ui.row(activity, "GitHub token", "Only for private releases: updates and what a Build needs are downloaded with it", settings.token().isEmpty() ? "None" : "Kept", () -> {
            typing = true;
            problem = "";
            drawAnew();
        });
        add(beta, 22);
        add(token, 8);
        if (busy) { // (what is under way began with the settings as they are)
            beta.setEnabled(false);
            token.setEnabled(false);
            beta.setAlpha(0.5f);
            token.setAlpha(0.5f);
        }
    }

    private void tokenForm() {
        Ui.below(pane, Ui.heading(activity, "GitHub token"), 0);
        Ui.below(pane, Ui.body(activity, "Make one on GitHub under Settings, Developer settings, Fine-grained tokens: for WhiteRecomp's repository alone, with Contents read-only. "
                + "It stays on this device and goes to GitHub alone."), 6);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 10);
        EditText field = Ui.field(activity, "Token", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, null);
        add(field, 14);
        Runnable save = () -> {
            boolean[] taken = new boolean[1];
            if (!keep(() -> taken[0] = settings.keepToken(field.getText().toString()))) return;
            if (taken[0]) {
                closeForm();
                Updates.checkAnew(activity);
            } else {
                problem = "That isn't a GitHub token: those are letters, digits and underscores, at least 30 of them.";
            }
            drawAnew();
        };
        Ui.whenDone(field, save);
        add(Ui.control(activity, 0, "Save", Ui.Kind.PRIMARY, save), 14);
        if (!settings.token().isEmpty()) {
            add(Ui.control(activity, 0, "Remove the kept token", Ui.Kind.TONAL, () -> {
                if (!keep(settings::forgetToken)) return;
                closeForm();
                Updates.checkAnew(activity);
                drawAnew();
            }), 10);
        }
        add(Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, () -> {
            closeForm();
            drawAnew();
        }), 10);
    }

    private void closeForm() {
        Ui.hideKeyboard(activity);
        typing = false;
        problem = "";
    }

    private interface Change {
        void make() throws IOException;
    }

    /** Whether it could be written. */
    private boolean keep(Change change) {
        try {
            change.make();
            return true;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the updates' settings can't be kept", e);
            problem = "The choice couldn't be saved.";
            drawAnew();
            return false;
        }
    }

    /** B: out of the keyboard or the form, before out of the page. */
    @Override
    public boolean back() {
        if (Ui.hideKeyboard(activity)) return true;
        if (!typing) return false;
        closeForm();
        drawAnew();
        return true;
    }

    // ---- drawing

    private void act(Runnable action) {
        problem = "";
        action.run();
        drawAnew();
    }

    private void drawAnew() {
        drawAnew(null);
    }

    /** @param focus the control that keeps the controller's focus, by the start of its name; null for the first one */
    private void drawAnew(String focus) {
        if (pane == null || !pane.isAttachedToWindow()) return;
        pane.removeAllViews();
        show(pane);
        View to = first;
        for (int i = 0; focus != null && i < pane.getChildCount(); i++) {
            CharSequence name = pane.getChildAt(i).getContentDescription();
            if (name != null && name.toString().startsWith(focus)) to = pane.getChildAt(i);
        }
        if (to != null) to.requestFocus(); // (takes nothing in touch mode, except a field to type in, which is wanted)
    }

    private void add(View control, int gap) {
        Ui.below(pane, control, gap);
        if (first == null) first = control;
    }
}
