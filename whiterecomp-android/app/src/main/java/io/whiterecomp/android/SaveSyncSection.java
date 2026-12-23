// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync.Result;
import java.io.IOException;

/** The Saves tab's sync with Steam Cloud (SaveSync): its switch, how the last one went, and "Sync now". */
final class SaveSyncSection implements SavesPane.Section {
    private final SavesPane page;

    SaveSyncSection(SavesPane page) {
        this.page = page;
    }

    @Override
    public void show(LinearLayout pane) {
        if (!Steam.account(page.activity).signedIn()) {
            Ui.below(pane, Ui.body(page.activity, "Your saves can be kept the same here and on Steam Cloud. Sign in on the Steam tab first."), 6);
            return;
        }
        boolean on = page.sync.on();
        Ui.below(pane, Ui.row(page.activity, "Sync with Steam Cloud", "Your saves are kept the same here and on your PC: before you play, when you save, and after you quit.",
                on ? "On" : "Off", () -> flip(on)), 12);
        if (!on) return;
        boolean running = SaveSync.running();
        Ui.keepUpToDate(Ui.below(pane, Ui.body(page.activity, line(running)), 12), () -> SaveSync.running() == running ? line(running) : null, page::drawAnew);
        if (!running) Ui.below(pane, Ui.control(page.activity, 0, "Sync now", Ui.Kind.TONAL, () -> {
            SaveSync.run(page.activity.getApplicationContext(), result -> {});
            page.drawAnew();
        }), 12);
    }

    private String line(boolean running) {
        if (running) return "Syncing\u2026";
        Result last = SaveSync.last();
        long at = page.sync.lastSynced();
        String when = at == 0 ? "Not synced yet." : "Last synced: " + page.time(at) + ".";
        if (last != null) return when + " " + last.text();
        return page.sync.due() ? when + " There may be a newer save here." : when;
    }

    private void flip(boolean on) {
        if (on) {
            change(page.sync::switchOff);
            return;
        }
        ConfirmDialog.show(page.activity, "Sync your saves with Steam?",
                "The first time, the saves on Steam win: one here that differs is replaced by Steam's. After that, the side that changed wins, or the newer save if both did. "
                        + "Every save that is replaced is put aside first, and can be put back from this page. Nothing is synced until you press \u201cSync now\u201d or Play.",
                "Switch on", () -> change(page.sync::switchOn));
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
        page.drawAnew();
    }
}
