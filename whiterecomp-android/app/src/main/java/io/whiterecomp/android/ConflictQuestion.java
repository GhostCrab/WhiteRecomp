// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Conflict;
import io.whiterecomp.android.core.Conflict.Keep;
import java.util.List;
import java.util.function.Consumer;

/**
 * The question about one Conflict: both saves side by side, and which one to keep. "Later" has the focus, since it changes nothing. Asked
 * before Play (LauncherActivity) and on the Saves tab (SaveSyncSection); what comes of the answer is the core's (CloudSync.settle).
 */
final class ConflictQuestion {
    private ConflictQuestion() {}

    /**
     * @param again it was asked before, and one of the two has changed since
     * @param more how many questions come after this one
     * @param later what the button that decides nothing says; B and a tap beside it only close the question
     */
    static Dialog show(Activity a, Conflict c, boolean again, int more, String later, Runnable onLater, Consumer<Keep> onKeep) {
        boolean narrow = a.getResources().getConfiguration().screenWidthDp < 560;
        LinearLayout sides = new LinearLayout(a);
        sides.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        add(sides, side(a, "On this device", c.here()), narrow);
        add(sides, side(a, "On Steam", c.there()), narrow);
        String text = (again ? "One of the two has changed meanwhile, so nothing was replaced. " : "")
                + "Which one do you want to keep, here and on Steam? The other is backed up first, and can be restored from Settings, Saves."
                + (more == 0 ? "" : more == 1 ? " 1 more save differs too." : " " + more + " more saves differ too.");
        return ConfirmDialog.choose(a, c.title() + " differs here and on Steam", text, sides, List.of(
                new ConfirmDialog.Choice(later, onLater),
                new ConfirmDialog.Choice("Keep this device's", () -> onKeep.accept(Keep.HERE)),
                new ConfirmDialog.Choice("Keep Steam's", () -> onKeep.accept(Keep.STEAMS))), narrow);
    }

    private static LinearLayout side(Activity a, String where, Conflict.Side side) {
        LinearLayout column = Ui.column(a);
        Ui.below(column, Ui.section(a, where), 0);
        Ui.below(column, Ui.text(a, side.description().text("Saved " + SavesPane.time(a, side.writtenAt())), 15, R.color.text, 400), 4);
        return column;
    }

    private static void add(LinearLayout sides, LinearLayout side, boolean narrow) {
        LinearLayout.LayoutParams at = narrow ? Ui.fill() : new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        int gap = sides.getChildCount() == 0 ? 0 : Ui.dp(sides.getContext(), narrow ? 12 : 18);
        if (narrow) at.topMargin = gap;
        else at.leftMargin = gap;
        sides.addView(side, at);
    }
}
