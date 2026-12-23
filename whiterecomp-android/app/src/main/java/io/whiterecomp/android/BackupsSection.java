// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.BackupFile;
import io.whiterecomp.android.core.Save;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The Saves tab's list of the Backups: what is in each and why it was made. Pressed, one can be restored, named or deleted. */
final class BackupsSection implements SavesPane.Section {
    /** Of those that the App and the game made by themselves, until the Player asks for all (SaveBackups.newest). */
    private static final int MOST_ROWS = 20;

    /** Since the App was opened. */
    private static boolean broughtAlong;
    private static boolean showAll;

    private final SavesPane page;

    BackupsSection(SavesPane page) {
        this.page = page;
    }

    @Override
    public void show(LinearLayout pane) {
        SaveBackups backups = page.sync.backups();
        if (backups == null) return; // (the list of the Saves says that the storage is out of reach)
        bringAlong(backups);
        Ui.below(pane, Ui.section(page.activity, "Backups"), 22);
        List<Backup> all;
        List<Backup> shown;
        try {
            all = backups.list();
            shown = showAll ? all : backups.newest(MOST_ROWS);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the backups can't be listed", e);
            Ui.below(pane, Ui.warning(page.activity, "Your backups can't be read now."), 4);
            return;
        }
        if (all.isEmpty()) {
            Ui.below(pane, Ui.body(page.activity, "None yet. Press a save above to back it up. WhiteRecomp makes one by itself before it replaces a save. "
                    + "They are deleted with the App when you uninstall it."), 4);
            return;
        }
        Ui.below(pane, Ui.body(page.activity, "Yours, imported ones, those from a conflict and every one with a name stay until you delete them. Of the others that WhiteRecomp "
                + "makes before it replaces a save, the newest 10 of each save stay. All of them are deleted with the App when you uninstall it."), 4);
        String whyNoRestore = page.sync.whyNoRestore();
        if (!whyNoRestore.isEmpty()) Ui.below(pane, Ui.warning(page.activity, whyNoRestore), 8);
        for (Backup b : shown) Ui.below(pane, Ui.row(page.activity, label(b), inIt(b) + "\n" + why(b), "Open", () -> choose(backups, b)), 8);
        if (shown.size() < all.size()) Ui.below(pane, Ui.control(page.activity, 0, "Show all " + all.size(), Ui.Kind.TONAL, () -> {
            showAll = true;
            page.drawAnew();
        }), 8);
    }

    /** Once, away from the thread that draws. Until it is done, and where it can't be, the list has the old copies too. */
    private void bringAlong(SaveBackups backups) {
        if (broughtAlong) return;
        broughtAlong = true;
        page.work(() -> {
            try {
                int brought = backups.bringAlong();
                if (brought == 0) return;
                Log.i(LauncherActivity.TAG, "saves put aside so far, now backups: " + brought);
                page.drawAnewFromAnyThread();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the saves put aside so far can't be made backups now", e);
            }
        });
    }

    private static String label(Backup b) {
        String name = b.about().name();
        return Save.title(b.save()) + (name.isEmpty() ? "" : " \u00b7 " + name);
    }

    private String inIt(Backup b) {
        long writtenAt = b.about().writtenAt();
        return b.description().text(writtenAt == 0 ? "" : "Saved " + page.time(writtenAt));
    }

    private String why(Backup b) {
        String at = page.time(b.about().madeAt());
        switch (b.why()) {
            case PLAYER: return "Backed up by you, " + at + ".";
            case CONFLICT: return "From a conflict: it had changed, and the other side's was taken, " + at + ".";
            case APP: return "Backed up by WhiteRecomp before it replaced this save, " + at + ".";
            case IMPORTED: return "Imported, " + at + ".";
            default: return "Put aside by the game itself, with the shared save folder, " + at + ".";
        }
    }

    // ---- what can be done with one

    private void choose(SaveBackups backups, Backup b) {
        List<ConfirmDialog.Choice> choices = new ArrayList<>();
        choices.add(new ConfirmDialog.Choice("Delete", () -> askToDelete(backups, b)));
        if (b.takesName()) choices.add(new ConfirmDialog.Choice(b.about().name().isEmpty() ? "Name" : "Rename", () -> askForName(backups, Collections.singletonList(b))));
        String whyNoRestore = page.sync.whyNoRestore();
        if (whyNoRestore.isEmpty()) choices.add(new ConfirmDialog.Choice("Restore", () -> askToRestore(b)));
        ConfirmDialog.show(page.activity, label(b), inIt(b) + "\n" + why(b) + (whyNoRestore.isEmpty() ? "" : "\n\n" + whyNoRestore), choices);
    }

    private void askToRestore(Backup b) {
        String title = Save.title(b.save());
        ConfirmDialog.show(page.activity, "Restore this backup?", "It becomes " + title + " again. The one that is there now is backed up first."
                + (page.sync.on() ? " The next sync sends it to Steam too." : ""), "Restore", () -> page.work(() -> {
                    String problem = page.sync.restore(b);
                    Log.i(LauncherActivity.TAG, "a backup was restored: " + b.save() + " " + b.why() + (problem.isEmpty() ? "" : ": " + problem));
                    page.say(problem.isEmpty() ? title + " was restored." : problem);
                }));
    }

    private void askToDelete(SaveBackups backups, Backup b) {
        ConfirmDialog.show(page.activity, "Delete this backup?", label(b) + "\n" + inIt(b) + "\n\nIt can't be brought back. The game's own save stays as it is.", "Delete", () -> page.work(() -> {
            try {
                backups.delete(b);
                page.say("The backup of " + Save.title(b.save()) + " was deleted.");
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "a backup can't be deleted", e);
                page.say("That backup can't be deleted now.");
            }
        }));
    }

    /** @param these the Backups of one press; each gets the name */
    void askForName(SaveBackups backups, List<Backup> these) {
        String before = these.get(0).about().name();
        ConfirmDialog.ask(page.activity, these.size() == 1 ? "Name this backup" : "Name these " + these.size() + " backups", "Leave it empty for no name.", "Name", before,
                BackupFile.NAME_LENGTH, name -> page.work(() -> {
                    try {
                        String now = "";
                        for (Backup b : these) now = backups.name(b, name).about().name(); // (as it is kept: on one line)
                        page.say(now.isEmpty() ? "No name now." : "Named \u201c" + now + "\u201d.");
                    } catch (IOException e) {
                        Log.w(LauncherActivity.TAG, "a backup can't be named", e);
                        page.say("The name can't be kept: this device's storage may be full.");
                    }
                }));
    }
}
