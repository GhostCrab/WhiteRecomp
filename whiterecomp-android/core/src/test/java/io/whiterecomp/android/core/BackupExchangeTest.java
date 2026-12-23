// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: Backups exported to a picked folder and imported from one, the folder a made-up one that does what Android's documents do.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.PickedFolder.Trouble;
import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveBackups.Why;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BackupExchangeTest {
    private static final long NOON = 1_766_491_200_000L;
    private static final long HOUR = 3_600_000;
    private static final String FIRST = "ff13-00.dat";
    private static final String THIRD = "ff13-02.dat";

    @TempDir Path storage;
    private long now = NOON;
    private Device here;
    private Device other;
    private final Folder folder = new Folder();

    /** A device with the App on it. */
    private final class Device {
        final Path own;
        final Path saves;
        final Path runtimes;
        final SaveBackups backups;
        final BackupExchange exchange;

        /** @param lasting where Backups outlive an uninstall; null for a device without such a folder */
        Device(Path app, SaveBackups.Lasting lasting) throws IOException {
            own = app.resolve("save-backups");
            saves = Files.createDirectories(app.resolve("game/save"));
            runtimes = Files.createDirectories(app.resolve("game/save_cloud_backup"));
            backups = new SaveBackups(own, lasting, saves, () -> now, (save, bytes, fileTime) -> fileTime);
            exchange = new BackupExchange(backups);
        }

        Backup keeps(Why why, String save, int game) throws IOException {
            now += HOUR;
            return backups.keep(why, save, save(game), now - 30 * HOUR);
        }

        /** All that a Backup says, the newest first. */
        List<String> listed() throws IOException {
            List<String> listed = new ArrayList<>();
            for (Backup b : backups.list()) {
                byte[] bytes = backups.read(b);
                assertArrayEquals(save(bytes[bytes.length - 1]), bytes);
                listed.add(String.join(" ", "" + b.why(), b.save(), "" + bytes[bytes.length - 1], "made " + (b.about().madeAt() - NOON) / HOUR,
                        "written " + (b.about().writtenAt() == 0 ? "?" : "" + (b.about().writtenAt() - NOON) / HOUR), b.about().name()).trim());
            }
            return listed;
        }
    }

    /** Android's own: a taken name gives another, a file replaces none, and what goes wrong is told when it does. */
    private static final class Folder implements PickedFolder {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final Map<String, Long> writtenAt = new LinkedHashMap<>();
        /** So many bytes fit; what doesn't is cut off. */
        int room = Integer.MAX_VALUE;
        IOException unlisted;
        IOException takesNone;
        IOException renamesNone;
        /** The process is gone: nothing works any more, tidying up included. */
        boolean killedWhileWriting;
        boolean saysNothingOfItsFiles;
        String unread;

        void put(String name, byte[] bytes, long at) {
            files.put(name, bytes);
            writtenAt.put(name, at);
        }

        @Override
        public List<Document> files() throws IOException {
            if (unlisted != null) throw unlisted;
            List<Document> all = new ArrayList<>();
            for (String name : files.keySet()) {
                all.add(saysNothingOfItsFiles ? new Document(name, name, -1, 0) : new Document(name, name, files.get(name).length, writtenAt.getOrDefault(name, 0L)));
            }
            return all;
        }

        @Override
        public InputStream read(Document d) throws IOException {
            if (!files.containsKey(d.id()) || d.id().equals(unread)) throw new IOException("it can't be read");
            return new ByteArrayInputStream(files.get(d.id()));
        }

        private String free(String name) {
            String free = name;
            for (int i = 1; files.containsKey(free); i++) free = name + " (" + i + ")";
            return free;
        }

        @Override
        public Document create(String name) throws IOException {
            if (takesNone != null) throw takesNone;
            String free = free(name);
            files.put(free, new byte[0]);
            return new Document(free, free, 0, 0);
        }

        @Override
        public void write(Document d, byte[] bytes) throws IOException {
            int fits = Math.min(room, bytes.length);
            files.put(d.id(), Arrays.copyOf(bytes, killedWhileWriting ? 1000 : fits));
            if (killedWhileWriting) throw new IOException("killed");
            room -= fits;
            if (fits < bytes.length) throw new Trouble(Trouble.Kind.FULL, new IOException("ENOSPC"));
        }

        @Override
        public void rename(Document d, String name) throws IOException {
            if (renamesNone != null) throw renamesNone;
            files.put(free(name), files.remove(d.id()));
        }

        @Override
        public void delete(Document d) throws IOException {
            if (killedWhileWriting) throw new IOException("killed");
            files.remove(d.id());
        }
    }

    @BeforeEach
    void setUp() throws IOException {
        here = new Device(storage.resolve("here"), null);
        other = new Device(storage.resolve("other"), null);
    }

    private static byte[] save(int game) {
        return MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", game);
    }

    private String exportAll(Device from) throws IOException {
        return from.exchange.exportTo(folder, from.backups.list()).text();
    }

    private String importTo(Device to) {
        return to.exchange.importFrom(folder).text();
    }

    // ---- the round trip

    @Test
    void anExportThatIsImportedGivesTheSameBackupsAgain() throws IOException {
        here.keeps(Why.CONFLICT, FIRST, 1);
        here.keeps(Why.APP, FIRST, 2);
        here.backups.name(here.keeps(Why.PLAYER, THIRD, 3), "vor dem K\u00e4fig");
        Files.write(here.runtimes.resolve("ff13-02.dat.shared-20251220-101500"), save(4));

        assertEquals("4 backups were exported.", exportAll(here));
        now += 100 * HOUR;
        assertEquals("4 backups were imported.", importTo(other));

        List<String> all = here.listed();
        assertEquals("PLAYER ff13-02.dat 3 made 3 written -27 vor dem K\u00e4fig", all.get(0));
        assertEquals("GAME ff13-02.dat 4", all.get(3).substring(0, 18));
        assertEquals(all, other.listed());
    }

    /** Else a device that takes in more than ten would throw the others away, or its own. */
    @Test
    void whatCameInStaysWhateverItsReasonWasAndTakesAName() throws IOException {
        for (int game = 1; game <= 12; game++) here.keeps(Why.APP, FIRST, game);
        Files.write(here.runtimes.resolve("ff13-00.dat.shared-20251220-101500"), save(13));
        exportAll(here);
        other.keeps(Why.APP, FIRST, 50);

        importTo(other);
        other.backups.thinOut(FIRST, null);

        assertEquals(14, other.listed().size());
        Backup runtimes = other.backups.list().stream().filter(b -> b.why() == Why.GAME).findFirst().get();
        assertEquals("mine", other.backups.name(runtimes, "mine").about().name());
    }

    @Test
    void oneAloneIsExportedToo() throws IOException {
        here.keeps(Why.PLAYER, FIRST, 1);
        Backup b = here.keeps(Why.PLAYER, THIRD, 3);

        assertEquals("1 backup was exported.", here.exchange.exportTo(folder, List.of(b)).text());

        assertEquals("1 backup was imported.", importTo(other));
        assertEquals(here.listed().subList(0, 1), other.listed());
    }

    @Test
    void exportedAgainNothingIsWrittenTwiceAndNothingReplaced() throws IOException {
        here.keeps(Why.PLAYER, FIRST, 1);
        Backup b = here.keeps(Why.PLAYER, THIRD, 3);
        exportAll(here);
        assertEquals("2 were in that folder already.", exportAll(here));
        assertEquals(2, folder.files.size());

        here.backups.name(b, "the later name");
        List<String> before = new ArrayList<>(folder.files.keySet());
        for (String name : before) folder.writtenAt.put(name, NOON);
        assertEquals("1 backup was exported. 1 was in that folder already.", exportAll(here));

        for (String name : folder.files.keySet()) if (!before.contains(name)) folder.writtenAt.put(name, NOON + HOUR);
        assertEquals("2 backups were imported. 1 file holds a save that you have a backup of already.", importTo(other));
        assertEquals(here.listed(), other.listed());
    }

    /** That it was imported is this device's matter, and no other Backup. */
    @Test
    void anImportedOneIsKnownAgainInTheFolderItCameFrom() throws IOException {
        here.keeps(Why.APP, FIRST, 1);
        exportAll(here);
        importTo(other);
        assertEquals("1 was in that folder already.", exportAll(other));
    }

    // ---- what else lies in a folder

    @Test
    void aSaveOfThePcGameComesInUnderTheNumberInItsName() throws IOException {
        folder.put("FF13-02.DAT", save(7), NOON - 5 * HOUR);

        assertEquals("1 backup was imported.", importTo(here));

        assertEquals(List.of("IMPORTED ff13-02.dat 7 made 0 written -5"), here.listed());
        assertEquals(0, here.saves.toFile().list().length); // (an import never makes a Save)
    }

    @Test
    void aFolderThatSaysNeitherSizesNorDatesDoes() throws IOException {
        folder.put(THIRD, save(7), NOON);
        folder.put("photo.jpg", new byte[2_000_000], NOON);
        folder.saysNothingOfItsFiles = true;

        assertEquals("1 backup was imported. 1 file isn't a whole save and was passed over.", importTo(here));

        assertEquals(List.of("IMPORTED ff13-02.dat 7 made 0 written ?"), here.listed());
    }

    @Test
    void filesThatAreNoWholeSavesArePassedOver() throws IOException {
        Backup b = here.keeps(Why.PLAYER, FIRST, 1);
        byte[] whole = Files.readAllBytes(b.file());
        byte[] damaged = whole.clone();
        damaged[1000]++;
        folder.put("cut.backup", Arrays.copyOf(whole, whole.length - 3), NOON);
        folder.put("damaged.backup", damaged, NOON);
        folder.put("ff13-04.dat", Arrays.copyOf(save(1), 300_599), NOON);
        folder.put("ff13-05.dat", new byte[0], NOON);
        folder.put("save.dat", save(1), NOON);
        folder.put("notes.txt", "x".getBytes(StandardCharsets.UTF_8), NOON);

        assertEquals("No backup was imported. 6 files aren't whole saves and were passed over.", importTo(other));

        folder.put("what a messenger called it", whole, NOON);
        assertEquals("1 backup was imported. 6 files aren't whole saves and were passed over.", importTo(other));
        assertEquals(1, other.listed().size());
    }

    @Test
    void aFileThatTheFolderDoesNotGiveHoldsUpNoOther() throws IOException {
        folder.put(FIRST, save(1), NOON);
        folder.put(THIRD, save(7), NOON);
        folder.unread = FIRST;

        assertEquals("1 backup was imported. 1 file couldn't be read.", importTo(here));
    }

    @Test
    void anEmptyFolderIsSaidToBe() {
        assertEquals("No backup was imported. There are no files right in that folder.", importTo(here));
    }

    // ---- not twice

    @Test
    void importedAgainNothingComesInTwice() throws IOException {
        here.keeps(Why.PLAYER, FIRST, 1);
        here.keeps(Why.CONFLICT, FIRST, 2);
        exportAll(here);
        folder.put(FIRST, save(1), NOON);
        List<String> before = here.listed();

        assertEquals("No backup was imported. 3 files hold saves that you have a backup of already.", importTo(here));

        assertEquals(before, here.listed());
    }

    /** The Runtime's own copy goes with the App at an uninstall, and the Player asked for one that stays. */
    @Test
    void aCopyOfTheRuntimesDoesNotKeepAnImportOut() throws IOException {
        Files.write(here.runtimes.resolve("ff13-00.dat.shared-20251220-101500"), save(2));
        folder.put(FIRST, save(2), NOON);

        assertEquals("1 backup was imported.", importTo(here));
        assertEquals("No backup was imported. 1 file holds a save that you have a backup of already.", importTo(here));

        assertEquals(2, here.listed().size());
    }

    /** It was made while the lasting folder couldn't be written to. */
    @Test
    void oneThatWouldGoWithTheAppIsBroughtAlongBeforeItCounts() throws IOException {
        Path lasting = storage.resolve("Backups");
        Device device = new Device(storage.resolve("third"), new SaveBackups.Lasting(lasting, file -> true));
        Files.write(lasting, new byte[1]); // (a file where the folder has to be)
        assertEquals(device.own, device.keeps(Why.PLAYER, FIRST, 1).file().getParent());
        Files.delete(lasting);
        folder.put(FIRST, save(1), NOON);

        assertEquals("No backup was imported. 1 file holds a save that you have a backup of already.", importTo(device));

        assertEquals(1, device.listed().size());
        assertEquals(lasting, device.backups.list().get(0).file().getParent());
    }

    @Test
    void oneThatIsHereWithoutANameTakesTheImportedOnes() throws IOException {
        Backup b = here.backups.name(here.keeps(Why.PLAYER, FIRST, 1), "before the boss");
        exportAll(here);
        here.backups.name(b, "");

        importTo(here);
        assertEquals(List.of("PLAYER ff13-00.dat 1 made 1 written -29 before the boss"), here.listed());

        here.backups.name(b, "another");
        importTo(here);
        assertEquals(List.of("PLAYER ff13-00.dat 1 made 1 written -29 another"), here.listed());
    }

    /** One that the App may throw away by itself isn't enough: the Player asked for this one. */
    @Test
    void oneOfTheAppsOwnGivesWayToTheImportedOne() throws IOException {
        here.keeps(Why.APP, THIRD, 7);
        folder.put(THIRD, save(7), NOON);

        assertEquals("1 backup was imported.", importTo(here));

        assertEquals(1, here.listed().size());
        assertTrue(here.backups.list().get(0).stays());
    }

    @Test
    void aDamagedBackupHereDoesNotKeepAWholeOneOut() throws IOException {
        Backup b = here.keeps(Why.PLAYER, FIRST, 1);
        exportAll(here);
        byte[] damaged = Files.readAllBytes(b.file());
        damaged[1000]++;
        Files.write(b.file(), damaged);

        assertEquals("1 is damaged and stayed here.", exportAll(here));
        assertEquals("1 backup was imported.", importTo(here));
    }

    // ---- what goes wrong

    private void twoToExport() throws IOException {
        here.keeps(Why.PLAYER, FIRST, 1);
        here.keeps(Why.PLAYER, THIRD, 3);
    }

    @Test
    void aFullFolderSaysSoAndKeepsOnlyWholeOnes() throws IOException {
        twoToExport();
        folder.room = 400_000;

        assertEquals("That folder's storage is full. 1 of 2 backups was exported.", exportAll(here));

        assertEquals(1, folder.files.size());
        assertEquals("1 backup was imported.", importTo(other));
    }

    @Test
    void aFolderThatIsReadOnlyOrGoneSaysSo() throws IOException {
        twoToExport();
        folder.takesNone = new Trouble(Trouble.Kind.READ_ONLY, new IOException("EROFS"));
        assertEquals("That folder is read-only. Pick another one. 0 of 2 backups were exported.", exportAll(here));
        folder.takesNone = new IOException("?");
        assertEquals("That folder can't be written to now: its storage may be full. Pick another one. 0 of 2 backups were exported.", exportAll(here));
        folder.unlisted = new Trouble(Trouble.Kind.GONE, new IOException("?"));
        assertEquals("That folder can't be reached any more. If it is on a card, put the card back in. 0 of 2 backups were exported.", exportAll(here));
        assertEquals("That folder can't be reached any more. If it is on a card, put the card back in. No backup was imported.", importTo(other));
        folder.unlisted = new IOException("?");
        assertEquals("That folder can't be read now. Pick it again, or another one. No backup was imported.", importTo(other));
        assertEquals(0, folder.files.size());
    }

    @Test
    void aFolderThatRenamesNothingKeepsNothing() throws IOException {
        twoToExport();
        folder.renamesNone = new IOException("not supported");
        assertEquals("That folder can't be written to now: its storage may be full. Pick another one. 0 of 2 backups were exported.", exportAll(here));
        assertEquals(0, folder.files.size());
    }

    @Test
    void cutShortItLeavesNoFileThatLooksWholeAndTheNextExportTidiesUp() throws IOException {
        here.keeps(Why.PLAYER, FIRST, 1);
        folder.killedWhileWriting = true;
        exportAll(here);
        assertEquals(1, folder.files.size());
        assertTrue(folder.files.keySet().iterator().next().endsWith(".part"));

        folder.killedWhileWriting = false;
        assertEquals("No backup was imported. 1 file isn't a whole save and was passed over.", importTo(other));
        exportAll(here);

        assertEquals(1, folder.files.size());
        assertFalse(folder.files.keySet().iterator().next().endsWith(".part"));
    }

    @Test
    void aFullDeviceSaysSoWhenImporting() throws IOException {
        folder.put(THIRD, save(7), NOON);
        Files.write(other.own, new byte[1]); // (no folder can be made there)

        assertEquals("The import stopped: this device's storage may be full. No backup was imported.", importTo(other));
    }
}
