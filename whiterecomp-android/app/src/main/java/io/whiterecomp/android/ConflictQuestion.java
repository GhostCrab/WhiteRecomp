// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Conflict;
import io.whiterecomp.android.core.Conflict.Keep;
import io.whiterecomp.android.core.Save;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The question about one Conflict: both saves side by side, and which one to keep, or both while a number is free. "Later" has the
 * focus, since it changes nothing. Asked before Play (LauncherActivity) and on the Saves tab (SaveSyncSection); what comes of the
 * answer is the core's (CloudSync.settle).
 */
final class ConflictQuestion {
    private ConflictQuestion() {}

    /**
     * @param again it was asked before, and one of the two has changed since, or the number that this device's was to get
     * @param more how many questions come after this one
     * @param later what the button that decides nothing says; B and a tap beside it only close the question
     */
    static Dialog show(Activity a, Conflict c, boolean again, int more, String later, Runnable onLater, Consumer<Keep> onKeep) {
        int width = a.getResources().getConfiguration().screenWidthDp;
        boolean narrow = width < 560;
        boolean both = !c.movesTo().isEmpty();
        LinearLayout sides = sides(a, c.here(), c.there(), narrow);
        String text = (again ? "Something has changed meanwhile, so nothing was replaced. " : "")
                + "Which one do you want to keep, here and on Steam? The other is backed up first, and can be restored from Settings, Saves."
                + (!both ? "" : " Or keep both: Steam's stays " + c.title() + ", and this device's becomes " + Save.title(c.movesTo())
                        + ". The game's own list shows that one under its old name until you save over it, so tell them apart there by chapter and play time.")
                + (more == 0 ? "" : more == 1 ? " 1 more save differs too." : " " + more + " more saves differ too.");
        List<ConfirmDialog.Choice> choices = new ArrayList<>(List.of(
                new ConfirmDialog.Choice(later, onLater),
                new ConfirmDialog.Choice("Keep this device's", () -> onKeep.accept(Keep.HERE)),
                new ConfirmDialog.Choice("Keep Steam's", () -> onKeep.accept(Keep.STEAMS))));
        if (both) choices.add(new ConfirmDialog.Choice("Keep both", () -> onKeep.accept(Keep.BOTH)));
        return ConfirmDialog.choose(a, c.title() + " differs here and on Steam", text, sides, choices, both ? width < 740 : narrow);
    }

    /**
     * What is in both saves, side by side, or on a narrow screen one below the other.
     *
     * @param here null when there is none, like {@code there}
     */
    static LinearLayout sides(Activity a, Conflict.Side here, Conflict.Side there, boolean narrow) {
        LinearLayout sides = new LinearLayout(a);
        sides.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        if (here != null) add(sides, side(a, "On this device", here), narrow);
        if (there != null) add(sides, side(a, "On Steam", there), narrow);
        return sides;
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
