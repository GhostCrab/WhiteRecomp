// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import io.whiterecomp.android.core.ButtonIcons;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Better Button Icons' page: a Mod's from a file, and which buttons the game shows, picked from a list. */
final class ButtonIconsSection extends ImportedModSection {
    private static final String BUTTONS = "Buttons";

    private final ButtonIcons icons;
    private boolean picking; // (the list is shown)

    ButtonIconsSection(Activity activity, ButtonIcons icons, RuntimeConfigFile file, ModAdding adding) {
        super(activity, icons, file, adding);
        this.icons = icons;
    }

    @Override
    public String state() throws IOException {
        String state = super.state();
        return state.equals("On") ? "On: " + icons.choice().label() : state;
    }

    @Override
    public boolean back() {
        if (!picking) return false;
        picking = false;
        page(BUTTONS);
        return true;
    }

    @Override
    void rows(List<View> rows, String focus) throws IOException {
        rows.add(add(Ui.leads(Ui.row(activity, BUTTONS, "Which ones the game shows.", icons.choice().label(), this::pick), R.drawable.ic_chevron),
                BUTTONS, focus, 8));
    }

    private void pick() {
        ButtonIcons.Buttons now;
        try {
            now = icons.choice();
        } catch (IOException e) {
            page(BUTTONS); // (which says so)
            return;
        }
        picking = true;
        List<PickList.Choice> choices = new ArrayList<>();
        for (ButtonIcons.Buttons buttons : ButtonIcons.Buttons.values()) choices.add(new PickList.Choice(buttons.label(), buttons.note()));
        PickList.show(activity, pane(), BUTTONS, "", choices, now.ordinal(), place -> {
            picking = false;
            change(() -> icons.choose(ButtonIcons.Buttons.values()[place]), BUTTONS);
        });
    }
}
