// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.Conflict;
import io.whiterecomp.android.core.ConflictQuestions;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * The Conflicts of a page, the Saves tab (SaveSyncSection) or setup (SavesInSetupPart): those that wait, each with a row to decide it, and the
 * questions after a sync that was begun there. Before a game, the Launcher asks by itself (LauncherActivity).
 */
final class ConflictsAsked {
    private final Activity activity;
    private final CloudSync sync;
    private final Runnable changed;
    private final Consumer<String> say;
    /** On the screen only as long as that page is; null before it was shown. */
    private View onPage;

    /**
     * @param changed something was decided, and is being carried out
     * @param say tells the Player why nothing can be decided now
     */
    ConflictsAsked(Activity activity, Runnable changed, Consumer<String> say) {
        this.activity = activity;
        this.sync = SaveSync.of(activity);
        this.changed = changed;
        this.say = say;
    }

    /** @param onPage something that stands on the page as long as it is shown: without it no question is asked after a sync */
    void askWhileShown(View onPage) {
        this.onPage = onPage;
    }

    void rows(LinearLayout pane) {
        for (Conflict c : waiting()) {
            Ui.below(pane, Ui.row(activity, c.title() + " differs here and on Steam", "It stays as it is on both sides until you decide what to keep.", "Decide",
                    () -> decide(c)), 12);
        }
    }

    private Context context() {
        return activity.getApplicationContext();
    }

    private List<Conflict> waiting() {
        try {
            return sync.conflicts();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the saves that wait for a decision can't be read", e);
            return Collections.emptyList();
        }
    }

    private void decide(Conflict c) {
        String whyNot = sync.whyNoAnswer();
        if (whyNot.isEmpty()) ask(new ConflictQuestions(Collections.singletonList(c)), false);
        else say.accept(whyNot);
    }

    /**
     * Asks about the Conflicts that a sync has found, if the Player is still looking at this page and at nothing over it. Otherwise they wait in its list.
     *
     * @param again they were answered, and have changed since
     */
    Consumer<Result> thenAsk(boolean again) {
        return result -> activity.runOnUiThread(() -> {
            if (!result.conflicts().isEmpty() && sync.whyNoAnswer().isEmpty() && onPage != null && onPage.isAttachedToWindow() && activity.hasWindowFocus()) {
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
        ConflictQuestion.show(activity, c, again, questions.more(), "Decide later", () -> {
            questions.later();
            ask(questions, again);
        }, keep -> {
            questions.answer(keep);
            ask(questions, again);
        }).setOnCancelListener(d -> settle(questions));
    }

    /** What came of it is in the page's line about the last sync. */
    private void settle(ConflictQuestions questions) {
        if (questions.answers().isEmpty()) return;
        SaveSync.settle(context(), questions.answers(), thenAsk(true));
        changed.run();
    }
}
