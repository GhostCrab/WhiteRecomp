// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: with the Randomizer on, no failure at Play starts the game without it unasked, and the question warns about the Saves
// (spec story 17, tickets 58 and 63).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayFailureTest {
    @TempDir Path dir;

    private final ModsTest.FakeStore record = new ModsTest.FakeStore();
    private boolean unreadable;
    private final Mods.Store store = new Mods.Store() {
        @Override
        public String read() throws IOException {
            if (unreadable) throw new IOException("can't be read");
            return record.text;
        }

        @Override
        public void write(String text) {
            record.text = text;
        }
    };

    /** ff13.cfg on a storage that may be full. */
    private static final class Config implements OptionsTable.ConfigFile {
        String text;
        boolean full;

        Config(String text) {
            this.text = text;
        }

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String changed) throws IOException {
            if (full) throw new IOException("full");
            text = changed;
        }

        @Override
        public boolean gameRuns() {
            return false;
        }
    }

    private Mods mods() {
        return Mods.of(new FakeConfig(""), new ModFolders(List.of()), store, change -> "");
    }

    @Test
    void settingsThatCantBeWrittenStopARandomizedGame() throws IOException {
        record.text = "randomizer=1 0000ABCD enemyhp=2\n";
        assertTrue(RandomizerMod.isOn(store));
        Config config = new Config("A=1\n");
        config.full = true;
        Optional<Path> set = Optional.of(dir.resolve("changed-data"));
        assertFalse(mods().writeLinesForPlay(config, set, Set.of(), e -> {}));
        assertTrue(mods().writeLinesForPlay(config, set, Set.of(Randomizer.NAME), e -> {}), "the Player chose to play without it");

        config.full = false;
        assertTrue(mods().writeLinesForPlay(config, set, Set.of(), e -> {}));
        assertTrue(config.text.contains("XRC_MOD_DIR="), config.text);
        config.full = true;
        assertTrue(mods().writeLinesForPlay(config, set, Set.of(), e -> {}), "it says it already");
    }

    @Test
    void withoutTheRandomizerAGameStartsAsBefore() throws IOException {
        Config config = new Config("XRC_MOD_DIR=/gone\n");
        config.full = true;
        assertTrue(mods().writeLinesForPlay(config, Optional.empty(), Set.of(), e -> {}));
    }

    @Test
    void anUnreadableRecordStopsTheGameAndPlayingWithoutLeavesNoOldSetNamed() throws IOException {
        unreadable = true;
        Config config = new Config("A=1\nXRC_MOD_DIR=/last/run\n");
        assertFalse(mods().writeLinesForPlay(config, Optional.empty(), Set.of(), e -> {}));
        assertTrue(mods().writeLinesForPlay(config, Optional.empty(), Set.of(Randomizer.NAME), e -> {}));
        assertEquals("A=1\n", config.text);
    }

    private ModFiles files() {
        return new ModFiles(dir, rel -> dir.resolve(rel), ModFiles.sources(new FakeConfig(""), store, new Translations(new ModFolders(List.of()), store),
                new ModFolders(List.of())), folder -> -1);
    }

    @Test
    void aFailureThatNamesNoModWarnsAboutTheRandomizersSaves() {
        record.text = "randomizer=1 0000ABCD enemyhp=2\n";
        assertTrue(files().withoutWords((String) null).contains("don't go on in its saves"), files().withoutWords((String) null));
        record.text = "";
        assertEquals("", files().withoutWords((String) null));
        unreadable = true; // (whether it is on can't be told: it is warned of)
        assertTrue(files().withoutWords((String) null).contains("don't go on in its saves"));
    }
}
