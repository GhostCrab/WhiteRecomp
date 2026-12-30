// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Prepare;
import io.whiterecomp.android.core.StorageChoice;
import java.io.IOException;

/** Setup's Prepare step: how far it is, which nobody has to press anything for (but for a metered connection: Metered), or what went wrong and a way to try again. */
final class PreparePane {
    private final Runnable changed;

    /** @param changed called when the step ended or was begun again, for the page to be drawn anew */
    PreparePane(Runnable changed) {
        this.changed = changed;
    }

    /** Fills {@code card}. Gives the control for the controller's focus; null while there is none. */
    View show(LinearLayout card) {
        Context c = card.getContext();
        PrepareService.Status now = PrepareService.status();
        Ui.below(card, Ui.heading(c, "Getting what the Build needs"), 0);
        if (!now.running() && !now.problem().isEmpty()) {
            Ui.below(card, Ui.warning(c, now.problem()), 6);
            return Ui.below(card, Ui.control(c, 0, "Try again", Ui.Kind.PRIMARY, () -> {
                if (c instanceof Activity) Notifications.ask((Activity) c);
                again(c);
                changed.run();
            }), 18);
        }
        Prepare step = PrepareService.step(c);
        Ui.below(card, Ui.body(c, "WhiteRecomp downloads " + step.downloadBytes() / 1_000_000 + " MB and unpacks it on this device's own storage, where it takes about "
                + StorageChoice.sizeRoundedUp(step.unpackedBytes()) + ". "
                + "You can use other apps meanwhile. The Build begins by itself after that."), 6);
        TextView progress = Ui.below(card, Ui.text(c, "", 15, R.color.text, 600), 14);
        if (now.running()) Ui.keepUpToDate(progress, PreparePane::line, changed);
        else progress.setText(BuildService.prepareWaits(c) ? "It begins with the game's download." : "It goes on when WhiteRecomp is open."); // (Android ended it with the App out of sight: the page starts it again in front)
        return null;
    }

    /** With the Build that follows it: one that waited for this isn't wanted any more after a no to a metered connection. */
    private static void again(Context c) {
        try {
            BuildService.begin(c);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "that a Build is wanted can't be kept", e);
            PrepareService.run(c); // (which says what is wrong with the storage)
        }
    }

    /** How far it is; null once it has ended. */
    private static String line() {
        PrepareService.Status now = PrepareService.status();
        if (!now.running()) return null;
        if (Metered.asks(Metered.What.PREPARE)) return Metered.WAITS;
        if (now.stage() == null) return "Getting ready\u2026";
        if (now.stage() == Prepare.Stage.UNPACKING) return "Unpacking\u2026 This takes a few seconds.";
        return "Downloading: " + now.done() / 1_000_000 + " of " + now.total() / 1_000_000 + " MB";
    }
}
