// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.BackupExchange;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The Backups' way out of the App and in again, a part of BackupsSection: the Player picks a folder in Android's picker each time
 * (PickedTree), and the core does the rest (BackupExchange). What came of it stands at the top of the page.
 */
final class BackupExchangeRows {
    /** The Launcher's requests: PlacePicker has 1 and 2. */
    private static final int EXPORT = 31;
    private static final int IMPORT = 32;
    private static final String ALL = "";

    private final SavesPane page;
    /** The file name of the Backup that is to be exported, while the picker is open; Android may end the App meanwhile. */
    private String exported = ALL;

    BackupExchangeRows(SavesPane page, Bundle saved) {
        this.page = page;
        if (saved != null) exported = saved.getString("exportedBackup", ALL);
    }

    void save(Bundle out) {
        out.putString("exportedBackup", exported);
    }

    /** @param any whether there is a Backup to export */
    void show(LinearLayout pane, boolean any) {
        Ui.below(pane, Ui.row(page.activity, "Import from a folder", "Backups you exported, or saves of the PC game, like ff13-00.dat. They are added to your backups, "
                + "and no save is replaced.", "Pick", () -> pick(IMPORT)), 8);
        if (any) Ui.below(pane, Ui.row(page.activity, "Export all to a folder", "To keep them on a card, or for another device. Android offers neither the top of a card nor "
                + "Download itself: pick or make a folder there.", "Pick", () -> {
                    exported = ALL;
                    pick(EXPORT);
                }), 8);
    }

    void export(Backup b) {
        exported = b.file().getFileName().toString();
        pick(EXPORT);
    }

    private void pick(int request) {
        if (!PickedTree.ask(page.activity, request, "")) page.say("This device has no folder picker.");
    }

    void picked(int request, PickedTree folder) {
        if (request != EXPORT && request != IMPORT) return;
        if (request == EXPORT && BackupsFolder.is(page.activity, folder)) {
            page.say("Your backups are in that folder already. Pick another one.");
            return;
        }
        String which = exported;
        page.say(request == EXPORT ? "Exporting\u2026" : "Importing\u2026");
        page.work(() -> {
            SaveBackups backups = page.sync.backups();
            if (backups == null) {
                page.say("Your backups can't be read now: this device's storage can't be reached.");
            } else if (request == IMPORT) {
                BackupExchange.Imported came = new BackupExchange(backups).importFrom(folder);
                Log.i(LauncherActivity.TAG, "backups imported: " + came.made().size() + ", there already " + came.there() + ", not whole " + came.notWhole()
                        + ", not read " + came.unread() + " " + came.problem());
                page.say(came.text());
            } else {
                export(backups, which, folder);
            }
        });
    }

    private void export(SaveBackups backups, String which, PickedTree folder) {
        List<Backup> these;
        try {
            these = backups.list().stream().filter(b -> which.equals(ALL) || b.file().getFileName().toString().equals(which)).collect(Collectors.toList());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the backups can't be listed", e);
            page.say("Your backups can't be read now.");
            return;
        }
        if (these.isEmpty()) {
            page.say("That backup isn't there any more.");
            return;
        }
        BackupExchange.Exported went = new BackupExchange(backups).exportTo(folder, these);
        Log.i(LauncherActivity.TAG, "backups exported: " + went.written() + " of " + went.asked() + ", there already " + went.there() + ", not read " + went.unread() + " " + went.problem());
        page.say(went.text());
    }
}
