// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CutscenesPage;
import java.util.function.Consumer;

/** The choices of cutscenes, as the Cutscenes tab and setup's Download step show them: one row for each, and the second language below. */
final class CutsceneRows {
    private CutsceneRows() {}

    /** @param press given what a row that was pressed asks for; not called by one that would change nothing */
    static void show(LinearLayout pane, CutscenesPage page, Consumer<CutscenesPage.Change> press) {
        show(pane, page, true, press);
    }

    /** @param picked false below the progress of the choice there is now, which says more about it, and stays up to date */
    static void show(LinearLayout pane, CutscenesPage page, boolean picked, Consumer<CutscenesPage.Change> press) {
        Context c = pane.getContext();
        for (CutscenesPage.Row row : page.choices()) {
            if (row.picked() && !picked) continue;
            View control = Ui.below(pane, Ui.choice(c, row.label(), row.note(), row.picked(), () -> pressed(row, press)), 6);
            control.setContentDescription(row.label() + (row.picked() ? ": chosen" : ""));
        }
        page.second().ifPresent(row -> Ui.below(pane, Ui.row(c, row.label(), row.note(), row.picked() ? "On" : "Off", () -> pressed(row, press)), 10));
    }

    private static void pressed(CutscenesPage.Row row, Consumer<CutscenesPage.Change> press) {
        if (row.change() != null) press.accept(row.change());
    }
}
