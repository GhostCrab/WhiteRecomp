// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: a Mod told by what is in the file or folder, and put in its place, with made-up mods.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModImportTest {
    @TempDir Path dir;

    /** The device as the import sees it: what is in the way, how much is free, and a stop at a chosen moment. */
    private static final class FakeDevice implements ModImport.Device {
        String busy;
        long free = 1L << 40;
        int stopAfter = Integer.MAX_VALUE; // (how many looks before it is cut off)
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

    private final FakeDevice device = new FakeDevice();

    private ModImport imports() {
        return new ModImport(new ModFolders(Collections.singletonList(dir.resolve("mods"))), device);
    }

    private SeekableByteChannel file(byte[] bytes) throws IOException {
        return Files.newByteChannel(MadeUpButtonMod.write(dir.resolve("picked.bin"), bytes));
    }

    private Path icons(String name) {
        return dir.resolve("mods").resolve(ButtonIcons.FOLDER).resolve(name);
    }

    private void add(byte[] zip) throws IOException {
        try (ModSource source = ModSource.file(file(zip))) {
            imports().add(source, imports().look(source), (done, of) -> {});
        }
    }

    /** What the Player is told. */
    private String refusal(byte[] bytes) {
        return assertThrows(ModRefused.class, () -> add(bytes)).getMessage();
    }

    private void nothingIsThere() throws IOException {
        Path mods = dir.resolve("mods");
        if (!Files.exists(mods)) return;
        try (Stream<Path> left = Files.walk(mods)) {
            assertEquals(0, left.filter(Files::isRegularFile).count(), "something is left behind");
        }
        assertFalse(Files.exists(mods.resolve(ButtonIcons.FOLDER)));
    }

    @Test
    void theButtonModsIconsAreCutOutOfItsTwoFiles() throws IOException {
        add(MadeUpButtonMod.zip(MadeUpButtonMod.files()));
        byte[] dds = Files.readAllBytes(icons("button_ps.dds"));
        assertEquals(128 + MadeUpButtonMod.ICON_BYTES, dds.length);
        ByteBuffer header = ByteBuffer.wrap(dds).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0x20534444, header.getInt(0)); // "DDS "
        assertEquals(124, header.getInt(4));
        assertEquals(128, header.getInt(12));
        assertEquals(256, header.getInt(16));
        assertEquals(32, header.getInt(88));
        assertEquals(0x00ff0000, header.getInt(92));
        assertEquals(0xff000000, header.getInt(104));
        assertArrayEquals(MadeUpButtonMod.pixels(2), Arrays.copyOfRange(dds, 128, dds.length), "the PlayStation ones from .ps3");
        byte[] xbox = Files.readAllBytes(icons("button_xb.dds"));
        assertArrayEquals(MadeUpButtonMod.pixels(1), Arrays.copyOfRange(xbox, 128, xbox.length), "the Xbox ones from .360");
    }

    @Test
    void anUnpackedFolderDoesAsWellAsTheZip() throws IOException {
        for (Map.Entry<String, byte[]> entry : MadeUpButtonMod.files().entrySet()) {
            MadeUpButtonMod.write(dir.resolve("picked").resolve(entry.getKey()), entry.getValue());
        }
        try (ModSource source = ModSource.folder(dir.resolve("picked"))) {
            imports().add(source, imports().look(source), (done, of) -> {});
        }
        assertEquals(128 + MadeUpButtonMod.ICON_BYTES, Files.size(icons("button_xb.dds")));
    }

    @Test
    void itIsToldByWhatIsInItWhateverItIsCalled() throws IOException {
        Map<String, byte[]> renamed = new LinkedHashMap<>();
        renamed.put("x/SYSTEM.WIN32.PS3", MadeUpButtonMod.imgb(2));
        renamed.put("system.win32.360", MadeUpButtonMod.imgb(1));
        try (ModSource source = ModSource.file(file(MadeUpButtonMod.zip(renamed)))) {
            ModImport.Found found = imports().look(source);
            assertEquals("Better Button Icons", found.mod());
            assertEquals(2 * (128 + MadeUpButtonMod.ICON_BYTES), found.bytes());
        }
    }

    @Test
    void somethingElseGetsASentenceAboutWhatItIs() throws IOException {
        assertTrue(refusal("hello".getBytes()).contains("ZIP"), "no archive at all");
        assertTrue(refusal("Rar!\u001a\u0007\u0001\u0000 and so on".getBytes()).contains("RAR"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("a/b.txt", new byte[1]))).contains("isn't a mod"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("Data/XIII_Sculpting.bin", new byte[1]))).contains("Body Sculpting"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("Data/Lightning.txt", new byte[1], "Data/FFXIII_Alternate_Models.bin", new byte[1]))).contains("HD Models"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("Data/LoadHDEnemy.txt", new byte[1]))).contains("HD Project"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("x/whiterecomp_hd.txt", new byte[1]))).contains("HD Textures"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("x/hd_textures/hash_database.txt", new byte[1]))).contains("HD Fonts"));
        assertTrue(refusal(MadeUpButtonMod.zip(Map.of("x/whiterecomp_hd.txt", new byte[1]))).contains("HD Textures"));
        nothingIsThere();
    }

    @Test
    void anotherVersionOfTheButtonModIsRefused() throws IOException {
        Map<String, byte[]> other = MadeUpButtonMod.files();
        other.put(MadeUpButtonMod.TOP + "mod/prog/misc/system.win32.ps3", new byte[1000]);
        assertTrue(refusal(MadeUpButtonMod.zip(other)).contains("2.0"));
        nothingIsThere();
    }

    @Test
    void filesWithoutIconsWhereTheyBelongAreRefused() throws IOException {
        Map<String, byte[]> other = MadeUpButtonMod.files();
        other.put(MadeUpButtonMod.TOP + "mod/prog/misc/system.win32.360", new byte[MadeUpButtonMod.IMGB_BYTES]);
        refusal(MadeUpButtonMod.zip(other));
        nothingIsThere();
    }

    @Test
    void aZipCutShortIsNeverInUse() throws IOException {
        byte[] zip = MadeUpButtonMod.zip(MadeUpButtonMod.files());
        for (int length : new int[] {0, 10, zip.length / 2, zip.length - 30, zip.length - 1}) {
            refusal(Arrays.copyOf(zip, length));
            nothingIsThere();
        }
    }

    @Test
    void anImportCutOffAtAnyMomentLeavesNothingThatLooksWhole() throws IOException {
        byte[] zip = MadeUpButtonMod.zip(MadeUpButtonMod.files());
        for (int looks = 0; ; looks++) {
            device.stopAfter = looks;
            device.looks = 0;
            try {
                add(zip);
                break; // (it ran out of moments to be cut at)
            } catch (ModImport.Stopped e) {
                nothingIsThere();
            }
        }
        assertTrue(Files.exists(icons("button_ps.dds")));
    }

    @Test
    void whatAKilledImportLeftIsNeverInUseAndGoesWithTheNext() throws IOException {
        // (the process ended in the middle: the folder beside the place stays as it was)
        MadeUpButtonMod.write(dir.resolve("mods/button_icons.new/button_ps.dds"), new byte[5]);
        ButtonIcons mod = new ButtonIcons(new ModFolders(Collections.singletonList(dir.resolve("mods"))), new ModsTest.FakeStore());
        assertFalse(mod.installed());
        imports().sweep();
        assertFalse(Files.exists(dir.resolve("mods/button_icons.new")));
    }

    @Test
    void anImportAgainPutsTheNewOnesInPlace() throws IOException {
        add(MadeUpButtonMod.zip(MadeUpButtonMod.files()));
        Map<String, byte[]> other = MadeUpButtonMod.files();
        other.put(MadeUpButtonMod.TOP + "mod/prog/misc/system.win32.ps3", MadeUpButtonMod.imgb(9));
        add(MadeUpButtonMod.zip(other));
        byte[] dds = Files.readAllBytes(icons("button_ps.dds"));
        assertArrayEquals(MadeUpButtonMod.pixels(9), Arrays.copyOfRange(dds, 128, dds.length));
        assertFalse(Files.exists(dir.resolve("mods/button_icons.old")));
    }

    @Test
    void anImportAgainThatFailsKeepsTheOneThatWasThere() throws IOException {
        add(MadeUpButtonMod.zip(MadeUpButtonMod.files()));
        Map<String, byte[]> bad = MadeUpButtonMod.files();
        bad.put(MadeUpButtonMod.TOP + "mod/prog/misc/system.win32.ps3", new byte[MadeUpButtonMod.IMGB_BYTES]);
        refusal(MadeUpButtonMod.zip(bad));
        assertEquals(128 + MadeUpButtonMod.ICON_BYTES, Files.size(icons("button_ps.dds")));
    }

    @Test
    void removingTakesItOutOfEveryPlace() throws IOException {
        add(MadeUpButtonMod.zip(MadeUpButtonMod.files()));
        MadeUpButtonMod.write(dir.resolve("card/button_icons/button_ps.dds"), new byte[5]);
        new ModImport(new ModFolders(Arrays.asList(dir.resolve("mods"), dir.resolve("card"))), device).remove(ButtonIcons.FOLDER);
        nothingIsThere();
        assertFalse(Files.exists(dir.resolve("card/button_icons")));
    }

    @Test
    void nothingIsImportedOrRemovedBesideAGameOrOtherWork() throws IOException {
        byte[] zip = MadeUpButtonMod.zip(MadeUpButtonMod.files());
        device.busy = "The game runs.";
        assertEquals("The game runs.", refusal(zip));
        nothingIsThere();
        device.busy = null;
        add(zip);
        device.busy = "The game runs.";
        assertThrows(ModRefused.class, () -> imports().remove(ButtonIcons.FOLDER));
        assertTrue(Files.exists(icons("button_ps.dds")));
    }

    @Test
    void workThatBeganDuringTheImportKeepsItOutOfItsPlace() throws IOException {
        ModImport.Device starting = new ModImport.Device() {
            int asked;

            @Override
            public String busy() {
                return ++asked > 1 ? "A game started." : null;
            }

            @Override
            public long freeBytes(Path folder) {
                return 1L << 40;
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
        };
        ModImport late = new ModImport(new ModFolders(Collections.singletonList(dir.resolve("mods"))), starting);
        try (ModSource source = ModSource.file(file(MadeUpButtonMod.zip(MadeUpButtonMod.files())))) {
            ModImport.Found found = late.look(source);
            assertThrows(ModRefused.class, () -> late.add(source, found, (done, of) -> {}));
        }
        nothingIsThere();
    }

    @Test
    void withTooLittleRoomNothingIsWritten() throws IOException {
        device.free = 1000;
        assertTrue(refusal(MadeUpButtonMod.zip(MadeUpButtonMod.files())).contains("free"));
        nothingIsThere();
    }

    @Test
    void filesStoredWithoutPackingAreReadWhole() throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(bytes)) {
            for (Map.Entry<String, byte[]> file : MadeUpButtonMod.files().entrySet()) {
                java.util.zip.ZipEntry entry = new java.util.zip.ZipEntry(file.getKey());
                java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                crc.update(file.getValue());
                entry.setMethod(java.util.zip.ZipEntry.STORED);
                entry.setSize(file.getValue().length);
                entry.setCrc(crc.getValue());
                zip.putNextEntry(entry);
                zip.write(file.getValue());
            }
        }
        add(bytes.toByteArray());
        byte[] dds = Files.readAllBytes(icons("button_ps.dds"));
        assertArrayEquals(MadeUpButtonMod.pixels(2), Arrays.copyOfRange(dds, 128, dds.length));
    }

    @Test
    void theWorkThatShutsAnImportOutIsNamed() {
        assertEquals(null, ModImport.inTheWay(false, false, false, false, false, false, false));
        assertTrue(ModImport.inTheWay(true, true, true, true, true, true, false).contains("game"));
        assertTrue(ModImport.inTheWay(false, true, false, false, false, false, false).contains("Build"));
        assertTrue(ModImport.inTheWay(false, false, true, false, false, false, false).contains("Shaders"));
        assertTrue(ModImport.inTheWay(false, false, false, true, false, false, false).contains("update"));
        assertTrue(ModImport.inTheWay(false, false, false, false, true, false, false).contains("moved"));
        assertTrue(ModImport.inTheWay(false, false, false, false, false, true, false).contains("Mod"));
        assertTrue(ModImport.inTheWay(false, false, false, false, false, false, true).contains("files are being made"));
    }

    @Test
    void sizesAreSaidForSmallFilesToo() {
        assertEquals("0.3 MB", ModImport.size(262_400));
        assertEquals("430 MB", ModImport.size(430_000_000L));
        assertEquals("8.1 GB", ModImport.size(8_100_000_000L));
    }

    // ---- archives that try to get out

    /** A ZIP whose entry names are changed afterwards, byte for byte of the same length, in both its directories. */
    private static byte[] renamed(byte[] zip, String from, String to) {
        byte[] out = zip.clone();
        byte[] f = from.getBytes(), t = to.getBytes();
        assertEquals(f.length, t.length);
        for (int i = 0; i + f.length <= out.length; i++) {
            if (Arrays.equals(Arrays.copyOfRange(out, i, i + f.length), f)) System.arraycopy(t, 0, out, i, t.length);
        }
        return out;
    }

    @Test
    void anArchiveWithAWayOutIsRefusedWhole() throws IOException {
        String placeholder = "aaaaaaaa";
        Map<String, byte[]> files = MadeUpButtonMod.files();
        files.put(placeholder, new byte[1]);
        byte[] zip = MadeUpButtonMod.zip(files);
        for (String name : new String[] {"../../aa", "a/../../", "/abs/abs", "a\\..\\..a", "C:/aaaaa", "a/./aaaa"}) {
            assertTrue(refusal(renamed(zip, placeholder, name)).contains("not safe"), name);
            nothingIsThere();
        }
    }

    @Test
    void anArchiveWithALinkIsRefused() throws IOException {
        byte[] zip = MadeUpButtonMod.zip(MadeUpButtonMod.files());
        // (a link: Unix's file kind in the upper half of the central directory's external attributes, "made by" Unix)
        ByteBuffer z = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i + 46 <= zip.length; i++) {
            if (z.getInt(i) != 0x02014b50) continue;
            zip[i + 5] = 3;
            z.putInt(i + 38, 0120777 << 16);
        }
        assertTrue(refusal(zip).contains("not safe"));
        nothingIsThere();
    }

    @Test
    void aZipThatLiesAboutItsSizesWritesNoMoreThanWasChecked() throws IOException {
        byte[] zip = MadeUpButtonMod.zip(MadeUpButtonMod.files());
        // (the central directory says each entry is smaller than what it unpacks to; what is read is held against that)
        ByteBuffer z = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i + 46 <= zip.length; i++) {
            if (z.getInt(i) == 0x02014b50 && z.getInt(i + 24) == MadeUpButtonMod.IMGB_BYTES) z.putInt(i + 24, 100);
        }
        refusal(zip);
        nothingIsThere();
    }

    @Test
    void noFileIsWrittenOutsideItsPlaceOrBeyondItsSize() throws IOException {
        ModStaging staging = new ModStaging(dir.resolve("s"), 100, () -> {}, (done, of) -> {});
        for (String name : new String[] {"../x", "a/../../x", "/x", "a\\x", "c:x", "", "a//x"}) {
            assertThrows(ModRefused.class, () -> staging.write(name, new byte[1]), name);
        }
        staging.write("hd_textures/a.dds", new byte[60]);
        assertThrows(ModRefused.class, () -> staging.write("b", new byte[41]));
        assertFalse(Files.exists(dir.resolve("x")));
    }
}
