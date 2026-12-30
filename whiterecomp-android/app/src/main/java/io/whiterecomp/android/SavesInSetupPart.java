// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.SavesInSetup;
import java.io.IOException;

/**
 * Setup's card about the Player's Saves, above that of the step: the question whether to keep them in step with Steam, and then what came of the
 * answer (the core's SavesInSetup). It comes, changes and goes by itself ({@link #look}) while the rest of the page stays as it is, so that no
 * step waits for it and what has the focus keeps it. The core opens the question when the game's download fetches something (DownloadService).
 */
final class SavesInSetupPart {
    private final Activity activity;
    private final CloudSync sync;
    private final SavesInSetup setup;
    private final ConflictsAsked conflicts;
    private final LinearLayout place;
    /** What the card was last drawn from; null before that. */
    private String drawn;
    /** "Not now"; null while nothing is asked. */
    private View first;
    /** Why the last press did nothing; empty when it did. */
    private String problem = "";

    SavesInSetupPart(Activity activity) {
        this.activity = activity;
        sync = SaveSync.of(activity);
        setup = new SavesInSetup(sync);
        conflicts = new ConflictsAsked(activity, this::look, why -> {
            problem = why;
            look();
        });
        place = Ui.column(activity);
        conflicts.askWhileShown(place);
        look();
    }

    /** Empty while there is nothing to ask or say. */
    View view() {
        return place;
    }

    /** Where the page's focus begins while the question is open: on the answer that changes nothing. Null for the step's own. */
    View first() {
        return first;
    }

    /** Brings it up to date. */
    void look() {
        boolean asks = setup.asks();
        boolean syncing = SaveSync.moves();
        String line = asks ? "" : setup.line(syncing, SaveSync.last());
        String now = asks + "\n" + syncing + "\n" + line + "\n" + problem;
        if (now.equals(drawn)) return;
        drawn = now;
        boolean hadFocus = place.hasFocus();
        place.removeAllViews();
        first = null;
        if (!asks && line.isEmpty()) return;
        LinearLayout card = Ui.card(activity);
        LinearLayout.LayoutParams at = Ui.fill();
        at.bottomMargin = Ui.dp(activity, 12);
        place.addView(card, at);
        Ui.below(card, Ui.heading(activity, asks ? "Keep your saves in step with Steam?" : "Your saves"), 0);
        if (asks) question(card);
        else Ui.below(card, Ui.body(activity, line), 6);
        if (!problem.isEmpty()) Ui.below(card, Ui.warning(activity, problem), 8);
        if (!asks && !syncing) conflicts.rows(card);
        // (the pressed button is gone: without this the focus would jump to the top of the page)
        if (hadFocus) {
            card.setFocusable(true);
            card.setForeground(Ui.focusRing(activity, 20));
            card.requestFocus();
        }
    }

    private void question(LinearLayout card) {
        Ui.below(card, Ui.body(activity, "With a yes, the saves you have on Steam come here now, and new ones go there after you play. A save that is replaced is backed up first."), 6);
        LinearLayout buttons = new LinearLayout(activity);
        first = half(buttons, "Not now", 0, () -> answer(false));
        half(buttons, "Yes, sync my saves", 10, () -> answer(true));
        Ui.below(card, buttons, 12);
    }

    private View half(LinearLayout buttons, String label, int gapDp, Runnable onPress) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        at.leftMargin = Ui.dp(activity, gapDp);
        View button = Ui.control(activity, 0, label, Ui.Kind.TONAL, onPress);
        buttons.addView(button, at);
        return button;
    }

    private void answer(boolean yes) {
        problem = "";
        try {
            if (yes) setup.yes();
            else setup.no();
            if (yes) SaveSync.run(activity.getApplicationContext(), conflicts.thenAsk(false));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the answer about the saves can't be kept", e);
            problem = "Your answer can't be kept: this device's own storage may be full.";
        }
        look();
    }
}
