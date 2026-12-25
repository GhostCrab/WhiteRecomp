// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: HD Fonts and GUI, from a made-up archive or folder, with made-up pictures.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.rar.MadeUpRar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HdFontsTest {
    private static final String TOP = "hd_textures/";

    @TempDir Path dir;

    private static final class Device implements ModImport.Device {
        String busy;
        long free = 1L << 40;
        int stopAfter = Integer.MAX_VALUE;
        int looks;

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
    }

    private final Device device = new Device();
    private final ModsTest.FakeStore store = new ModsTest.FakeStore();

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir.resolve("mods")));
    }

    private ModImport imports() {
        return new ModImport(folders(), device);
    }

    private HdFonts fonts() {
        return new HdFonts(folders(), store);
    }

    private Path textures(String name) {
        return dir.resolve("mods/hd/hd_textures").resolve(name);
    }

    private static byte[] picture(int shade, int size) {
        byte[] b = new byte[size];
        Arrays.fill(b, (byte) shade);
        return b;
    }

    /** The files of the archive: a database, pictures in folders of their own, and what isn't for the handheld. */
    private static Map<String, byte[]> files(int version) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("version.dll", picture(9, 10));
        files.put("README.txt", picture(9, 10));
        files.put(TOP + "hash_database.txt", ("0000000000000001 gui/a\n# " + version).getBytes());
        files.put(TOP + "gui/a.dds", picture(version, 1000));
        files.put(TOP + "gui/b.dds", picture(version + 1, 2000));
        files.put(TOP + "c.dds", picture(version + 2, 3000));
        return files;
    }

    private Path picked(byte[] bytes) throws IOException {
        return MadeUpButtonMod.write(dir.resolve("picked.bin"), bytes);
    }

    private ModImport.Found add(byte[] archive) throws IOException {
        try (ModSource source = ModSource.file(Files.newByteChannel(picked(archive)))) {
            ModImport.Found found = imports().look(source);
            imports().add(source, found, (done, of) -> {});
            return found;
        }
    }

    private static long bytesOf(int version) {
        return files(version).entrySet().stream().filter(e -> e.getKey().startsWith(TOP)).mapToLong(e -> e.getValue().length).sum();
    }

    @Test
    void aFolderSpelledInTwoWaysIsTakenWhole() throws IOException {
        Map<String, byte[]> files = files(1);
        files.put("HD_Textures/gui/other.dds", picture(5, 100));

        add(MadeUpButtonMod.zip(files));

        assertArrayEquals(picture(5, 100), Files.readAllBytes(textures("gui/other.dds")));
    }

    @Test
    void aFileNamedAsTheImportsRecordInAnyCaseIsRefused() throws IOException {
        Map<String, byte[]> files = files(1);
        files.put(TOP + ".DONE", picture(5, 100));

        assertThrows(ModRefused.class, () -> add(MadeUpButtonMod.zip(files)));
    }

    @Test
    void theArchivesTexturesGoBesideTheGameAndNothingElseOfIt() throws IOException {
        ModImport.Found found = add(MadeUpRar.of(files(1)));
        assertEquals("HD Fonts and GUI", found.mod());
        assertEquals(bytesOf(1), found.bytes());
        assertArrayEquals(picture(2, 2000), Files.readAllBytes(textures("gui/b.dds")));
        assertFalse(Files.exists(textures("../version.dll")));
        assertTrue(fonts().installed());
        assertTrue(fonts().on());
        assertEquals(bytesOf(1), fonts().bytes());
        assertFalse(Files.exists(dir.resolve("mods/hd/hd_textures.new")));
    }

    @Test
    void aFolderOrAZipOfItDoesAsWell() throws IOException {
        for (Map.Entry<String, byte[]> e : files(1).entrySet()) {
            MadeUpButtonMod.write(dir.resolve("unpacked/x").resolve(e.getKey()), e.getValue());
        }
        try (ModSource source = ModSource.folder(dir.resolve("unpacked"))) {
            imports().add(source, imports().look(source), (done, of) -> {});
        }
        assertArrayEquals(picture(1, 1000), Files.readAllBytes(textures("gui/a.dds")));
        imports().remove(HdFonts.FOLDER);
        add(MadeUpButtonMod.zip(files(1)));
        assertTrue(fonts().installed());
    }

    @Test
    void theRuntimeIsGivenTheFolderAboveAndSwitchedOffNothing() throws IOException {
        add(MadeUpRar.of(files(1)));
        OptionsTableTest.FakeConfig config = new OptionsTableTest.FakeConfig("A=1\n");
        Mods mods = Mods.of(config, folders(), store, change -> "");
        mods.writeLines(config);
        assertEquals("A=1\nXRC_HD_DIR=" + dir.resolve("mods/hd") + "\n", config.text);
        fonts().setOn(false);
        mods.writeLines(config);
        assertEquals("A=1\n", config.text);
        fonts().setOn(true);
        mods.writeLines(config);
        imports().remove(HdFonts.FOLDER);
        mods.writeLines(config);
        assertEquals("A=1\n", config.text);
    }

    @Test
    void cutOffAtAnyMomentItIsNeverInUseAndGoingOnTakesOnlyWhatIsMissing() throws IOException {
        byte[] archive = MadeUpRar.of(files(1));
        long before = 0;
        for (int looks = 0; ; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            try {
                add(archive);
                break;
            } catch (ModImport.Stopped e) {
                assertFalse(fonts().installed());
                assertFalse(Files.exists(textures("hash_database.txt")), "never in its place");
                long part = fonts().partBytes();
                assertTrue(part >= before, "what was whole stays: " + part);
                before = part;
            }
        }
        assertTrue(fonts().installed());
    }

    @Test
    void goingOnWritesNoFileThatIsWholeAlready() throws IOException {
        byte[] archive = MadeUpRar.of(files(1));
        for (int looks = 0; fonts().partBytes() == 0; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(archive));
        }
        Path part = dir.resolve("mods/hd/hd_textures.new");
        Path whole = Files.exists(part.resolve("hash_database.txt")) ? part.resolve("hash_database.txt") : part.resolve("gui/a.dds");
        Files.setLastModifiedTime(whole, java.nio.file.attribute.FileTime.fromMillis(1000));
        long there = fonts().partBytes();
        device.stopAfter = Integer.MAX_VALUE;
        ModImport.Found found = add(archive);
        assertEquals(there, found.there());
        assertEquals(1000, Files.getLastModifiedTime(textures(part.relativize(whole).toString())).toMillis());
    }

    @Test
    void aFileThatIsShorterThanItsRecordOrNeverRecordedIsMadeAgain() throws IOException {
        byte[] archive = MadeUpRar.of(files(1));
        for (int looks = 0; fonts().partBytes() < 1000; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(archive));
        }
        Path part = dir.resolve("mods/hd/hd_textures.new");
        // (a power cut: the database's bytes are gone, and a picture was half written and never recorded)
        Files.write(part.resolve("hash_database.txt"), new byte[1]);
        MadeUpButtonMod.write(part.resolve("c.dds"), new byte[7]);
        device.stopAfter = Integer.MAX_VALUE;
        add(archive);
        assertArrayEquals(picture(3, 3000), Files.readAllBytes(textures("c.dds")));
        assertArrayEquals(files(1).get(TOP + "hash_database.txt"), Files.readAllBytes(textures("hash_database.txt")));
    }

    @Test
    void anArchiveOfAnotherVersionIsNotMixedIn() throws IOException {
        for (int looks = 0; fonts().partBytes() < 1000; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(MadeUpRar.of(files(1))));
        }
        device.stopAfter = Integer.MAX_VALUE;
        ModImport.Found found = add(MadeUpRar.of(files(5)));
        assertEquals(0, found.there());
        assertArrayEquals(picture(5, 1000), Files.readAllBytes(textures("gui/a.dds")));
        assertArrayEquals(picture(6, 2000), Files.readAllBytes(textures("gui/b.dds")));
    }

    @Test
    void anotherVersionReplacesTheInstalledOneWholeAndKeepsItWhileItFails() throws IOException {
        add(MadeUpRar.of(files(1)));
        device.stopAfter = 1;
        device.looks = 0;
        assertThrows(ModImport.Stopped.class, () -> add(MadeUpRar.of(files(5))));
        assertTrue(fonts().installed());
        assertArrayEquals(picture(1, 1000), Files.readAllBytes(textures("gui/a.dds")));
        device.stopAfter = Integer.MAX_VALUE;
        add(MadeUpRar.of(files(5)));
        assertArrayEquals(picture(5, 1000), Files.readAllBytes(textures("gui/a.dds")));
        assertFalse(Files.exists(dir.resolve("mods/hd/hd_textures.old")));
    }

    @Test
    void theRestOfTheSharedFolderIsLeftAlone() throws IOException {
        MadeUpButtonMod.write(dir.resolve("mods/hd/sys/white.bin"), new byte[3]);
        add(MadeUpRar.of(files(1)));
        imports().remove(HdFonts.FOLDER);
        assertTrue(Files.exists(dir.resolve("mods/hd/sys/white.bin")));
        assertFalse(Files.exists(textures("hash_database.txt")));
    }

    @Test
    void theRoomIsCheckedWithWhatIsThereCounted() throws IOException {
        byte[] archive = MadeUpRar.of(files(1));
        device.free = ModImport.MARGIN_BYTES + bytesOf(1) - 1;
        assertTrue(assertThrows(ModRefused.class, () -> add(archive)).getMessage().contains("free"));
        assertFalse(Files.exists(dir.resolve("mods/hd")));
        try (ModSource source = ModSource.file(Files.newByteChannel(picked(archive)))) { // (the question before says so already, and by the same count)
            ModImport.Found found = imports().look(source);
            assertTrue(imports().tooLittleSpace(found).contains("HD Fonts and GUI"));
            device.free++;
            assertNull(imports().tooLittleSpace(found));
        }
        device.free = 1L << 40;
        for (int looks = 0; fonts().partBytes() < 1000; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(archive));
        }
        device.stopAfter = Integer.MAX_VALUE;
        device.free = ModImport.MARGIN_BYTES + bytesOf(1) - fonts().partBytes();
        add(archive);
        assertTrue(fonts().installed());
    }

    @Test
    void aPartIsRemovedOnAsking() throws IOException {
        for (int looks = 0; fonts().partBytes() == 0; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            assertThrows(ModImport.Stopped.class, () -> add(MadeUpRar.of(files(1))));
        }
        imports().remove(HdFonts.FOLDER);
        assertEquals(0, fonts().partBytes());
    }

    @Test
    void aBrokenFileInTheArchiveIsNeverInUse() throws IOException {
        byte[] archive = MadeUpRar.of(files(1));
        // (the last picture's bytes are changed: its checksum in the archive no longer fits)
        for (int i = archive.length - 20; i > archive.length - 2000; i--) {
            if (archive[i] == 3 && archive[i - 1] == 3) {
                archive[i] = 4;
                break;
            }
        }
        assertTrue(assertThrows(ModRefused.class, () -> add(archive)).getMessage().contains("damaged"));
        assertFalse(fonts().installed());
        add(MadeUpRar.of(files(1)));
        assertArrayEquals(picture(3, 3000), Files.readAllBytes(textures("c.dds")));
    }

    @Test
    void namesThatAreOneOnTheHandheldOrLeadOutAreRefused() throws IOException {
        Map<String, byte[]> twice = files(1);
        twice.put(TOP + "GUI/A.dds", new byte[1]);
        assertThrows(ModRefused.class, () -> add(MadeUpRar.of(twice)));
        Map<String, byte[]> file = files(1);
        file.put(TOP + "c.dds/inner", new byte[1]);
        assertThrows(ModRefused.class, () -> add(MadeUpRar.of(file)));
        Map<String, byte[]> out = files(1);
        out.put(TOP + "../../x", new byte[1]);
        assertThrows(ModRefused.class, () -> add(MadeUpRar.of(out)));
        Map<String, byte[]> line = files(1);
        line.put(TOP + "a\nb.dds", new byte[1]);
        assertThrows(ModRefused.class, () -> add(MadeUpRar.of(line)));
        assertFalse(Files.exists(dir.resolve("x")));
        assertFalse(fonts().installed());
    }

    @Test
    void anImportCutInTheMiddleOfItsSwapIsMendedByTheNext() throws IOException {
        add(MadeUpRar.of(files(1)));
        Files.move(dir.resolve("mods/hd/hd_textures"), dir.resolve("mods/hd/hd_textures.old"));
        assertFalse(fonts().installed());
        add(MadeUpRar.of(files(5)));
        assertArrayEquals(picture(5, 1000), Files.readAllBytes(textures("gui/a.dds")));
        assertFalse(Files.exists(dir.resolve("mods/hd/hd_textures.old")));
    }
}
