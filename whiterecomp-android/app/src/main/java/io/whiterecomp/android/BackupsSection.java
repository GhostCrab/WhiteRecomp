// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.BackupFile;
import io.whiterecomp.android.core.Save;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveBackups.Why;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The Saves tab's list of the Backups: what is in each and why it was made. Pressed, one can be restored, named, exported or deleted. Above the
 * list it says whether they outlive an uninstall, and after a new install it offers to find the earlier ones, where Android hides them.
 */
final class BackupsSection implements SavesPane.Section {
    /** Of those that the App and the game made by themselves, until the Player asks for all (SaveBackups.newest). */
    private static final int MOST_ROWS = 20;
    /** The Launcher's request for the folder of the earlier Backups. */
    private static final int EARLIER = 29;

    /** Since the App was opened. */
    private static boolean broughtAlong;
    private static boolean showAll;

    private final SavesPane page;
    private final BackupExchangeRows exchange;

    BackupsSection(SavesPane page, Bundle saved) {
        this.page = page;
        exchange = new BackupExchangeRows(page, saved);
    }

    void save(Bundle out) {
        exchange.save(out);
    }

    @Override
    public void show(LinearLayout pane) {
        SaveBackups backups = page.sync.backups();
        if (backups == null) return; // (the list of the Saves says that the storage is out of reach)
        bringAlong(backups);
        Ui.below(pane, Ui.section(page.activity, "Backups"), 22);
        if (backups.earlier()) offerEarlier(pane);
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
            Ui.below(pane, Ui.body(page.activity, (backups.earlier() ? "" : "None yet. ") + "Press a save above to back it up. WhiteRecomp makes one by itself before it replaces a save. " + whereTheyGo(backups)), 4);
            exchange.show(pane, false);
            return;
        }
        Ui.below(pane, Ui.body(page.activity, "Yours, imported ones, those from a conflict and every one with a name stay until you delete them. Of the others that WhiteRecomp "
                + "makes before it replaces a save, the newest 10 of each save stay, and the one with the longest play time. " + whereTheyGo(backups)
                + (all.stream().anyMatch(b -> b.why() == Why.GAME && !b.takesName()) ? " Those put aside by the game itself are always deleted with the App." : "")), 4);
        exchange.show(pane, true);
        String whyNoRestore = page.sync.whyNoRestore();
        if (!whyNoRestore.isEmpty()) Ui.below(pane, Ui.warning(page.activity, whyNoRestore), 8);
        for (Backup b : shown) Ui.below(pane, Ui.row(page.activity, label(b), inIt(b) + "\n" + why(b), "Open", () -> choose(backups, b)), 8);
        if (shown.size() < all.size()) Ui.below(pane, Ui.control(page.activity, 0, "Show all " + all.size(), Ui.Kind.TONAL, () -> {
            showAll = true;
            page.drawAnew();
        }), 8);
    }

    private String whereTheyGo(SaveBackups backups) {
        String folder = "\u201c" + BackupsFolder.name(page.activity) + "\u201d";
        if (!backups.goWithTheApp()) return "They are in " + folder + " on this device and stay there when you uninstall the App.";
        if (!BackupsFolder.possible()) return "They are deleted with the App when you uninstall it.";
        return "WhiteRecomp can't write to " + folder + " now, so new ones are deleted with the App when you uninstall it.";
    }

    // ---- those of an earlier installation

    private void offerEarlier(LinearLayout pane) {
        Ui.below(pane, Ui.warning(page.activity, "There are files in \u201c" + BackupsFolder.name(page.activity) + "\u201d from before WhiteRecomp was installed. "
                + "Android shows them to it only once you have picked that folder. Press the button, then tap \u201cUse this folder\u201d and \u201cAllow\u201d, "
                + "and your earlier backups are in the list again."), 4);
        Ui.below(pane, Ui.control(page.activity, 0, "Find earlier backups", Ui.Kind.TONAL, () -> {
            if (!PickedTree.ask(page.activity, EARLIER, BackupsFolder.name(page.activity))) page.say("This device has no folder picker. Your earlier backups are still in that folder.");
        }), 8);
    }

    @Override
    public void picked(int request, PickedTree folder) {
        exchange.picked(request, folder);
        if (request != EARLIER) return;
        if (!BackupsFolder.is(page.activity, folder)) {
            page.say("That is another folder. Pick \u201c" + BackupsFolder.name(page.activity) + "\u201d. Nothing was changed.");
            return;
        }
        page.work(() -> {
            SaveBackups backups = page.sync.backups();
            try {
                if (backups == null) throw new IOException("the storage can't be reached");
                SaveBackups.BroughtIn in = backups.bringIn(folder);
                Log.i(LauncherActivity.TAG, "backups of an earlier installation: " + in);
                page.say((in.backups() == 0 ? "There are no earlier backups in that folder." : in.backups() == 1 ? "1 earlier backup is in the list again."
                        : in.backups() + " earlier backups are in the list again.")
                        + (in.notWhole() == 0 ? "" : in.notWhole() == 1 ? " 1 file there is a damaged backup and was left alone."
                        : " " + in.notWhole() + " files there are damaged backups and were left alone."));
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the backups of an earlier installation can't be brought in", e);
                page.say("Not all earlier backups could be read or copied: this device's storage may be full. None is lost. Try again.");
            }
        });
    }

    /**
     * Once, away from the thread that draws: this is also when the folder that outlives an uninstall is first tried. Until it is done, and
     * where it can't be, the list has the old copies too.
     */
    private void bringAlong(SaveBackups backups) {
        if (broughtAlong) return;
        broughtAlong = true;
        page.work(() -> {
            try {
                int brought = backups.bringAlong();
                Log.i(LauncherActivity.TAG, "backups made of old copies or moved: " + brought + (backups.goWithTheApp() ? ", they go with the App" : ", they outlive an uninstall")
                        + (backups.earlier() ? ", and there are earlier ones that Android hides" : ""));
                if (brought > 0 || backups.goWithTheApp() || backups.earlier()) page.drawAnewFromAnyThread();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "old copies can't be made backups or moved now", e);
                page.drawAnewFromAnyThread();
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
        long importedAt = b.about().importedAt();
        return madeBecause(b) + (importedAt == 0 || b.why() == Why.IMPORTED ? "" : " Imported, " + page.time(importedAt) + ".");
    }

    private String madeBecause(Backup b) {
        String at = page.time(b.about().madeAt());
        switch (b.why()) {
            case PLAYER: return "Backed up by you, " + at + ".";
            case CONFLICT: return "From a conflict: the other side's was kept, " + at + ".";
            case APP: return "Backed up by WhiteRecomp before it replaced this save, " + at + ".";
            case IMPORTED: return "Imported, " + at + ".";
            case RANDOMIZER: return "Made before the Randomizer, " + at + ".";
            default: return "Put aside by the game itself, with the shared save folder, " + at + ".";
        }
    }

    // ---- what can be done with one

    private void choose(SaveBackups backups, Backup b) {
        List<ConfirmDialog.Choice> choices = new ArrayList<>();
        choices.add(new ConfirmDialog.Choice("Delete", () -> askToDelete(backups, b)));
        if (b.takesName()) choices.add(new ConfirmDialog.Choice(b.about().name().isEmpty() ? "Name" : "Rename", () -> askForName(backups, Collections.singletonList(b))));
        choices.add(new ConfirmDialog.Choice("Export", () -> exchange.export(b)));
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
