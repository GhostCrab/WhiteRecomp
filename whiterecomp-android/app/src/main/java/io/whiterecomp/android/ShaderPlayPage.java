// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;

/** What Play waits for while shaders are missing: their progress and "Skip and play". The Launcher starts the game when they are ready. */
final class ShaderPlayPage implements Page {
    private final View view;
    private final View firstFocus;

    ShaderPlayPage(Activity a, Runnable back, Runnable skip, Runnable again, Runnable ended) {
        LinearLayout column = Ui.column(a);
        Ui.below(column, Ui.headerWithBack(a, "Before you play", back), 0);
        LinearLayout card = Ui.below(column, Ui.card(a), 12);
        firstFocus = ShaderStepPart.show(card, "The game starts by itself when this is done.",
                "Much quicker with WhiteRecomp open. If you leave, this goes on, but the game doesn't start by itself.", "Skip and play", skip, again, ended);
        view = Ui.page(a, column);
    }

    @Override
    public View view() {
        return view;
    }

    @Override
    public View firstFocus() {
        return firstFocus;
    }
}
