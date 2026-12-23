// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.text.format.DateUtils;
import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import java.io.IOException;
import java.util.List;

/**
 * Settings' Saves tab: the switch of the saves' sync with Steam Cloud (SaveSync), how the last one went, "Sync now", and the saves
 * that were put aside, each to be put back.
 */
final class SavesPane implements TabbedPage.Content {
    /** Of the saves put aside, besides those that lost to the other side (SaveBackups.newest). */
    private static final int MOST_ROWS = 20;

    private final Activity activity;
    private final CloudSync sync;
    private final Runnable changed;
    /** What came of putting a save back; it outlives the page being drawn anew. */
    private static String said = "";

    /** @param changed the page is to be drawn anew */
    SavesPane(Activity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
        sync = SaveSync.of(activity);
    }

    @Override
    public void show(LinearLayout pane) {
        Ui.below(pane, Ui.heading(activity, "Saves"), 0);
        if (!Steam.account(activity).signedIn()) {
            Ui.below(pane, Ui.body(activity, "Your saves can be kept the same here and on Steam Cloud. Sign in on the Steam tab first."), 6);
        } else {
            showSync(pane);
        }
        showBackups(pane);
    }

    private void showSync(LinearLayout pane) {
        boolean on = sync.on();
        Ui.below(pane, Ui.row(activity, "Sync with Steam Cloud", "Your saves are kept the same here and on your PC: before you play, when you save, and after you quit.",
                on ? "On" : "Off", () -> flip(on)), 12);
        if (!on) return;
        boolean running = SaveSync.running();
        Ui.keepUpToDate(Ui.below(pane, Ui.body(activity, line(running)), 12), () -> SaveSync.running() == running ? line(running) : null, changed);
        if (!running) Ui.below(pane, Ui.control(activity, 0, "Sync now", Ui.Kind.TONAL, () -> {
            SaveSync.run(activity.getApplicationContext(), result -> {});
            changed.run();
        }), 12);
    }

    private String line(boolean running) {
        if (running) return "Syncing\u2026";
        Result last = SaveSync.last();
        long at = sync.lastSynced();
        String when = at == 0 ? "Not synced yet." : "Last synced: " + time(at) + ".";
        if (last != null) return when + " " + last.text();
        return sync.due() ? when + " There may be a newer save here." : when;
    }

    private void flip(boolean on) {
        if (on) {
            change(sync::switchOff);
            return;
        }
        ConfirmDialog.show(activity, "Sync your saves with Steam?",
                "The first time, the saves on Steam win: one here that differs is replaced by Steam's. After that, the side that changed wins, or the newer save if both did. "
                        + "Every save that is replaced is put aside first, and can be put back from this page. Nothing is synced until you press \u201cSync now\u201d or Play.",
                "Switch on", () -> change(sync::switchOn));
    }

    private interface Change {
        void make() throws IOException;
    }

    private void change(Change change) {
        try {
            change.make();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the switch of the saves' sync can't be kept", e);
        }
        changed.run();
    }

    // ---- the saves put aside

    private void showBackups(LinearLayout pane) {
        if (!said.isEmpty()) Ui.below(pane, Ui.warning(activity, said), 14);
        said = "";
        SaveBackups backups = sync.backups();
        List<Backup> kept;
        try {
            if (backups == null) return;
            kept = backups.newest(MOST_ROWS);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the saves put aside can't be listed", e);
            Ui.below(pane, Ui.warning(activity, "The saves that were put aside can't be read now."), 18);
            return;
        }
        if (kept.isEmpty()) return;
        Ui.below(pane, Ui.section(activity, "Replaced saves"), 22);
        Ui.below(pane, Ui.body(activity, "Each was put aside when another took its place. The newest are first."), 4);
        for (Backup b : kept) {
            Ui.below(pane, Ui.row(activity, CloudSync.title(b.save()), from(b) + " Put aside " + time(b.at()) + ".", "Put back", () -> askToPutBack(b)), 8);
        }
    }

    private static String from(Backup b) {
        switch (b.from()) {
            case HERE: return "From this device.";
            case STEAM: return "From Steam.";
            case BOTH: return "The save before the one that replaced it.";
            default: return "Put aside by the game itself, with the shared save folder.";
        }
    }

    private void askToPutBack(Backup b) {
        ConfirmDialog.show(activity, "Put this save back?", "It becomes " + CloudSync.title(b.save()) + " again. The one that is there now is put aside in turn."
                + (sync.on() ? " The next sync sends it to Steam too." : ""), "Put back", () -> SaveSync.afterTheSync(() -> {
            String problem = sync.putBack(b);
            Log.i(LauncherActivity.TAG, "a save was put back: " + b.save() + " " + b.from() + (problem.isEmpty() ? "" : ": " + problem));
            activity.runOnUiThread(() -> {
                said = problem.isEmpty() ? CloudSync.title(b.save()) + " was put back." : problem;
                if (!activity.isDestroyed()) changed.run();
            });
        }));
    }

    private String time(long at) {
        return DateUtils.formatDateTime(activity, at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
    }
}
