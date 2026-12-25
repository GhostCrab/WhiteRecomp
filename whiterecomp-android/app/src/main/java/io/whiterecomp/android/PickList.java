// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** A list on a Mod's page to pick one from, in place of the page: what is asked, a line about it, and each choice with its own line. */
final class PickList {
    /** @param note what it means; empty for none */
    record Choice(String label, String note) {}

    private PickList() {}

    /**
     * @param picked the place of the one that holds now, which gets the controller's focus
     * @param onPick told the place of the one pressed, also when it is the same
     */
    static void show(Activity a, LinearLayout pane, String heading, String about, List<Choice> choices, int picked, IntConsumer onPick) {
        pane.removeAllViews();
        Ui.below(pane, Ui.heading(a, heading), 0);
        if (!about.isEmpty()) Ui.below(pane, Ui.body(a, about), 6);
        List<View> controls = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) {
            int place = i;
            Choice choice = choices.get(i);
            controls.add(Ui.below(pane, Ui.choice(a, choice.label(), choice.note(), i == picked, () -> onPick.accept(place)), i == 0 ? 12 : 4));
        }
        Ui.chain(controls);
        controls.get(picked).requestFocus();
    }
}
