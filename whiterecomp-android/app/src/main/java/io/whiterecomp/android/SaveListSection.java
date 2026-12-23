// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Save;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * The Saves tab's list of the game's Saves on this device, by number as the game names them; a press backs one up, or all of them. It
 * needs no Steam sign-in.
 */
final class SaveListSection implements SavesPane.Section {
    private final SavesPane page;

    SaveListSection(SavesPane page) {
        this.page = page;
    }

    @Override
    public void show(LinearLayout pane) {
        Ui.below(pane, Ui.section(page.activity, "On this device"), 22);
        List<Save> saves = null;
        try {
            saves = page.sync.saves();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's saves can't be listed", e);
        }
        if (saves == null) {
            Ui.below(pane, Ui.warning(page.activity, "Your saves can't be read now: this device's storage can't be reached."), 4);
            return;
        }
        if (saves.isEmpty()) {
            Ui.below(pane, Ui.body(page.activity, "No saves yet. Each one you make in the game is listed here."), 4);
            return;
        }
        for (Save s : saves) {
            Ui.below(pane, Ui.row(page.activity, s.title(), s.description().text("Saved " + page.time(s.writtenAt())), "Back up",
                    () -> backUp(s.title() + " is backed up.", s.title() + " can't be backed up now", backups -> Collections.singletonList(backups.make(s.name())))), 8);
        }
        Ui.below(pane, Ui.control(page.activity, 0, "Back up all", Ui.Kind.TONAL, () -> backUp("All your saves are backed up.", "Not all your saves could be backed up", SaveBackups::makeOfAll)), 8);
    }

    private interface Make {
        List<Backup> make(SaveBackups backups) throws IOException;
    }

    /** At once, without a question; the page then offers to give a name. */
    private void backUp(String done, String failed, Make make) {
        page.work(() -> {
            SaveBackups backups = page.sync.backups();
            try {
                if (backups == null) throw new IOException("the storage can't be reached");
                List<Backup> made = make.make(backups);
                Log.i(LauncherActivity.TAG, "backups made by the Player: " + made.size());
                page.say(done, made);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "a backup can't be made", e);
                page.say(failed + ": this device's storage may be full.");
            }
        });
    }
}
