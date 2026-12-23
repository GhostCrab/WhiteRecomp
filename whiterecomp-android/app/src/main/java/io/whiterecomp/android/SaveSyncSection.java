// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.Conflict;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * The Saves tab's sync with Steam Cloud (SaveSync): its switch, how the last one went, the Conflicts that wait for
 * the Player, and "Sync now".
 */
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
        for (Conflict c : conflicts()) {
            Ui.below(pane, Ui.row(page.activity, c.title() + " differs here and on Steam", "It stays as it is on both sides until you decide what to keep.", "Decide",
                    () -> decide(c)), 12);
        }
        if (!running) Ui.below(pane, Ui.control(page.activity, 0, "Sync now", Ui.Kind.TONAL, () -> {
            SaveSync.run(page.activity.getApplicationContext(), result -> {});
            page.drawAnew();
        }), 12);
    }

    private List<Conflict> conflicts() {
        try {
            return page.sync.conflicts();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the saves that wait for a decision can't be read", e);
            return Collections.emptyList();
        }
    }

    /** What came of it is in the line about the last sync; one that has changed meanwhile is still in the list, as it is now. */
    private void decide(Conflict c) {
        String whyNot = page.sync.whyNoAnswer();
        if (!whyNot.isEmpty()) {
            page.say(whyNot);
            return;
        }
        ConflictQuestion.show(page.activity, c, false, 0, "Decide later", () -> {}, keep -> {
            SaveSync.settle(page.activity.getApplicationContext(), Collections.singletonList(new Conflict.Answer(c, keep)), result -> {});
            page.drawAnew();
        });
    }

    private String line(boolean running) {
        if (running) return "Syncing\u2026";
        Result last = SaveSync.last();
        long at = page.sync.lastSynced();
        if (at == 0 && last != null) return last.text(); // (something came or went, but not everything is in step)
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
                "A save that has changed on one side only is copied to the other. When one differs and neither is simply the later one, you are asked whether to keep one or both, also the first time. "
                        + "Every save that is replaced is backed up first, and can be restored from this page. Nothing is synced until you press \u201cSync now\u201d or Play.",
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
