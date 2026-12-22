// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.Home;

/** Where Home's button leads for an action this version of the App can't do yet: it says so, and goes back. */
final class LaterPage implements Page {
    private final View view;
    private final View ok;

    LaterPage(Activity a, Home.Action action, Runnable onBack) {
        LinearLayout column = Ui.column(a);
        Ui.below(column, Ui.headerWithBack(a, action.label, onBack), 0);
        LinearLayout card = Ui.below(column, Ui.card(a), 12);
        Ui.below(card, Ui.heading(a, "Not in this version yet"), 0);
        Ui.below(card, Ui.body(a, text(action)), 6);
        ok = Ui.below(card, Ui.control(a, 0, "OK", Ui.Kind.PRIMARY, onBack), 18);
        view = Ui.page(a, column);
    }

    private static String text(Home.Action action) {
        switch (action) {
            case SET_UP: return "The guided setup comes in a later version of WhiteRecomp.";
            case DOWNLOAD: return "Downloading the game from Steam comes in a later version of WhiteRecomp.";
            case BUILD: return "Building the game on this device comes in a later version of WhiteRecomp.";
            default: throw new IllegalArgumentException("nothing to wait for: " + action);
        }
    }

    @Override
    public View view() {
        return view;
    }

    @Override
    public View firstFocus() {
        return ok;
    }
}
