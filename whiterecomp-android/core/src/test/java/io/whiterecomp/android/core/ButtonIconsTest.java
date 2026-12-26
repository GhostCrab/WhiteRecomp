// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: Better Button Icons as a Mod, and the lines of ff13.cfg it stands for.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ButtonIconsTest {
    private static final String BEFORE = "XRC_VK_DRIVER=turnip\n# mine\n";

    @TempDir Path dir;
    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig(BEFORE);

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir));
    }

    private Path install() throws IOException {
        Path folder = dir.resolve(ButtonIcons.FOLDER);
        for (String name : new String[] {"button_ps.dds", "button_xb.dds"}) {
            MadeUpButtonMod.write(folder.resolve(name), new byte[128 + MadeUpButtonMod.ICON_BYTES]);
        }
        return folder;
    }

    private void play() throws IOException {
        Mods.of(config, folders(), store, change -> "").writeLines(config);
    }

    @Test
    void withoutItsFileItNeedsItAndWritesNothing() throws IOException {
        ButtonIcons mod = new ButtonIcons(folders(), store);
        assertTrue(mod.needs().get().contains("Nexus"));
        assertFalse(mod.on());
        play();
        assertEquals(BEFORE, config.text);
    }

    @Test
    void importedItIsOnAndTheRuntimeIsGivenItsFolder() throws IOException {
        Path folder = install();
        ButtonIcons mod = new ButtonIcons(folders(), store);
        assertTrue(mod.on());
        assertFalse(mod.needs().isPresent());
        assertEquals(2 * (128 + MadeUpButtonMod.ICON_BYTES), mod.bytes());
        play();
        // (Xbox unless chosen otherwise: on the handhelds "Automatic" takes the built-in buttons for PlayStation ones)
        assertEquals(BEFORE + "XRC_BUTTON_ICONS=" + folder + "\nXRC_FORCE_BUTTONS=xb\n", config.text);
    }

    @Test
    void theChoiceOfButtonsIsOneMoreLine() throws IOException {
        install();
        ButtonIcons mod = new ButtonIcons(folders(), store);
        assertEquals(ButtonIcons.Buttons.XBOX, mod.choice());
        mod.choose(ButtonIcons.Buttons.PLAYSTATION);
        play();
        assertTrue(config.text.contains("XRC_FORCE_BUTTONS=ps\n"), config.text);
        mod.choose(ButtonIcons.Buttons.XBOX);
        play();
        assertTrue(config.text.contains("XRC_FORCE_BUTTONS=xb\n"), config.text);
        mod.choose(ButtonIcons.Buttons.AUTOMATIC);
        play();
        // (said, not left out: since v0.0.44 the Runtime on Android takes no line for the game's own pictures)
        assertTrue(config.text.contains("XRC_FORCE_BUTTONS=auto\n"), config.text);
    }

    @Test
    void switchedOffOrRemovedTheFileIsAsItWasBefore() throws IOException {
        install();
        ButtonIcons mod = new ButtonIcons(folders(), store);
        mod.choose(ButtonIcons.Buttons.XBOX);
        play();
        mod.setOn(false);
        play();
        assertEquals(BEFORE, config.text);
        mod.setOn(true);
        play();
        new ModImport(folders(), new ModImport.Device() {
            @Override
            public String busy() {
                return null;
            }

            @Override
            public long freeBytes(Path folder) {
                return -1;
            }

            @Override
            public boolean stopped() {
                return false;
            }

            @Override
            public boolean batteryLow() {
                return false;
            }

            @Override
            public void pause() {}
        }).remove(ButtonIcons.FOLDER);
        play();
        assertEquals(BEFORE, config.text);
    }

    @Test
    void aFolderThatIsNotWholeIsNotInUse() throws IOException {
        MadeUpButtonMod.write(dir.resolve(ButtonIcons.FOLDER).resolve("button_ps.dds"), new byte[128 + MadeUpButtonMod.ICON_BYTES]);
        MadeUpButtonMod.write(dir.resolve(ButtonIcons.FOLDER).resolve("button_xb.dds"), new byte[7]);
        assertFalse(new ButtonIcons(folders(), store).installed());
    }

    @Test
    void theModsPlaceIsOnTheGamesStorage() {
        java.util.List<String> apps = java.util.Arrays.asList("/storage/emulated/0/Android/data/p/files", "/storage/805E-20F5/Android/data/p/files");
        assertEquals("/storage/805E-20F5/Android/data/p/files/Mods",
                ModFolders.places("/storage/805E-20F5/FINAL FANTASY XIII", apps).get(0).toString().replace('\\', '/'));
        assertEquals("/storage/emulated/0/Android/data/p/files/Mods",
                ModFolders.places("/storage/emulated/0/Games/FFXIII", apps).get(0).toString().replace('\\', '/'));
        assertEquals(2, ModFolders.places("", apps).size());
    }
}
