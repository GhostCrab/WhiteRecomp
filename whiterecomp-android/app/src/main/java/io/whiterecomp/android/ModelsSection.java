// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import io.whiterecomp.android.core.CharacterModels;
import io.whiterecomp.android.core.ModelsMod;
import java.io.IOException;
import java.util.List;

/** The page of HD Models+ or Body Sculpting: which folder to bring from the PC, and once it is here, whose models it has. */
final class ModelsSection extends ImportedModSection {
    private final ModelsMod mod;
    private final ModAdding adding;

    ModelsSection(Activity activity, ModelsMod mod, RuntimeConfigFile file, ModAdding adding) {
        super(activity, mod, file, adding);
        this.mod = mod;
        this.adding = adding;
    }

    @Override
    void missing(List<android.view.View> rows, String focus) throws IOException {
        if (ImportService.adding().equals(mod.name()) || mod.partBytes() > 0) {
            super.missing(rows, focus);
            return;
        }
        boolean hd = mod.kind() == CharacterModels.Kind.HD_MODELS;
        Ui.below(pane(), Ui.section(activity, "How to get it"), 18);
        Ui.below(pane(), Ui.body(activity, "1. On a PC, in WhiteRecomp for Windows: Features & Mods, " + mod.name() + ". Pick "
                + (hd ? "each character's model" : "each character's shape") + " there, and press Apply."), 6);
        Ui.below(pane(), Ui.body(activity, "2. Copy the folder \u201c" + (hd ? "hdmodels" : "sculpt") + "\\out\u201d from the launcher's data folder "
                + "(WhiteRecomp_data) to this device, by USB, a card or the network."), 6);
        Ui.below(pane(), Ui.body(activity, "3. Add that folder here. To change a model or a shape, do it on the PC and add the folder again."), 6);
        rows.add(add(Ui.leads(Ui.row(activity, "Add the folder", "Pick the \u201cout\u201d folder that you copied.", "", adding::ask),
                R.drawable.ic_chevron), "Add the folder", focus, 14));
    }

    @Override
    void rows(List<android.view.View> rows, String focus) throws IOException {
        Ui.below(pane(), Ui.body(activity, "Characters: " + mod.characters() + ". Which model or shape each has is chosen on the PC."), 10);
    }
}
