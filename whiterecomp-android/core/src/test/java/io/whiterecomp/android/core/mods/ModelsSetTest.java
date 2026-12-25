// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: character models in the changed set, on a made-up game whose archive of the models has the characters'.
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CharacterModels;
import io.whiterecomp.android.core.MadeUpModels;
import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.ModSource;
import io.whiterecomp.android.core.ModelsMod;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.archive.GameArchive;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModelsSetTest {
    private static final Set<String> ALL = Collections.emptySet();

    @TempDir Path temp;
    private Path game, app;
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

    private ModFolders folders() {
        return new ModFolders(List.of(temp.resolve("mods")));
    }

    private ModelsMod mod(CharacterModels.Kind kind) {
        return new ModelsMod(kind, folders(), record);
    }

    /** A game whose archive of the models holds these characters' files; {@code mark} is in each content. */
    private static Path game(Path at, String mark) throws IOException {
        Path sys = Files.createDirectories(at.resolve("white_data/sys"));
        Map<String, byte[]> models = new LinkedHashMap<>();
        for (String m : new String[] {"c201", "c001", "c202", "c204", "c205", "c005"}) {
            for (String x : new String[] {"trb", "imgb"}) {
                models.put(CharacterModels.path(m, x), (mark + " " + m + " " + x).getBytes(StandardCharsets.US_ASCII));
            }
        }
        MadeUpArchives.Archive scr = MadeUpArchives.archive(models, 3);
        MadeUpArchives.Archive img = MadeUpArchives.archive(Map.of("db/a.bin", new byte[10]), 2);
        Files.write(sys.resolve("filelist_scru.win32.bin"), scr.list());
        Files.write(sys.resolve("white_scru.win32.bin"), scr.data());
        Files.write(sys.resolve("filelistu.win32.bin"), img.list());
        Files.write(sys.resolve("white_imgu.win32.bin"), img.data());
        return at;
    }

    @BeforeEach
    void aGameAndBothMods() throws IOException {
        game = game(temp.resolve("game"), "own");
        app = temp.resolve("app");
        add(new MadeUpModels.Folder("hd").marker("lightning.txt", "Ultimate").marker("hope.txt", "High Quality").models("c201", "c001", "c204"));
        add(new MadeUpModels.Folder("sculpt").marker("c201.txt", "55479555H").models("c201", "c001"));
        mod(CharacterModels.Kind.HD_MODELS).setOn(true);
        mod(CharacterModels.Kind.SCULPT).setOn(true);
    }

    private int added;

    private void add(MadeUpModels.Folder folder) throws IOException {
        Path at = folder.write(temp.resolve("picked" + added++));
        ModImport imports = new ModImport(folders(), new ModImport.Device() {
            @Override
            public String busy() {
                return null;
            }

            @Override
            public long freeBytes(Path f) {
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
        });
        try (ModSource source = ModSource.folder(at)) {
            imports.add(source, imports.look(source), (done, of) -> {});
        }
    }

    private ModFiles files(ModFiles.GameData data) {
        return new ModFiles(app, data, Arrays.asList(new ModelsSource(mod(CharacterModels.Kind.SCULPT)),
                new ModelsSource(mod(CharacterModels.Kind.HD_MODELS))), folder -> 1L << 30);
    }

    /** A file of the archive of the models as the Runtime reads it with the set; a .trb's content as far as its name goes. */
    private String read(ModFiles.GameData data, String model, String extension) throws IOException {
        Path set = app.resolve("changed-data");
        try (GameArchive archive = GameArchive.open(Files.readAllBytes(set.resolve("sys/filelist_scru.win32.bin")),
                data.file("sys/white_scru.win32.bin"), set.resolve("sys/white_scru.win32.bin.xrcext"))) {
            String path = CharacterModels.path(model, extension);
            byte[] content = archive.read(archive.entries().stream().filter(e -> e.path().equals(path)).findFirst().orElseThrow());
            if (content.length == 200) return new String(content, 24, 40, StandardCharsets.US_ASCII).replace("\0", "");
            return new String(content, StandardCharsets.US_ASCII);
        }
    }

    @Test
    void bodySculptingsComeBeforeHdModelsForTheSameCharacter() throws IOException {
        ModFiles files = files(ModFiles.in(game));
        files.make(ALL, (done, of) -> {});

        assertEquals("sculpt c201", read(ModFiles.in(game), "c201", "trb"));
        assertEquals("picture of sculpt c001", read(ModFiles.in(game), "c001", "imgb"));
        assertEquals("hd c204", read(ModFiles.in(game), "c204", "trb"));
        assertEquals("own c202 trb", read(ModFiles.in(game), "c202", "trb"));
        assertEquals(List.of("sys/white_scru.win32.bin"), files.archives());
    }

    @Test
    void oneSwitchedOffLeavesTheOtherAndTheSetIsMadeAnew() throws IOException {
        ModFiles files = files(ModFiles.in(game));
        files.make(ALL, (done, of) -> {});
        assertEquals(ModFiles.State.CURRENT, files.state(ALL));

        mod(CharacterModels.Kind.SCULPT).setOn(false);
        assertEquals(ModFiles.State.TO_MAKE, files.state(ALL));
        files.make(ALL, (done, of) -> {});
        assertEquals("hd c201", read(ModFiles.in(game), "c201", "trb"));

        mod(CharacterModels.Kind.SCULPT).setOn(true);
        mod(CharacterModels.Kind.HD_MODELS).setOn(false);
        files.make(ALL, (done, of) -> {});
        assertEquals("sculpt c201", read(ModFiles.in(game), "c201", "trb"));
        assertEquals("own c204 trb", read(ModFiles.in(game), "c204", "trb"));

        mod(CharacterModels.Kind.SCULPT).setOn(false);
        assertEquals(ModFiles.State.TO_REMOVE, files.state(ALL));
    }

    @Test
    void theyAreLaidOnHdTexturesCopyOfTheArchiveWhereThereIsOne() throws IOException {
        Path hd = game(temp.resolve("hd"), "sharper and longer");
        ModFiles.GameData data = ModFiles.in(game, rel -> Optional.of(hd.resolve("white_data").resolve(rel)).filter(Files::isRegularFile));
        files(ModFiles.in(game)).make(ALL, (done, of) -> {});
        ModFiles onHd = files(data);
        assertEquals(ModFiles.State.TO_MAKE, onHd.state(ALL), "made anew when HD Textures are switched");
        onHd.make(ALL, (done, of) -> {});
        assertEquals("sharper and longer c202 trb", read(data, "c202", "trb"));
        assertEquals("sculpt c201", read(data, "c201", "trb"));
        String manifest = Files.readString(app.resolve("changed-data/xrc_mods.txt"));
        assertTrue(manifest.contains(" " + Files.size(hd.resolve("white_data/sys/white_scru.win32.bin"))), manifest);
        assertFalse(manifest.contains("white_imgu"));
    }
}
