// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.view.View;
import io.whiterecomp.android.core.CharacterModels;
import io.whiterecomp.android.core.ModelsMod;
import java.io.IOException;
import java.util.List;

/** The page of HD Models+ or Body Sculpting: how to bring it from the PC, and once it is here, whose models it has. */
final class ModelsSection extends FromPcSection {
    private static final String CHARACTERS = "Characters";

    private final ModelsMod mod;

    ModelsSection(Activity activity, ModelsMod mod, RuntimeConfigFile file, ModAdding adding, Runnable receive) {
        super(activity, mod, file, adding, receive);
        this.mod = mod;
    }

    private boolean hd() {
        return mod.kind() == CharacterModels.Kind.HD_MODELS;
    }

    @Override
    String make() {
        return "It needs the mod from Nexus, which this opens. Pick each character's " + (hd() ? "model" : "shape") + " there, then press \u201cApply\u201d.";
    }

    @Override
    String folder() {
        return "\u201c" + (hd() ? "hdmodels" : "sculpt") + "\\out\u201d in WhiteRecomp_data on the PC.";
    }

    @Override
    void rows(List<View> rows, String focus) throws IOException {
        rows.add(add(Ui.fact(activity, CHARACTERS, mod.characters() + ". To change one, make it on the PC and bring it here again."), CHARACTERS, focus, 8));
    }
}
