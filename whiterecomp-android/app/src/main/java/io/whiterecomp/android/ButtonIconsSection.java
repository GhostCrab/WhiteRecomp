// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import io.whiterecomp.android.core.ButtonIcons;
import java.io.IOException;
import java.util.List;

/** Better Button Icons' page: a Mod's from a file, and which buttons the game shows. */
final class ButtonIconsSection extends ImportedModSection {
    private final ButtonIcons icons;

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
    void rows(List<View> rows, String focus) throws IOException {
        ButtonIcons.Buttons now = icons.choice();
        ButtonIcons.Buttons[] all = ButtonIcons.Buttons.values();
        ButtonIcons.Buttons next = all[(now.ordinal() + 1) % all.length];
        rows.add(add(Ui.row(activity, "Buttons", "Automatic goes by the controller's name, which can be wrong.", now.label(), () -> change(() -> icons.choose(next), "Buttons")),
                "Buttons", focus, 8));
    }
}
