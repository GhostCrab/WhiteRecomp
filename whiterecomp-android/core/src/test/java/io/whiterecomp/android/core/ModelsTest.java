// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: HD Models+ and Body Sculpting, from made-up finished folders (MadeUpModels).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModelsTest {
    @TempDir Path dir;

    private int stopAfter = Integer.MAX_VALUE;
    private int looks;
    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig("A=1\n");

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir.resolve("mods")));
    }

    private ModImport imports() {
        return new ModImport(folders(), new ModImport.Device() {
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
                return ++looks > stopAfter;
            }

            @Override
            public boolean batteryLow() {
                return false;
            }

            @Override
            public void pause() {}
        });
    }

    private Mods mods() {
        return Mods.of(config, folders(), store, change -> "");
    }

    private ModelsMod mod(CharacterModels.Kind kind) {
        return new ModelsMod(kind, folders(), store);
    }

    private ModelsMod hd() {
        return mod(CharacterModels.Kind.HD_MODELS);
    }

    private ModelsMod sculpt() {
        return mod(CharacterModels.Kind.SCULPT);
    }

    private ModImport.Found add(Path folder) throws IOException {
        try (ModSource source = ModSource.folder(folder)) {
            ModImport imports = imports();
            ModImport.Found found = imports.look(source);
            imports.add(source, found, (done, of) -> {});
            mods().added(found, false);
            mods().writeLines(config);
            return found;
        }
    }

    private Path picked(String name, MadeUpModels.Folder folder) throws IOException {
        return folder.write(dir.resolve("picked").resolve(name));
    }

    private static Set<String> names(ModelsMod mod) throws IOException {
        return new TreeSet<>(mod.files().keySet());
    }

    private static Set<String> paths(String... models) {
        Set<String> paths = new TreeSet<>();
        for (String model : models) {
            paths.add(CharacterModels.path(model, "trb"));
            paths.add(CharacterModels.path(model, "imgb"));
        }
        return paths;
    }

    private MadeUpModels.Folder hdFolder() {
        return new MadeUpModels.Folder("hd").marker("lightning.txt", "Ultimate").marker("hope.txt", "High Quality\r\n").models("c201", "c001", "c204");
    }

    private MadeUpModels.Folder sculptFolder() {
        return new MadeUpModels.Folder("sculpt").marker("c201.txt", "55479555H").marker("c205.txt", "6542855").models("c201", "c001", "c205", "c005");
    }

    @Test
    void theFinishedCharactersAreNamedAndTaken() throws IOException {
        ModImport.Found found = add(picked("hdmodels/out", hdFolder()));

        assertEquals("HD Models+", found.mod());
        assertEquals("For Lightning, Hope.", found.about());
        assertTrue(hd().installed() && hd().on());
        assertEquals("Lightning, Hope", hd().characters());
        assertEquals(paths("c201", "c001", "c204"), names(hd()));
        assertArrayEquals(MadeUpModels.imgb("hd c201"), Files.readAllBytes(hd().files().get(CharacterModels.path("c201", "imgb"))));
        assertEquals("A=1\n", config.text, "they have no line of their own");
        assertFalse(sculpt().installed());
        assertFalse(Files.exists(dir.resolve("mods/hd_models/chr/pc/c201/bin/c201.win32.trb.z")), "the launcher's cache isn't taken");
    }

    @Test
    void whatAnEarlierChoiceLeftBehindIsNotTaken() throws IOException {
        // Hope: "High Quality" with the Ultimate's second model still there. Snow: files without a marker. Sazh: a marker's word that
        // the launcher doesn't write.
        MadeUpModels.Folder folder = new MadeUpModels.Folder("hd").marker("hope.txt", "High Quality").marker("sazh.txt", "Original")
                .marker("vanille.txt", "Nora Estheim").models("c204", "c004", "c202", "c203", "c205", "c005");
        add(picked("out", folder));

        assertEquals("Hope, Vanille", hd().characters());
        assertEquals(paths("c204", "c205"), names(hd()));
    }

    @Test
    void aChoiceThatMakesTwoModelsIsTakenWithBothAndACostumeSaysItsWeapons() throws IOException {
        MadeUpModels.Folder folder = new MadeUpModels.Folder("hd").marker("lightning.txt", "Serah Farron, weapon hidden")
                .marker("fang.txt", "Jihl Nabaat, weapon shown").marker("vanille.txt", "High Quality, Normal Hair").models("c201", "c001", "c206", "c006", "c205");
        add(picked("out", folder));

        assertEquals("Lightning, Fang", hd().characters(), "Vanille has no such choice");
        assertEquals(paths("c201", "c001", "c206"), names(hd()));
    }

    @Test
    void aCharacterWhoseFilesArentAllThereOrWholeIsLeftOutAndNamed() throws IOException {
        MadeUpModels.Folder folder = hdFolder().marker("sazh.txt", "Ultimate").marker("fang.txt", "High Quality").models("c203", "c206");
        folder.files.put(CharacterModels.path("c206", "trb"), Arrays.copyOf(folder.files.get(CharacterModels.path("c206", "trb")), 199));
        ModImport.Found found = add(picked("out", folder)); // (Sazh lacks c003)

        assertEquals("For Lightning, Hope. Not taken, since not finished: Sazh, Fang.", found.about());
        assertEquals(paths("c201", "c001", "c204"), names(hd()));
    }

    @Test
    void sculptingWantsBothModelsAndItsDigits() throws IOException {
        MadeUpModels.Folder folder = new MadeUpModels.Folder("sculpt").marker("c201.txt", "55479555H").marker("c205.txt", "65428551")
                .marker("c206.txt", "65495594").models("c201", "c001", "c205", "c005", "c206");
        ModImport.Found found = add(picked("sculpt/out", folder));

        assertEquals("Body Sculpting", found.mod());
        assertEquals("Lightning", sculpt().characters());
        assertEquals(paths("c201", "c001"), names(sculpt()));
    }

    @Test
    void nothingFinishedOrNoMarkerIsRefused() throws IOException {
        Path none = picked("none", new MadeUpModels.Folder("hd").marker("snow.txt", "High Quality").models("c204"));
        assertTrue(assertThrows(ModRefused.class, () -> add(none)).getMessage().contains("finished"));
        Path bare = picked("bare", new MadeUpModels.Folder("hd").models("c204"));
        assertTrue(assertThrows(ModRefused.class, () -> add(bare)).getMessage().contains("marker"));
        assertFalse(hd().installed() || sculpt().installed());
    }

    @Test
    void aFolderWithBothIsTakenAsBothAndTheLaunchersWorkingFilesAreNotTaken() throws IOException {
        Path data = dir.resolve("WhiteRecomp_data");
        hdFolder().write(data.resolve("hdmodels/out"));
        sculptFolder().write(data.resolve("sculpt/out"));
        // (the mod's own files, named like the markers, with no chr/ beside them)
        Files.createDirectories(data.resolve("mod_src/hdmodels/Data"));
        Files.writeString(data.resolve("mod_src/hdmodels/Data/Lightning.txt"), "Ultimate");

        ModImport.Found found = add(data);

        assertEquals("HD Models+", found.mod());
        assertEquals("For Lightning, Hope. Body Sculpting for Lightning, Vanille comes with it.", found.about());
        assertTrue(hd().on() && sculpt().on());
        assertEquals(paths("c201", "c001", "c204"), names(hd()));
        assertEquals(paths("c201", "c001", "c205", "c005"), names(sculpt()));
        assertFalse(Files.exists(dir.resolve("mods/hd_models/sculpt.brought")));
        assertEquals(sculptFolder().files.entrySet().stream().filter(f -> f.getKey().startsWith("chr/")).mapToLong(f -> f.getValue().length).sum(),
                sculpt().bytes());

        imports().remove(CharacterModels.Kind.HD_MODELS.folder);
        assertFalse(hd().installed());
        assertTrue(sculpt().on(), "the other stays");
    }

    @Test
    void cutOffAtAnyMomentNeitherIsInUse() throws IOException {
        Path data = dir.resolve("data");
        hdFolder().write(data.resolve("hdmodels/out"));
        sculptFolder().write(data.resolve("sculpt/out"));
        for (int after = 0; ; after++) {
            stopAfter = after;
            looks = 0;
            try {
                add(data);
                break;
            } catch (ModImport.Stopped e) {
                mods().writeLines(config);
                assertFalse(hd().installed() || sculpt().installed());
                assertTrue(hd().files().isEmpty() && sculpt().files().isEmpty());
            }
        }
        assertEquals(paths("c201", "c001", "c204"), names(hd()));
        assertEquals(paths("c201", "c001", "c205", "c005"), names(sculpt()));
    }
}
