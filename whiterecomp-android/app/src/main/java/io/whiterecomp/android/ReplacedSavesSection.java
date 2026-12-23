// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Save;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import java.io.IOException;
import java.util.List;

/** The Saves tab's list of the Saves that were put aside, each to be put back. */
final class ReplacedSavesSection implements SavesPane.Section {
    /** Of the saves put aside, besides those that lost to the other side (SaveBackups.newest). */
    private static final int MOST_ROWS = 20;

    private final SavesPane page;

    ReplacedSavesSection(SavesPane page) {
        this.page = page;
    }

    @Override
    public void show(LinearLayout pane) {
        SaveBackups backups = page.sync.backups();
        List<Backup> kept;
        try {
            if (backups == null) return;
            kept = backups.newest(MOST_ROWS);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the saves put aside can't be listed", e);
            Ui.below(pane, Ui.warning(page.activity, "The saves that were put aside can't be read now."), 18);
            return;
        }
        if (kept.isEmpty()) return;
        Ui.below(pane, Ui.section(page.activity, "Replaced saves"), 22);
        Ui.below(pane, Ui.body(page.activity, "Each was put aside when another took its place. The newest are first."), 4);
        for (Backup b : kept) {
            String why = from(b) + " Put aside " + page.time(b.at()) + ".";
            Ui.below(pane, Ui.row(page.activity, Save.title(b.save()), b.description().text("") + "\n" + why, "Put back",
                    () -> askToPutBack(b)), 8);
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
        ConfirmDialog.show(page.activity, "Put this save back?", "It becomes " + Save.title(b.save()) + " again. The one that is there now is put aside in turn."
                + (page.sync.on() ? " The next sync sends it to Steam too." : ""), "Put back", () -> SaveSync.afterTheSync(() -> {
            String problem = page.sync.putBack(b);
            Log.i(LauncherActivity.TAG, "a save was put back: " + b.save() + " " + b.from() + (problem.isEmpty() ? "" : ": " + problem));
            page.say(problem.isEmpty() ? Save.title(b.save()) + " was put back." : problem);
        }));
    }
}
