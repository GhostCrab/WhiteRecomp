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
final class HdTexturesSection extends FromPcSection {
    private final HdTextures textures;
    private final ModAdding adding;
    private final RuntimeConfigFile file;

    HdTexturesSection(Activity activity, HdTextures textures, RuntimeConfigFile file, ModAdding adding, Runnable receive) {
        super(activity, textures, file, adding, receive);
        this.textures = textures;
        this.file = file;
        this.adding = adding;
    }

    @Override
    String make() {
        return "It needs the HD Project from Nexus, which this opens.";
    }

    @Override
    String folder() {
        return "\u201cwhite_data_hd\u201d in the game's folder on the PC, or \u201chd\u201d in WhiteRecomp_data.";
    }

    @Override
    String more() {
        return "A copied folder takes its own 12.5 GB beside the mod's, until you delete it. With \u201cAll files\u201d access, one on an SD card is "
                + "moved in instead. Where the storage that the game is on hasn't the room, the mod goes to the other one. One in a folder \u201c" + HdTextures.OFFERED + "\u201d, at the top of the storage or the card, is found by itself.";
    }

    @Override
    boolean offer(List<View> rows, String focus) {
        Optional<Path> found = HdTextures.offered(tops());
        if (!found.isPresent()) return false;
        String label = "Add the one in \u201c" + HdTextures.OFFERED + "\u201d";
        rows.add(add(Ui.control(activity, 0, label, Ui.Kind.PRIMARY, () -> adding.look(Uri.fromFile(found.get().toFile()), true)),
                label, focus, 8));
        return true;
    }

    @Override
    void rows(List<View> rows, String focus) throws IOException {
        Optional<String> warning = textures.warning(file, DeviceMods.game(activity));
        if (!warning.isPresent()) return;
        Ui.below(Ui.below(pane(), Ui.inset(activity), 8), Ui.warning(activity, warning.get()), 0);
    }

    private List<Path> tops() {
        DeviceStorage storage = new DeviceStorage(activity);
        List<Path> tops = new ArrayList<>();
        tops.add(Paths.get(storage.sharedStorage()));
        for (StorageChoice.Card card : storage.cards()) tops.add(Paths.get(card.folder()));
        return tops;
    }
}
