// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which storage HD Textures and HD Fonts and GUI go to, with the game's storage too small, in both orders, and with the card out.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HdStorageTest {
    private static final long PLENTY = 1L << 40;
    /** Room for HD Fonts, not for HD Textures. */
    private static final long SOME = ModImport.MARGIN_BYTES + 1000;

    @TempDir Path dir;

    private Path own, card, game;
    private long ownFree = PLENTY, cardFree = PLENTY;
    private boolean cardIn = true;
    private int stopAfter = Integer.MAX_VALUE, looks;
    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig("A=1\n");

    @BeforeEach
    void storages() throws IOException {
        own = dir.resolve("emulated/Mods");
        card = dir.resolve("card/Mods");
        game = MadeUpHd.game(dir.resolve("game"));
    }

    private ModFolders folders() {
        return new ModFolders(cardIn ? List.of(own, card) : List.of(own));
    }

    private ModImport imports() {
        ModImport imports = new ModImport(folders(), new ModImport.Device() {
            @Override
            public String busy() {
                return null;
            }

            @Override
            public long freeBytes(Path folder) {
                return folder.startsWith(card) ? cardFree : ownFree;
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

            @Override
            public Path game() {
                return game;
            }
        });
        imports.partEvery = 1000;
        return imports;
    }

    private Mods mods() {
        return Mods.of(config, folders(), store, change -> "");
    }

    private <T extends Mod> T mod(Class<T> type) {
        return type.cast(mods().all().stream().filter(type::isInstance).findFirst().orElseThrow(IllegalStateException::new));
    }

    private HdTextures textures() {
        return mod(HdTextures.class);
    }

    private HdFonts fonts() {
        return mod(HdFonts.class);
    }

    private Path texturesFolder() throws IOException {
        return MadeUpHd.write(dir.resolve("picked/textures"), MadeUpHd.folder(2000));
    }

    private static Map<String, byte[]> fontFiles() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("hd_textures/hash_database.txt", "0000000000000001 a\n".getBytes());
        files.put("hd_textures/a.dds", new byte[300]);
        return files;
    }

    private Path fontsFolder() throws IOException {
        return MadeUpHd.write(dir.resolve("picked/fonts"), fontFiles());
    }

    private ModImport.Found add(Path folder) throws IOException {
        try (ModSource source = ModSource.folder(folder)) {
            ModImport imports = imports();
            ModImport.Found found = imports.add(source, imports.look(source), (done, of) -> {});
            mods().added(found, false);
            mods().writeLines(config);
            return found;
        }
    }

    private String line(Path storage) {
        return "A=1\nXRC_HD_DIR=" + storage.resolve("hd") + "\n";
    }

    private ModImport.Found look(Path folder) throws IOException {
        try (ModSource source = ModSource.folder(folder)) {
            return imports().look(source);
        }
    }

    @Test
    void theGamesStorageIsTakenWhereItHasTheRoom() throws IOException {
        ModImport.Found found = look(texturesFolder());
        assertNull(imports().elsewhere(found));
        add(texturesFolder());
        assertEquals(line(own), config.text);
    }

    @Test
    void withoutTheRoomThereHdTexturesGoToTheCardAndTheQuestionSaysSo() throws IOException {
        ownFree = SOME;
        ModImport.Found found = look(texturesFolder());
        assertNull(imports().tooLittleSpace(found));
        assertTrue(imports().elsewhere(found).contains("goes to the SD card"), imports().elsewhere(found));
        add(texturesFolder());
        assertEquals(line(card), config.text);
        assertTrue(textures().on());
        assertFalse(Files.exists(own.resolve("hd")));
    }

    @Test
    void withoutTheRoomOnEitherItIsRefused() throws IOException {
        ownFree = cardFree = SOME;
        ModRefused refused = assertThrows(ModRefused.class, () -> add(texturesFolder()));
        assertTrue(refused.getMessage().contains("on either storage"), refused.getMessage());
        assertFalse(textures().installed());
    }

    @Test
    void hdFontsAddedAfterFollowTheTextures() throws IOException {
        ownFree = SOME;
        add(texturesFolder());
        ModImport.Found found = look(fontsFolder());
        assertTrue(imports().elsewhere(found).contains("beside HD Textures"));
        add(fontsFolder());
        assertEquals(line(card), config.text);
        assertTrue(textures().on() && fonts().on());
        assertTrue(Files.isRegularFile(card.resolve("hd/hd_textures/a.dds")));
        assertFalse(Files.exists(own.resolve("hd")));
    }

    @Test
    void hdFontsAreRefusedWhereTheTexturesStorageHasNoRoom() throws IOException {
        ownFree = SOME;
        add(texturesFolder());
        ownFree = PLENTY;
        cardFree = 0;
        ModRefused refused = assertThrows(ModRefused.class, () -> add(fontsFolder()));
        assertTrue(refused.getMessage().contains("Remove HD Textures first"), refused.getMessage());
        assertFalse(fonts().installed());
        assertEquals(line(card), config.text);
    }

    @Test
    void texturesThatDontFitBesideTheFontsAreRefusedWithTheWayThereAndTheWayWorks() throws IOException {
        add(fontsFolder());
        ownFree = SOME;
        ModRefused refused = assertThrows(ModRefused.class, () -> add(texturesFolder()));
        assertTrue(refused.getMessage().contains("Remove HD Fonts and GUI first, add HD Textures, then add HD Fonts and GUI again"),
                refused.getMessage());
        assertFalse(textures().installed());
        assertEquals(line(own), config.text);

        imports().remove(HdFonts.FOLDER);
        mods().removed(HdFonts.FOLDER);
        add(texturesFolder());
        add(fontsFolder());
        assertEquals(line(card), config.text);
    }

    @Test
    void texturesFollowTheFontsOntoTheStorageThatTheyAreOn() throws IOException {
        ownFree = SOME;
        add(texturesFolder());
        add(fontsFolder());
        imports().remove(HdTextures.FOLDER);
        mods().removed(HdTextures.FOLDER);
        ownFree = PLENTY;
        add(texturesFolder());
        assertEquals(line(card), config.text);
    }

    @Test
    void texturesThatBringTheFontsTakeThePlaceOfTheOnesElsewhere() throws IOException {
        add(fontsFolder());
        ownFree = SOME;
        Map<String, byte[]> both = MadeUpHd.folder(2000);
        both.putAll(fontFiles());
        add(MadeUpHd.write(dir.resolve("picked/both"), both));
        assertEquals(line(card), config.text);
        assertFalse(Files.exists(own.resolve("hd/hd_textures")));
        assertTrue(Files.isRegularFile(card.resolve("hd/hd_textures/a.dds")));
    }

    @Test
    void aBrokenOffImportGoesOnWhereItsPartIs() throws IOException {
        ownFree = SOME;
        Path folder = texturesFolder();
        for (int after = 1; textures().partBytes() == 0; after++) {
            stopAfter = after;
            looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(folder));
        }
        stopAfter = Integer.MAX_VALUE;
        ownFree = PLENTY;
        ModImport.Found found = look(folder);
        assertTrue(found.there() > 0);
        add(folder);
        assertEquals(line(card), config.text);
    }

    @Test
    void withTheCardOutTheGameStartsWithoutThemAndTheyAreSaidToBeAway() throws IOException {
        ownFree = SOME;
        add(texturesFolder());
        add(fontsFolder());
        assertEquals(Optional.empty(), textures().away());

        cardIn = false;
        mods().writeLines(config);
        assertEquals("A=1\n", config.text);
        assertFalse(textures().installed() || fonts().installed());
        assertEquals(Optional.of("the SD card"), textures().away());
        assertEquals(Optional.of("the SD card"), fonts().away());
        assertEquals(Optional.empty(), textures().copy("sys/white_imgu.win32.bin"));

        cardIn = true;
        mods().writeLines(config);
        assertEquals(line(card), config.text);
    }

    @Test
    void removedIsNotAway() throws IOException {
        ownFree = SOME;
        add(texturesFolder());
        imports().remove(HdTextures.FOLDER);
        mods().removed(HdTextures.FOLDER);
        cardIn = false;
        assertEquals(Optional.empty(), textures().away());
    }

    @Test
    void theRoomThatIsNamedIsThatOfTheStorageItGoesTo() throws IOException {
        ownFree = SOME;
        cardFree = PLENTY - 5;
        assertEquals(PLENTY - 5, imports().freeBytes(look(texturesFolder())));
        assertNotNull(look(texturesFolder()).at());
    }
}
