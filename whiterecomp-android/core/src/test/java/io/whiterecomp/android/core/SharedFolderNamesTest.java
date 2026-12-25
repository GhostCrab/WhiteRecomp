// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.mods.ModFiles;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Shared storage on Android takes no notice of case: two folders of the App's folder there whose names differ in case alone are one folder.
 * A new folder of the App's adds its name here.
 */
class SharedFolderNamesTest {
    @Test
    void noTwoFoldersOfTheAppsSharedFolderAreOneToAndroid() {
        List<String> names = Arrays.asList(GameFiles.FOLDER, ModFolders.NAME, ModFiles.FOLDER, ModFiles.MAKING,
                CloudSync.SAVES.substring(0, CloudSync.SAVES.indexOf('/')), CloudSync.BACKUPS);
        Set<String> seen = new HashSet<>();
        for (String name : names) seen.add(name.toLowerCase(Locale.ROOT));
        assertEquals(names.size(), seen.size(), names.toString());
    }

    /** The folders inside "Mods": each imported Mod's, and "hd", which HD Fonts and HD Textures share. */
    @Test
    void noTwoFoldersOfTheImportedModsAreOneToAndroid() {
        List<String> names = Arrays.asList(ButtonIcons.FOLDER, "hd");
        Set<String> seen = new HashSet<>();
        for (String name : names) seen.add(name.toLowerCase(Locale.ROOT));
        assertEquals(names.size(), seen.size(), names.toString());
        assertEquals("hd", HdFonts.FOLDER.substring(0, HdFonts.FOLDER.indexOf('/')));
    }
}
