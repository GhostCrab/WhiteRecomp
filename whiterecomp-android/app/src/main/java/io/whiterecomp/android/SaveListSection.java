// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Conflict.Side;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveState;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * The Saves tab's list of the game's Saves, by number as the game names them: those on this device and, once Steam was looked at, those that
 * only Steam has, each with how the two stand. A press backs one up, or offers to move it to the other side. The list and the Backups need no
 * Steam sign-in.
 */
final class SaveListSection implements SavesPane.Section {
    private final SavesPane page;

    SaveListSection(SavesPane page) {
        this.page = page;
    }

    @Override
    public void show(LinearLayout pane) {
        Ui.below(pane, Ui.section(page.activity, page.sync.lookedAt() == 0 ? "On this device" : "On this device and on Steam"), 22);
        List<SaveState> saves = null;
        try {
            saves = page.sync.states();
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
        for (SaveState s : saves) Ui.below(pane, row(s), 8);
        if (saves.stream().anyMatch(s -> s.here() != null)) {
            Ui.below(pane, Ui.control(page.activity, 0, "Back up all", Ui.Kind.TONAL, () -> backUp("All your saves are backed up.", "Not all your saves could be backed up", SaveBackups::makeOfAll)), 8);
        }
    }

    /** With a single thing to do, a press does it; where a save could be replaced, it asks first. */
    private View row(SaveState s) {
        Side shown = s.here() != null ? s.here() : s.there();
        String text = shown.description().text("Saved " + page.time(shown.writtenAt())) + (s.standing().line.isEmpty() ? "" : "\n" + s.standing().line + ".");
        if (s.maySend()) return Ui.row(page.activity, s.title(), text, "Open", () -> choose(s));
        if (s.here() != null) return Ui.row(page.activity, s.title(), text, "Back up", () -> backUp(s));
        if (s.mayGet()) return Ui.row(page.activity, s.title(), text, "Get from Steam", () -> get(s));
        return Ui.fact(page.activity, s.title(), text);
    }

    /** Both saves are shown, so that the Player sees what each button replaces. */
    private void choose(SaveState s) {
        boolean narrow = page.activity.getResources().getConfiguration().screenWidthDp < 620;
        List<ConfirmDialog.Choice> choices = new ArrayList<>();
        choices.add(new ConfirmDialog.Choice("Cancel", () -> {}));
        choices.add(new ConfirmDialog.Choice("Back up", () -> backUp(s)));
        choices.add(new ConfirmDialog.Choice("Send to Steam", () -> move(SaveSync::send, s)));
        if (s.mayGet()) choices.add(new ConfirmDialog.Choice("Get from Steam", () -> get(s)));
        String text = !s.mayGet() ? "Steam has no save under this number, so sending this one replaces nothing."
                : "\u201cSend to Steam\u201d replaces the one on Steam with this device's. \u201cGet from Steam\u201d replaces the one on this device with Steam's. "
                        + "The one that is replaced is backed up first, and can be restored from this page.";
        ConfirmDialog.choose(page.activity, s.title(), s.standing().line + ". " + text, ConflictQuestion.sides(page.activity, s.here(), s.there(), narrow), choices, narrow);
    }

    private void get(SaveState s) {
        String whyNot = page.sync.whyNoGet();
        if (whyNot.isEmpty()) move(SaveSync::get, s);
        else page.say(whyNot);
    }

    /** What came of it is in the line about the last sync (SaveSyncSection). */
    private void move(BiConsumer<Context, SaveState> press, SaveState s) {
        press.accept(page.activity.getApplicationContext(), s);
        page.drawAnew();
    }

    private void backUp(SaveState s) {
        backUp(s.title() + " is backed up.", s.title() + " can't be backed up now", backups -> Collections.singletonList(backups.make(s.save())));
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
