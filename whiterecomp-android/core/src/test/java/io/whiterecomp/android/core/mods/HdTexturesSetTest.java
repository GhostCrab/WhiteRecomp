// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the changed set with HD Textures: made from their copies while they are on, made anew when they are switched.
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.HdFonts;
import io.whiterecomp.android.core.HdTextures;
import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.ModSource;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.OptionsTable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HdTexturesSetTest {
    @TempDir Path temp;

    private String chosen = "";
    private final Mods.Store record = new Mods.Store() {
        @Override
        public String read() {
            return chosen;
        }

        @Override
        public void write(String now) {
            chosen = now;
        }
    };

    private static final OptionsTable.ConfigFile AIRSHIP = new OptionsTable.ConfigFile() {
        @Override
        public String read() {
            return "XRC_AIRSHIP=1\n";
        }

        @Override
        public void write(String now) {}

        @Override
        public boolean gameRuns() {
            return false;
        }
    };

    private static ModImport.Device device(Path game) {
        return new ModImport.Device() {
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

            @Override
            public Path game() {
                return game;
            }
        };
    }

    @Test
    void theSetIsMadeFromTheCopiesWhileTheyAreOnAndAnewWhenTheyAreSwitched() throws IOException {
        Path game = MadeUpArchives.game(temp.resolve("card"), "u");
        byte[] other = new byte[9000];
        new Random(1).nextBytes(other);
        Path made = MadeUpArchives.game(temp.resolve("pc"), other, "u").resolve("white_data");
        Files.write(made.resolve("whiterecomp_hd.txt"), "region=u\nzones=1\nmodels=1\n".getBytes());
        ModFolders folders = new ModFolders(List.of(temp.resolve("mods")));
        HdTextures hd = new HdTextures(folders, record, new HdFonts(folders, record));
        try (ModSource source = ModSource.folder(made)) {
            ModImport imports = new ModImport(folders, device(game));
            imports.add(source, imports.look(source), (done, of) -> {});
        }
        hd.setOn(true);
        Path app = temp.resolve("app");
        ModFiles files = new ModFiles(app, ModFiles.in(game, hd::copy), Collections.singletonList(new SeventhArk(AIRSHIP)), folder -> 1L << 30);
        String data = "sys/white_imgu.win32.bin";

        files.make(Collections.emptySet(), (done, total) -> {});
        assertEquals(ModFiles.State.CURRENT, files.state(Collections.emptySet()));
        assertTrue(manifest(app).contains(data + " " + Files.size(made.resolve(data))), manifest(app));

        hd.setOn(false);
        assertEquals(ModFiles.State.TO_MAKE, files.state(Collections.emptySet()));
        files.make(Collections.emptySet(), (done, total) -> {});
        assertTrue(manifest(app).contains(data + " " + Files.size(game.resolve("white_data").resolve(data))), manifest(app));

        hd.setOn(true);
        assertEquals(ModFiles.State.TO_MAKE, files.state(Collections.emptySet()));
    }

    private static String manifest(Path app) throws IOException {
        return Files.readString(app.resolve(ModFiles.FOLDER).resolve(ModFiles.MANIFEST));
    }
}
