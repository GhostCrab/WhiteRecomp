// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;

/**
 * The Saves tab's sync with Steam Cloud (SaveSync): the switch of the automatic one, when Steam was last looked at and how the last sync
 * went, the Conflicts that wait for the Player (ConflictsAsked), and "Sync now", which there is with the switch off too.
 */
final class SaveSyncSection implements SavesPane.Section {
    private final SavesPane page;
    private final ConflictsAsked conflicts;

    SaveSyncSection(SavesPane page) {
        this.page = page;
        conflicts = new ConflictsAsked(page.activity, page::drawAnew, page::say);
    }

    @Override
    public void show(LinearLayout pane) {
        if (!Steam.account(page.activity).signedIn()) {
            Ui.below(pane, Ui.body(page.activity, Steam.account(page.activity).endedBySteam() ? "Steam ended this sign-in. Sign in again on the Steam tab to sync your saves."
                    : "Your saves can be kept the same here and on Steam Cloud. Sign in on the Steam tab first."), 6);
            return;
        }
        boolean on = page.sync.on();
        boolean paused = on && page.sync.paused();
        Ui.below(pane, Ui.row(page.activity, "Automatic sync with Steam Cloud", paused ? "Paused while the Randomizer is on, so that saves of the randomized game don't go to Steam by themselves."
                : on ? "Your saves are kept the same here and on your PC: before you play, when you save, and after you quit."
                : "No save is replaced here or on Steam until you press a button for it on this page.", paused ? "Paused" : on ? "On" : "Off", () -> flip(on)), 12);
        if (page.sync.paused()) {
            Ui.below(pane, Ui.warning(page.activity, "\u201cSync now\u201d and \u201cSend to Steam\u201d still send saves, those of the randomized game too."), 12);
        }
        boolean running = SaveSync.running();
        TextView text = Ui.below(pane, Ui.body(page.activity, line(running)), 12);
        Ui.keepUpToDate(text, () -> SaveSync.running() == running ? line(running) : null, page::drawAnewInPlace);
        conflicts.askWhileShown(text);
        conflicts.rows(pane);
        if (!running) Ui.below(pane, Ui.control(page.activity, 0, "Sync now", Ui.Kind.TONAL, () -> {
            SaveSync.now(page.activity.getApplicationContext(), conflicts.thenAsk(false));
            page.drawAnew();
        }), 12);
    }

    private String line(boolean running) {
        if (running) return SaveSync.doing();
        long looked = page.sync.lookedAt();
        long synced = page.sync.lastSynced();
        String text = (looked == 0 ? "Steam hasn't been looked at yet." : "Steam was last looked at " + page.time(looked) + ".")
                + (synced == 0 ? "" : " All was last in step " + page.time(synced) + ".");
        String said = SaveSync.said();
        if (said.isEmpty() && page.sync.due()) said = "There may be a newer save here.";
        return (text + " " + said).trim();
    }

    private void flip(boolean on) {
        if (on) {
            change(page.sync::switchOff);
            return;
        }
        ConfirmDialog.show(page.activity, "Sync your saves with Steam by itself?",
                "Before you play, when you save, and after you quit, a save that has changed on one side only is copied to the other. When one differs and neither is simply the later one, "
                        + "you are asked whether to keep one or both, also the first time. Every save that is replaced is backed up first, and can be restored from this page. "
                        + "Nothing is synced until you press \u201cSync now\u201d or Play.",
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
