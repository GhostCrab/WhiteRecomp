// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.Conflict;
import io.whiterecomp.android.core.ConflictQuestions;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Saves tab's sync with Steam Cloud (SaveSync): the switch of the automatic one, when Steam was last looked at and how the last sync
 * went, the Conflicts that wait for the Player, and "Sync now", which there is with the switch off too.
 */
final class SaveSyncSection implements SavesPane.Section {
    private final SavesPane page;
    /** On the screen only as long as this section is. */
    private View line;

    SaveSyncSection(SavesPane page) {
        this.page = page;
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
        line = text;
        Ui.keepUpToDate(text, () -> SaveSync.running() == running ? line(running) : null, page::drawAnewInPlace);
        for (Conflict c : conflicts()) {
            Ui.below(pane, Ui.row(page.activity, c.title() + " differs here and on Steam", "It stays as it is on both sides until you decide what to keep.", "Decide",
                    () -> decide(c)), 12);
        }
        if (!running) Ui.below(pane, Ui.control(page.activity, 0, "Sync now", Ui.Kind.TONAL, () -> {
            SaveSync.now(context(), thenAsk(false));
            page.drawAnew();
        }), 12);
    }

    private Context context() {
        return page.activity.getApplicationContext();
    }

    private List<Conflict> conflicts() {
        try {
            return page.sync.conflicts();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the saves that wait for a decision can't be read", e);
            return Collections.emptyList();
        }
    }

    private void decide(Conflict c) {
        String whyNot = page.sync.whyNoAnswer();
        if (whyNot.isEmpty()) ask(new ConflictQuestions(Collections.singletonList(c)), false);
        else page.say(whyNot);
    }

    /**
     * Asks about the Conflicts that a sync has found, if the Player is still looking at this page and at nothing over it. Otherwise they wait in its list.
     *
     * @param again they were answered, and have changed since
     */
    private Consumer<Result> thenAsk(boolean again) {
        return result -> page.activity.runOnUiThread(() -> {
            if (!result.conflicts().isEmpty() && page.sync.whyNoAnswer().isEmpty() && line.isAttachedToWindow() && page.activity.hasWindowFocus()) {
                ask(new ConflictQuestions(result.conflicts()), again);
            }
        });
    }

    /** One after the other; the answers are carried out together, also those given before the Player closed a question. */
    private void ask(ConflictQuestions questions, boolean again) {
        Conflict c = questions.next();
        if (c == null) {
            settle(questions);
            return;
        }
        ConflictQuestion.show(page.activity, c, again, questions.more(), "Decide later", () -> {
            questions.later();
            ask(questions, again);
        }, keep -> {
            questions.answer(keep);
            ask(questions, again);
        }).setOnCancelListener(d -> settle(questions));
    }

    /** What came of it is in the line about the last sync. */
    private void settle(ConflictQuestions questions) {
        if (questions.answers().isEmpty()) return;
        SaveSync.settle(context(), questions.answers(), thenAsk(true));
        page.drawAnew();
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
