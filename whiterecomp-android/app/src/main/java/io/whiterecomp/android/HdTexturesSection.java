// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.net.Uri;
import android.view.View;
import io.whiterecomp.android.core.HdTextures;
import io.whiterecomp.android.core.StorageChoice;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * HD Textures' page: how to make them on a PC, the launcher's folder in "WhiteRecomp Mods" where Android shows one, and, once they are
 * here, the warning about the voices.
 */
final class HdTexturesSection extends ImportedModSection {
    private static final String[] STEPS = {
        "1. On a PC, in WhiteRecomp for Windows: Features & Mods, HD Textures, and give it the HD Project's download.",
        "2. Copy the folder it made to this device, by USB, a card or the network. It is \u201cwhite_data_hd\u201d in the game's folder "
                + "(or \u201chd\u201d in the launcher's data folder), about 12.5 GB.",
        "3. Add the folder here. One put into \u201cWhiteRecomp Mods\u201d at the top of the storage or the card is offered by itself, if "
                + "Android lets WhiteRecomp see it.",
        "With \u201cAll files\u201d access, a folder that is on an SD card already can be moved into WhiteRecomp and needs no more room. "
                + "Else a copy is made, and there have to be 12.5 GB free beside your folder: 25 GB in all, until you delete yours."
    };

    private final HdTextures textures;
    private final ModAdding adding;
    private final RuntimeConfigFile file;

    HdTexturesSection(Activity activity, HdTextures textures, RuntimeConfigFile file, ModAdding adding) {
        super(activity, textures, file, adding);
        this.textures = textures;
        this.file = file;
        this.adding = adding;
    }

    @Override
    void missing(List<View> rows, String focus) throws IOException {
        if (ImportService.adding().equals(textures.name())) {
            super.missing(rows, focus);
            return;
        }
        if (textures.partBytes() > 0) {
            super.missing(rows, focus);
            offer(rows, focus, 14);
            return;
        }
        Ui.below(pane(), Ui.section(activity, "How to get it"), 18);
        for (String step : STEPS) Ui.below(pane(), Ui.body(activity, step), 6);
        boolean offered = offer(rows, focus, 14);
        rows.add(add(Ui.leads(Ui.row(activity, "Add the folder", "Pick the folder that was made on the PC.", "", adding::ask),
                R.drawable.ic_chevron), "Add the folder", focus, offered ? 8 : 14));
    }

    /** The button for a folder found in "WhiteRecomp Mods"; false when there is none to be seen. */
    private boolean offer(List<View> rows, String focus, int gap) {
        Optional<Path> found = HdTextures.offered(tops());
        if (!found.isPresent()) return false;
        String label = "Add the one in \u201c" + HdTextures.OFFERED + "\u201d";
        rows.add(add(Ui.control(activity, 0, label, Ui.Kind.PRIMARY, () -> adding.look(Uri.fromFile(found.get().toFile()), true)),
                label, focus, gap));
        return true;
    }

    @Override
    void rows(List<View> rows, String focus) throws IOException {
        Optional<String> warning = textures.warning(file, DeviceMods.game(activity));
        if (warning.isPresent()) Ui.below(pane(), Ui.warning(activity, warning.get()), 8);
    }

    private List<Path> tops() {
        DeviceStorage storage = new DeviceStorage(activity);
        List<Path> tops = new ArrayList<>();
        tops.add(Paths.get(storage.sharedStorage()));
        for (StorageChoice.Card card : storage.cards()) tops.add(Paths.get(card.folder()));
        return tops;
    }
}
