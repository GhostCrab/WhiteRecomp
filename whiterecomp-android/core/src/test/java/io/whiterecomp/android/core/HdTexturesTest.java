// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: HD Textures, from a made-up folder for a made-up game (MadeUpHd).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import io.whiterecomp.android.core.files.Folders;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HdTexturesTest {
    private static final String KEY = "XRC_HD_DIR=";

    @TempDir Path dir;

    private static final class Device implements ModImport.Device {
        String busy;
        long free = 1L << 40;
        int stopAfter = Integer.MAX_VALUE;
        int looks;
        Path game;
        boolean moves;

        @Override
        public boolean moves() {
            return moves;
        }

        @Override
        public String busy() {
            return busy;
        }

        @Override
        public long freeBytes(Path folder) {
            return free;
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
    }

    private final Device device = new Device();
    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig("A=1\n");
    private final List<String> read = new ArrayList<>(); // (the files of the picked folder that were opened)
    private long readBytes;

    @BeforeEach
    void aGame() throws IOException {
        device.game = MadeUpHd.game(dir.resolve("card"));
    }

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir.resolve("mods")));
    }

    private ModImport imports() {
        ModImport imports = new ModImport(folders(), device);
        imports.partEvery = 1000;
        return imports;
    }

    private Mods mods() {
        return Mods.of(config, folders(), store, change -> "");
    }

    @SuppressWarnings("unchecked")
    private <T extends Mod> T mod(Class<T> type) {
        return (T) mods().all().stream().filter(type::isInstance).findFirst().orElseThrow();
    }

    private HdTextures hd() {
        return mod(HdTextures.class);
    }

    private HdFonts fonts() {
        return mod(HdFonts.class);
    }

    private Path at(String rel) {
        return dir.resolve("mods").resolve(rel);
    }

    /** The folder as picked, counting what is read of it. */
    private ModSource picked(Path folder) throws IOException {
        ModSource source = ModSource.folder(folder);
        return new ModSource() {
            @Override
            public List<Item> items() throws IOException {
                return source.items();
            }

            @Override
            public InputStream open(Item item) throws IOException {
                read.add(item.path());
                return new FilterInputStream(source.open(item)) {
                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        int n = super.read(b, off, len);
                        if (n > 0) readBytes += n;
                        return n;
                    }
                };
            }

            @Override
            public void close() {}
        };
    }

    private Path source(Map<String, byte[]> files) throws IOException {
        Path at = dir.resolve("picked/white_data_hd");
        if (Files.exists(at)) Folders.delete(at);
        return MadeUpHd.write(at, files);
    }

    private ModImport.Found add(Path folder) throws IOException {
        try (ModSource source = picked(folder)) {
            ModImport imports = imports();
            ModImport.Found found = imports.look(source);
            imports.add(source, found, (done, of) -> {});
            mods().added(found, false);
            mods().writeLines(config);
            return found;
        }
    }

    private String refusal(Map<String, byte[]> files) throws IOException {
        Path at = source(files);
        ModRefused refused = assertThrows(ModRefused.class, () -> add(at));
        assertFalse(hd().installed());
        assertFalse(Files.exists(at("hd/sys")));
        return refused.getMessage();
    }

    private static Map<String, String> sums(Path folder) throws IOException {
        Map<String, String> sums = new TreeMap<>();
        for (Path file : Folders.walk(folder)) {
            if (Files.isRegularFile(file)) {
                sums.put(folder.relativize(file).toString(), Arrays.hashCode(Files.readAllBytes(file)) + " " + Files.getLastModifiedTime(file));
            }
        }
        return sums;
    }

    private void assertInPlace(Map<String, byte[]> files, String under) throws IOException {
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            if (file.getKey().startsWith("sys/") || file.getKey().startsWith("zone/")) {
                assertArrayEquals(file.getValue(), Files.readAllBytes(at(under).resolve(file.getKey())), file.getKey());
            }
        }
    }

    @Test
    void theFolderIsTakenWholeAndTheRuntimeIsGivenTheFolderAbove() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(5000);
        ModImport.Found found = add(source(files));

        assertEquals("HD Textures", found.mod());
        assertTrue(hd().installed() && hd().on());
        assertInPlace(files, "hd");
        assertEquals("A=1\n" + KEY + at("hd") + "\n", config.text);
        assertEquals("u", hd().region());
        long data = files.entrySet().stream().filter(f -> f.getKey().contains("/")).mapToLong(f -> f.getValue().length).sum();
        assertEquals(data, hd().bytes());
        // (the launcher's marker names a path of the PC, which isn't kept)
        for (Path file : Folders.walk(at("hd"))) {
            if (Files.isRegularFile(file)) assertFalse(new String(Files.readAllBytes(file)).contains("zip_path"), file.toString());
        }
        assertEquals(Optional.of(at("hd/sys/white_imgu.win32.bin")), hd().copy("sys/white_imgu.win32.bin"));
        assertEquals(Optional.empty(), hd().copy("sys/white_imgc.win32.bin"));
    }

    @Test
    void aFolderThatCanBeRenamedIsMovedWithNoRoomAskedFor() throws IOException {
        Map<String, byte[]> files = withFonts();
        Path folder = source(files);
        device.moves = true;
        device.free = 0;
        try (ModSource source = ModSource.folder(folder)) {
            ModImport imports = imports();
            ModImport.Found found = imports.look(source);
            assertTrue(found.moves());
            assertEquals(null, imports.tooLittleSpace(found));
            found = imports.add(source, found, (done, of) -> {});
            assertTrue(found.moves());
            assertTrue(mods().added(found, false).contains("moved"));
            mods().writeLines(config);
        }
        assertFalse(Files.exists(folder));
        assertTrue(hd().on() && fonts().on());
        assertInPlace(files, "hd");
        assertEquals(319, fonts().bytes());
        assertEquals("A=1\n" + KEY + at("hd") + "\n", config.text);
    }

    @Test
    void aFolderWithMoreInItThanTheLauncherPutsThereIsCopied() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(2000);
        files.put("holiday.jpg", new byte[10]);
        Path folder = source(files);
        device.moves = true;
        add(folder);
        assertInPlace(files, "hd");
        assertTrue(Files.exists(folder.resolve("holiday.jpg")) && Files.exists(folder.resolve("sys/white_imgu.win32.bin")));
        try (var left = Files.list(folder)) {
            assertEquals(4, left.count(), "nothing was written into it");
        }
    }

    @Test
    void theGameAndThePickedFolderAreOnlyRead() throws IOException {
        Path folder = source(MadeUpHd.folder(5000));
        Map<String, String> game = sums(device.game), picked = sums(folder);

        add(folder);
        hd().setOn(false);
        imports().remove(HdTextures.FOLDER);

        assertEquals(game, sums(device.game));
        assertEquals(picked, sums(folder));
    }

    @Test
    void switchedOffOrRemovedTheFileIsAsItWasAndNothingLiesWhereTheGameLooks() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(5000);
        add(source(files));

        hd().setOn(false);
        mods().writeLines(config);
        assertEquals("A=1\n", config.text);
        assertFalse(Files.exists(at("hd/sys")));
        assertFalse(Files.exists(at("hd/zone")));
        assertEquals(Optional.empty(), hd().copy("sys/white_imgu.win32.bin"));
        assertInPlace(files, "hd/textures");

        hd().setOn(true);
        mods().writeLines(config);
        assertInPlace(files, "hd");

        imports().remove(HdTextures.FOLDER);
        mods().writeLines(config);
        assertEquals("A=1\n", config.text);
        assertFalse(hd().installed());
        assertFalse(Files.exists(at("hd")), "the room is given back");
    }

    @Test
    void cutOffAtAnyMomentItIsNeverInUseAndGoingOnEndsWithTheSameFiles() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(1500);
        Path folder = source(files);
        long before = 0;
        for (int looks = 0; ; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            try {
                add(folder);
                break;
            } catch (ModImport.Stopped e) {
                assertFalse(hd().installed());
                assertFalse(Files.exists(at("hd/sys")), "never where the game looks");
                assertFalse(Files.exists(at("hd/zone")));
                mods().writeLines(config);
                assertEquals("A=1\n", config.text);
                long part = hd().partBytes();
                assertTrue(part >= before, "what was noted stays: " + part + " after " + before);
                before = part;
            }
            assertTrue(looks < 2000, "going on gets nowhere");
        }
        assertInPlace(files, "hd");
    }

    @Test
    void goingOnStartsInsideALargeFileAndNotAgainAtItsStart() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(300_000);
        Path folder = source(files);
        int looks = 0;
        do {
            device.stopAfter = ++looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(folder));
        } while (hd().partBytes() < 200_000);
        long there = hd().partBytes();
        // (what was written after the last part that was noted isn't trusted)
        for (Path file : Folders.walk(at("hd/textures.new"))) {
            byte[] whole = files.get(at("hd/textures.new").relativize(file).toString().replace('\\', '/'));
            if (Files.isRegularFile(file) && whole != null && Files.size(file) < whole.length) {
                Files.write(file, new byte[] {42, 42, 42}, java.nio.file.StandardOpenOption.APPEND);
            }
        }
        readBytes = 0;
        device.stopAfter = Integer.MAX_VALUE;
        ModImport.Found found = add(folder);

        assertEquals(there, found.there());
        assertInPlace(files, "hd");
        long all = files.values().stream().mapToLong(b -> b.length).sum();
        // (the lists are read once more to be held against the game's)
        assertTrue(readBytes < all - there + 300_000 / 2, "read " + readBytes + " of " + all + " with " + there + " there");
    }

    @Test
    void anImportCutOffKeepsTheOneThatIsInPlace() throws IOException {
        Map<String, byte[]> first = MadeUpHd.folder(2000);
        add(source(first));
        Path other = source(MadeUpHd.folder(2500));
        for (int looks = 0; looks < 6; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(other));
            mods().writeLines(config);
            assertTrue(hd().installed() && hd().on());
            assertInPlace(first, "hd");
        }
        device.stopAfter = Integer.MAX_VALUE;
        add(other);
        assertInPlace(MadeUpHd.folder(2500), "hd");
        assertFalse(Files.exists(at("hd/textures/sys")));
        assertFalse(Files.exists(at("hd/textures.old")));
    }

    @Test
    void aMoveCutBetweenTwoPartsIsMendedBeforeTheFileNamesTheFolder() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(2000);
        add(source(files));

        Files.move(at("hd/zone"), at("hd/textures/zone")); // (cut while being switched on)
        mods().writeLines(config);
        assertInPlace(files, "hd");

        hd().setOn(false);
        Files.move(at("hd/textures/zone"), at("hd/zone")); // (cut while being switched off)
        mods().writeLines(config);
        assertFalse(Files.exists(at("hd/zone")));
        assertEquals("A=1\n", config.text);

        hd().setOn(true);
        Files.delete(at("hd/textures/.whiterecomp")); // (a removal cut off before its files were gone)
        mods().writeLines(config);
        assertFalse(Files.exists(at("hd/sys")));
        assertFalse(Files.exists(at("hd/zone")));
        assertEquals("A=1\n", config.text);
    }

    @Test
    void aFolderThatIsNotFinishedOrHasAWrongSizeIsRefused() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(2000);
        Map<String, byte[]> noMarker = new LinkedHashMap<>(files);
        noMarker.remove("whiterecomp_hd.txt");
        assertTrue(refusal(noMarker).contains("isn't a mod"));
        Map<String, byte[]> cutMarker = new LinkedHashMap<>(files);
        cutMarker.put("whiterecomp_hd.txt", "# made up\nzip=a.zip\n".getBytes());
        assertTrue(refusal(cutMarker).contains("isn't finished"));
        for (String name : files.keySet()) {
            if (name.equals("whiterecomp_hd.txt")) continue;
            Map<String, byte[]> missing = new LinkedHashMap<>(files);
            missing.remove(name);
            assertTrue(refusal(missing).contains("isn't finished"), name + " missing");
            Map<String, byte[]> cut = new LinkedHashMap<>(files);
            cut.put(name, Arrays.copyOf(files.get(name), files.get(name).length - 1));
            assertTrue(refusal(cut).contains("isn't finished"), name + " cut short");
            Map<String, byte[]> longer = new LinkedHashMap<>(files);
            longer.put(name, Arrays.copyOf(files.get(name), files.get(name).length + 2048));
            if (name.startsWith("sys/white_") || name.startsWith("zone/")) {
                assertTrue(refusal(longer).contains("isn't finished"), name + " too long");
            }
        }
    }

    @Test
    void texturesOfAnotherGameAreRefused() throws IOException {
        Map<String, byte[]> other = MadeUpHd.files("u", 2000, "z002", "z009");
        other.put("whiterecomp_hd.txt", MadeUpHd.marker("u", 2));
        assertTrue(refusal(other).contains("another version"));

        Map<String, byte[]> japanese = MadeUpHd.files("c", 2000, "z002");
        japanese.put("whiterecomp_hd.txt", MadeUpHd.marker("c", 1));
        assertTrue(refusal(japanese).contains("Japanese"));

        device.game = null;
        assertTrue(refusal(MadeUpHd.folder(2000)).contains("Add the game first"));
    }

    @Test
    void theRoomIsCheckedForTheWholeCopyBesideThePickedFolder() throws IOException {
        Path folder = source(MadeUpHd.folder(2000));
        long bytes;
        try (ModSource source = picked(folder)) {
            bytes = imports().look(source).bytes();
        }
        device.free = bytes + ModImport.MARGIN_BYTES - 1;
        assertTrue(assertThrows(ModRefused.class, () -> add(folder)).getMessage().contains("free"));
        device.free++;
        add(folder);
    }

    @Test
    void besideAGameNothingIsTaken() throws IOException {
        Path folder = source(MadeUpHd.folder(2000));
        device.busy = "A game runs.";
        assertThrows(ModRefused.class, () -> add(folder));
        assertFalse(Files.exists(at("hd")));
    }

    private Map<String, byte[]> withFonts() throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(2000);
        files.put("hd_textures/hash_database.txt", "0000000000000001 a\n".getBytes());
        files.put("hd_textures/a.dds", new byte[300]);
        files.put("whiterecomp_hd_gui.txt", "files=2\n".getBytes());
        return files;
    }

    @Test
    void aFolderWithHdFontsInItIsTakenAsBothAndEachSwitchesAlone() throws IOException {
        Map<String, byte[]> files = withFonts();
        fonts().setOn(false);
        ModImport.Found found = add(source(files));

        assertEquals("HD Textures", found.mod());
        assertTrue(hd().on() && fonts().on());
        assertEquals(319, fonts().bytes());
        assertTrue(Files.isRegularFile(at("hd/hd_textures/a.dds")));
        String line = "A=1\n" + KEY + at("hd") + "\n";
        assertEquals(line, config.text);

        // HD Fonts off: the folder is still named, for the textures, and the fonts aren't where the Runtime looks
        fonts().setOn(false);
        mods().writeLines(config);
        assertEquals(line, config.text);
        assertFalse(Files.exists(at("hd/hd_textures")));
        assertTrue(fonts().installed());
        assertInPlace(files, "hd");

        // HD Textures off, HD Fonts on: the other way round
        fonts().setOn(true);
        hd().setOn(false);
        mods().writeLines(config);
        assertEquals(line, config.text);
        assertFalse(Files.exists(at("hd/sys")));
        assertTrue(Files.isRegularFile(at("hd/hd_textures/a.dds")));

        fonts().setOn(false);
        mods().writeLines(config);
        assertEquals("A=1\n", config.text);
    }

    @Test
    void removingOneOfTheTwoLeavesTheOther() throws IOException {
        add(source(withFonts()));
        fonts().setOn(false); // (aside)
        imports().remove(HdFonts.FOLDER);
        mods().writeLines(config);
        assertFalse(fonts().installed());
        assertTrue(hd().on());
        assertEquals(List.of(), Folders.walk(at("hd")).stream().filter(p -> p.toString().contains("hd_textures")).collect(java.util.stream.Collectors.toList()));

        add(source(withFonts()));
        imports().remove(HdTextures.FOLDER);
        mods().writeLines(config);
        assertTrue(fonts().on());
        assertFalse(Files.exists(at("hd/sys")));
        assertTrue(Files.isRegularFile(at("hd/hd_textures/a.dds")));
    }

    @Test
    void theVoicesAreWarnedOfWhereTheyDiffer() throws IOException {
        add(source(MadeUpHd.folder(2000)));
        assertEquals(Optional.empty(), hd().warning(config, device.game));
        for (String japanese : new String[] {"XRC_VOICE=japanese\n", "XRC_VOICE=jp\n", "XRC_GAME_ARGS=-VoiceJPMode\n"}) {
            assertTrue(hd().warning(new FakeConfig(japanese), device.game).orElseThrow().contains("English voices"), japanese);
        }
        assertEquals(Optional.empty(), hd().warning(new FakeConfig("XRC_VOICE=english\nXRC_GAME_ARGS=-VoiceJPMode\n"), device.game));
        Files.delete(device.game.resolve("white_data/sys/filelistu.win32.bin"));
        assertEquals("c", HdTextures.gameVoice(config, device.game));
    }

    @Test
    void hdFontsLeftOnAnotherStorageAreSaidAndNotTaken() throws IOException {
        add(source(MadeUpHd.folder(2000)));
        Path other = dir.resolve("other");
        Files.createDirectories(other.resolve("hd/hd_textures"));
        Files.write(other.resolve("hd/hd_textures/.whiterecomp"), "bytes=1\n".getBytes());
        Files.write(other.resolve("hd/hd_textures/hash_database.txt"), new byte[1]);
        ModFolders both = new ModFolders(List.of(dir.resolve("mods"), other));
        Mods mods = Mods.of(config, both, store, change -> "");
        mods.writeLines(config);

        assertEquals("A=1\n" + KEY + at("hd") + "\n", config.text);
        HdTextures textures = (HdTextures) mods.all().stream().filter(HdTextures.class::isInstance).findFirst().orElseThrow();
        assertTrue(textures.warning(config, device.game).orElseThrow().contains("other storage"));
    }

    @Test
    void aFolderInWhiteRecompModsIsOffered() throws IOException {
        Path top = dir.resolve("card");
        assertEquals(Optional.empty(), HdTextures.offered(List.of(top)));
        Path folder = MadeUpHd.write(top.resolve("WhiteRecomp Mods/white_data_hd"), MadeUpHd.folder(100));
        assertEquals(Optional.of(folder), HdTextures.offered(List.of(dir.resolve("none"), top)));
        Files.delete(folder.resolve("whiterecomp_hd.txt"));
        assertEquals(Optional.empty(), HdTextures.offered(List.of(top)));
        Files.write(top.resolve("WhiteRecomp Mods/whiterecomp_hd.txt"), new byte[0]);
        assertEquals(Optional.of(top.resolve("WhiteRecomp Mods")), HdTextures.offered(List.of(top)));
    }
}
