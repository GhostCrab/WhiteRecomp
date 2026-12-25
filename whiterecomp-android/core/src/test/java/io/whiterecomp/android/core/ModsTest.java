// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what the Mods write into ff13.cfg, with made-up Mods beside Hard Mode.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModsTest {
    private static final String BEFORE = "XRC_VK_DRIVER=turnip\nXRC_HARD=1,1,1,0,0,0,0,0\n# mine\n";

    /** A Mod that points the Runtime at a folder while it is on. */
    private static final class Folder implements Mod {
        final String key, path;
        boolean on;

        Folder(String key, String path) {
            this.key = key;
            this.path = path;
        }

        @Override
        public String name() {
            return path;
        }

        @Override
        public String summary() {
            return "";
        }

        @Override
        public boolean on() {
            return on;
        }

        @Override
        public List<String> keys() {
            return List.of(key);
        }

        @Override
        public Map<String, String> lines() {
            return on ? Map.of(key, path) : Map.of();
        }
    }

    /** The Mods' own record of what the Player chose, in memory. */
    static final class FakeStore implements Mods.Store {
        String text = "";

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String changed) {
            text = changed;
        }
    }

    @Test
    void aModWhoseFilesCantBePutInPlaceGivesNoLine() throws IOException {
        FakeConfig config = new FakeConfig("XRC_HD_DIR=/x/hd\n");
        Mod stuck = new Mod() {
            public String name() {
                return "Stuck";
            }

            public String summary() {
                return "";
            }

            public boolean on() {
                return true;
            }

            public void settle() throws IOException {
                throw new IOException("no");
            }

            public List<String> keys() {
                return List.of("XRC_HD_DIR");
            }

            public java.util.Map<String, String> lines() {
                return java.util.Map.of("XRC_HD_DIR", "/x/hd");
            }
        };
        org.junit.jupiter.api.Assertions.assertThrows(IOException.class, () -> new Mods(List.of(stuck)).writeLines(config));
        assertEquals("", config.text);
    }

    @Test
    void theModsOfTheAppInThePagesOrder() throws IOException {
        List<Mod> mods = Mods.of(new FakeConfig(""), new ModFolders(List.of()), new FakeStore(), change -> "").all();
        assertEquals(List.of("Hard Mode", "Randomizer", "Better Button Icons", "HD Fonts and GUI", "Translation packs", "HD Textures", "HD Models+", "Body Sculpting"), mods.stream().map(Mod::name).collect(java.util.stream.Collectors.toList()));
        assertTrue(mods.get(0).needs().isEmpty());
    }

    @Test
    void thePagesGroupsHoldEachModOnce() throws IOException {
        Mods mods = Mods.of(new FakeConfig(""), new ModFolders(List.of()), new FakeStore(), change -> "");
        List<String> names = new java.util.ArrayList<>();
        for (Mod.Group group : Mod.Group.values()) {
            for (Mod mod : mods.in(group)) {
                names.add(mod.name());
                assertEquals(group != Mod.Group.READY, mod.needs().isPresent(), mod.name());
            }
        }
        assertEquals(mods.all().stream().map(Mod::name).collect(java.util.stream.Collectors.toList()), names);
    }

    @Test
    void hardModeAloneLeavesTheFileAsItIs() throws IOException {
        FakeConfig config = new FakeConfig(BEFORE);
        assertTrue(Mods.of(config, new ModFolders(List.of()), new FakeStore(), change -> "").writeLines(config));
        assertEquals(BEFORE, config.text);
        assertEquals(0, config.writes);
    }

    @Test
    void aModSwitchedOnAndOffLeavesTheFileExactlyAsItWas() throws IOException {
        for (String before : new String[] {BEFORE, "", "A=1\r\nB=2\r\n"}) {
            FakeConfig config = new FakeConfig(before);
            Folder icons = new Folder("XRC_BUTTON_ICONS", "/x/icons");
            Mods mods = new Mods(List.of(icons));
            icons.on = true;
            mods.writeLines(config);
            assertTrue(config.text.contains("XRC_BUTTON_ICONS=/x/icons"), config.text);
            icons.on = false;
            mods.writeLines(config);
            assertEquals(before, config.text, "as it was: " + before);
        }
    }

    @Test
    void aKeyThatTwoModsShareStaysWhileOneOfThemIsOn() throws IOException {
        FakeConfig config = new FakeConfig("");
        Folder fonts = new Folder("XRC_HD_DIR", "/x/hd"), textures = new Folder("XRC_HD_DIR", "/x/hd");
        Mods mods = new Mods(List.of(fonts, textures));
        fonts.on = true;
        mods.writeLines(config);
        assertEquals("XRC_HD_DIR=/x/hd\n", config.text);
    }

    @Test
    void nothingIsWrittenWhileAGameRuns() throws IOException {
        FakeConfig config = new FakeConfig("");
        config.gameRuns = true;
        Folder icons = new Folder("XRC_BUTTON_ICONS", "/x/icons");
        icons.on = true;
        assertFalse(new Mods(List.of(icons)).writeLines(config));
        assertEquals(0, config.writes);
    }
}
