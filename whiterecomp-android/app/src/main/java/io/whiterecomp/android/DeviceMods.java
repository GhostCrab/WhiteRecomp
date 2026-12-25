// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.Mods;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The device as the core's Mods need it: their folders on the storages, their record, and the Mods themselves. */
final class DeviceMods {
    private DeviceMods() {}

    static ModFolders folders(Context c) {
        List<String> apps = new ArrayList<>();
        for (File folder : c.getExternalFilesDirs(null)) { // (null: a card that is out)
            if (folder != null) apps.add(folder.getPath());
        }
        String game = GameFiles.look(new DeviceStorage(c)).folder();
        return new ModFolders(ModFolders.places(game, apps));
    }

    /** What the Player chose on the Mods page, in the App's private folder. */
    static Mods.Store store(Context c) {
        File file = new File(c.getFilesDir(), "mods.txt");
        return new Mods.Store() {
            @Override
            public String read() {
                return DeviceStorage.text(file);
            }

            @Override
            public void write(String text) throws IOException {
                DeviceStorage.write(file, text);
            }
        };
    }

    static Mods mods(Context c, RuntimeConfigFile config) {
        return Mods.of(config, folders(c), store(c));
    }

    /** Which other work of the App's is in the way of adding or removing a Mod now; null when none is. */
    static String busy(Context c, boolean importing) {
        return ModImport.inTheWay(GameProcess.runsOrStarts(c), BuildService.running(c) || PrepareService.status().running(),
                ShaderService.running(), Updates.status().stage() == Updates.Stage.INSTALLING,
                MoveService.status().running() || DownloadService.status().running(), importing, ModService.status().running());
    }
}
