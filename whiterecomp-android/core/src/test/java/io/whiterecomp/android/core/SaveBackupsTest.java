// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the Backups over real folders: what is made, what stays, what goes, and the copies from before there were any. Restoring
// one is CloudSync's (CloudSyncTest), the file's own shape BackupFile's (BackupFileTest). Where they lie, the App's own folder or the
// one that outlives an uninstall, is LastingBackupsTest's.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveBackups.Why;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SaveBackupsTest {
    private static final long NOON = 1_766_491_200_000L;
    private static final long HOUR = 3_600_000;
    private static final String FIRST = "ff13-00.dat";
    /** The one the game calls "Save Data 03". */
    private static final String THIRD = "ff13-02.dat";

    @TempDir Path app;
    private Path own;
    private Path saves;
    private Path runtimes;
    private long now = NOON;
    private SaveBackups backups;

    @BeforeEach
    void setUp() throws IOException {
        own = app.resolve("save-backups");
        saves = Files.createDirectories(app.resolve("game/save"));
        runtimes = app.resolve("game/save_cloud_backup");
        backups = open();
    }

    /** The App started anew: only what was written stays. */
    private SaveBackups open() {
        return new SaveBackups(own, null, saves, () -> now, (save, bytes, fileTime) -> fileTime);
    }

    private static byte[] save(int game) {
        return MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", game);
    }

    private void gameWrites(String name, int game, long at) throws IOException {
        Files.write(saves.resolve(name), save(game));
        Files.setLastModifiedTime(saves.resolve(name), FileTime.fromMillis(at));
    }

    private Backup appKeeps(int game) throws IOException {
        now += HOUR;
        return backups.keep(Why.APP, FIRST, save(game), NOON);
    }

    /** All of them, newest first: "PLAYER ff13-00.dat 1", and the name behind it when there is one. */
    private List<String> listed() throws IOException {
        List<String> listed = new ArrayList<>();
        for (Backup b : open().list()) {
            byte[] bytes = backups.read(b);
            listed.add((b.why() + " " + b.save() + " " + bytes[bytes.length - 1] + " " + b.about().name()).trim());
        }
        return listed;
    }

    // ---- made by the Player

    @Test
    void aBackupSaysWhatIsInItWhenItWasMadeAndWhy() throws IOException {
        gameWrites(THIRD, 1, NOON - HOUR);

        backups.make(THIRD);

        Backup b = open().list().get(0);
        assertEquals(THIRD, b.save());
        assertEquals(Why.PLAYER, b.why());
        assertEquals(NOON, b.about().madeAt());
        assertEquals(NOON - HOUR, b.about().writtenAt());
        assertEquals("", b.about().name());
        assertEquals(new SaveDescription("Chapter 1: A", "Here", "Play time 1:00:00"), b.description());
        assertArrayEquals(save(1), backups.read(b));
    }

    @Test
    void allAreBackedUpAtOnce() throws IOException {
        assertEquals(List.of(), backups.makeOfAll());
        gameWrites(FIRST, 1, NOON);
        gameWrites(THIRD, 3, NOON);
        Files.write(saves.resolve("ff13-05.dat"), new byte[12]);

        assertEquals(2, backups.makeOfAll().size());

        assertEquals(List.of("PLAYER ff13-00.dat 1", "PLAYER ff13-02.dat 3"), listed());
    }

    @Test
    void aSaveThatIsNotThereOrNotWholeGivesNone() throws IOException {
        Files.write(saves.resolve(FIRST), new byte[12]);
        assertThrows(IOException.class, () -> backups.make(FIRST));
        assertThrows(IOException.class, () -> backups.make(THIRD));
        assertEquals(List.of(), listed());
    }

    @Test
    void whatWasNotFinishedIsNoBackup() throws IOException {
        gameWrites(FIRST, 1, NOON);
        Backup whole = backups.make(FIRST);
        Files.write(own.resolve("ff13-00-20251223-101500-00000000.backup.part"), Files.readAllBytes(whole.file()));
        Files.write(own.resolve("ff13-00-20251223-101500-00000001.backup"), save(1));

        assertEquals(1, open().list().size());
    }

    // ---- names

    @Test
    void aNameIsGivenChangedAndTakenAway() throws IOException {
        gameWrites(FIRST, 1, NOON - HOUR);
        Backup b = backups.make(FIRST);
        now += HOUR;

        b = backups.name(b, " before the boss ");
        assertEquals(List.of("PLAYER ff13-00.dat 1 before the boss"), listed());
        b = backups.name(b, "after it");
        assertEquals(List.of("PLAYER ff13-00.dat 1 after it"), listed());
        b = backups.name(b, "");

        assertEquals(List.of("PLAYER ff13-00.dat 1"), listed());
        assertEquals(b, open().list().get(0));
        assertEquals(NOON, b.about().madeAt());
        assertEquals(NOON - HOUR, b.about().writtenAt());
    }

    // ---- deleting

    @Test
    void aDeletedOneIsGoneAndTheOthersStay() throws IOException {
        gameWrites(FIRST, 1, NOON);
        gameWrites(THIRD, 3, NOON);
        Backup b = backups.makeOfAll().get(0);

        backups.delete(b);
        backups.delete(b); // (pressed twice)

        assertEquals(List.of("PLAYER ff13-02.dat 3"), listed());
        assertTrue(Files.exists(saves.resolve(FIRST)));
    }

    @Test
    void aSaveCanNotBeDeleted() throws IOException {
        gameWrites(FIRST, 1, NOON);
        Backup b = backups.make(FIRST);

        assertThrows(IOException.class, () -> backups.delete(new Backup(saves.resolve(FIRST), b.about(), b.description())));

        assertTrue(Files.exists(saves.resolve(FIRST)));
    }

    // ---- what stays, and what goes

    @Test
    void ofTheAppsOwnTheNewestTenOfEachSaveStay() throws IOException {
        backups.keep(Why.APP, THIRD, save(50), NOON);
        now += HOUR;
        backups.keep(Why.PLAYER, FIRST, save(51), NOON);
        now += HOUR;
        backups.keep(Why.CONFLICT, FIRST, save(52), NOON);
        now += HOUR;
        backups.keep(Why.IMPORTED, FIRST, save(53), NOON);
        backups.name(appKeeps(54), "before the boss");
        for (int i = 1; i <= 12; i++) {
            appKeeps(i);
            backups.thinOut(FIRST, null);
        }

        List<String> listed = listed();

        assertEquals("APP ff13-00.dat 12", listed.get(0));
        assertEquals("APP ff13-00.dat 3", listed.get(9));
        assertEquals(List.of("APP ff13-00.dat 54 before the boss", "IMPORTED ff13-00.dat 53", "CONFLICT ff13-00.dat 52", "PLAYER ff13-00.dat 51", "APP ff13-02.dat 50"),
                listed.subList(10, listed.size()));
    }

    /** An evening of play makes more than ten, and could push out the one with hours in it. */
    @Test
    void besideTheNewestTenTheLongestGameOfEachSaveStays() throws IOException {
        backups.keep(Why.APP, FIRST, longer("009:59:59", 90), NOON);
        now += HOUR;
        backups.keep(Why.APP, FIRST, longer("012:18:11", 91), NOON);
        now += HOUR;
        backups.keep(Why.APP, FIRST, longer("?", 92), NOON);
        for (int i = 1; i <= 12; i++) appKeeps(i);

        backups.thinOut(FIRST, null);

        assertEquals(11, listed().size());
        assertEquals(List.of("APP ff13-00.dat 3", "APP ff13-00.dat 91"), listed().subList(9, 11));

        now += HOUR;
        backups.keep(Why.APP, FIRST, longer("100:00:00", 93), NOON);
        backups.thinOut(FIRST, null);
        assertEquals(10, listed().size());
        assertEquals("APP ff13-00.dat 93", listed().get(0));
    }

    private static byte[] longer(String playTime, int game) {
        return MadeUpSave.of("Chapter 8: B\n\nThere\nPlay Time: " + playTime, game);
    }

    @Test
    void theSameSaveIsNotKeptTwice() throws IOException {
        gameWrites(FIRST, 1, NOON);
        Backup first = backups.make(FIRST);
        now += HOUR;
        assertEquals(first, backups.make(FIRST));
        assertEquals(first, backups.keep(Why.CONFLICT, FIRST, save(1), NOON));
        assertEquals(first, backups.keep(Why.APP, FIRST, save(1), NOON));
        assertEquals(1, listed().size());

        backups.keep(Why.PLAYER, THIRD, save(1), NOON); // (another number is another Save)
        assertEquals(2, listed().size());
    }

    /** Else the App would throw away what the Player has asked it to keep. */
    @Test
    void oneOfTheAppsOwnBecomesThePlayersWhenTheyBackItUp() throws IOException {
        gameWrites(FIRST, 1, NOON + 5 * HOUR); // (it was restored: its file is younger than the Save)
        appKeeps(1);

        backups.make(FIRST);

        assertEquals(List.of("PLAYER ff13-00.dat 1"), listed());
        assertEquals(NOON, open().list().get(0).about().writtenAt());
    }

    /** One that is replaced again counts as new, or the next to be thinned out would be the last that was replaced. */
    @Test
    void oneOfTheAppsOwnThatIsNeededAgainIsTheNewest() throws IOException {
        appKeeps(1);
        appKeeps(2);
        appKeeps(1);
        assertEquals(List.of("APP ff13-00.dat 1", "APP ff13-00.dat 2"), listed());
    }

    @Test
    void aDamagedOneIsNotReliedOn() throws IOException {
        gameWrites(FIRST, 1, NOON);
        Backup first = backups.make(FIRST);
        byte[] damaged = Files.readAllBytes(first.file());
        damaged[1000]++;
        Files.write(first.file(), damaged);

        Backup second = backups.make(FIRST);

        assertArrayEquals(save(1), backups.read(second));
        assertThrows(IOException.class, () -> backups.read(first));
    }

    // ---- the Runtime's copies

    @Test
    void theRuntimesCopiesAreListedAndStayWhereTheyAre() throws IOException {
        Files.createDirectories(runtimes);
        Path copy = Files.write(runtimes.resolve("ff13-02.dat.shared-20251223-101500"), save(4));
        Files.write(runtimes.resolve("ff13-02.dat.local-20251223-101500.cloudtmp"), save(5));

        assertEquals(0, backups.bringAlong());

        Backup b = open().list().get(0);
        assertEquals(List.of("GAME ff13-02.dat 4"), listed());
        assertEquals("20251223-101500", new SimpleDateFormat("yyyyMMdd-HHmmss").format(b.about().madeAt()));
        assertFalse(b.takesName());
        assertThrows(IOException.class, () -> backups.name(b, "x"));
        assertTrue(Files.exists(copy));
        backups.delete(b);
        assertEquals(List.of(), listed());
    }

    // ---- the copies from before there were Backups

    private void putAsideBefore() throws IOException {
        Files.createDirectories(own);
        Files.write(own.resolve("ff13-00.dat.here-20251220-101500"), save(1));
        Files.write(own.resolve("ff13-00.dat.steam-20251221-101500"), save(2));
        Files.write(own.resolve("ff13-02.dat.both-20251222-101500"), save(3));
    }

    private static final List<String> BROUGHT_ALONG = List.of("APP ff13-02.dat 3", "CONFLICT ff13-00.dat 2", "CONFLICT ff13-00.dat 1");

    @Test
    void whatWasPutAsideSoFarIsListedAndBecomesBackups() throws IOException {
        putAsideBefore();
        assertEquals(BROUGHT_ALONG, listed()); // (also where there is no room to make Backups of them)

        assertEquals(3, backups.bringAlong());

        assertEquals(BROUGHT_ALONG, listed());
        for (Backup b : open().list()) assertTrue(b.file().toString().endsWith(".backup"), b.file().toString());
        assertEquals(3, own.toFile().list().length);
        assertEquals(0, open().bringAlong());
    }

    /** Ended after a Backup was made and before the old copy was deleted, and in the middle of writing the next. */
    @Test
    void cutShortInTheMiddleNoneIsLostAndNoneIsThereTwice() throws IOException {
        putAsideBefore();
        backups.bringAlong();
        putAsideBefore();
        Files.write(own.resolve("ff13-00-20251223-101500-00000000.backup.part"), new byte[1000]);

        assertEquals(3, open().bringAlong());

        assertEquals(BROUGHT_ALONG, listed());
        assertEquals(3, own.toFile().list().length);
    }

    /** The oldest would else go for one that is only there twice. */
    @Test
    void thinningOutCountsNoneTwice() throws IOException {
        for (int i = 1; i <= 10; i++) appKeeps(i);
        Files.write(own.resolve("ff13-00.dat.both-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(now)), save(10));

        backups.thinOut(FIRST, null);

        assertEquals(10, listed().size());
        assertEquals("APP ff13-00.dat 1", listed().get(9));
    }

    @Test
    void oneThatWasNotBroughtAlongYetTakesANameToo() throws IOException {
        putAsideBefore();
        for (Backup b : backups.list()) backups.name(b, "n");
        assertEquals(List.of("APP ff13-02.dat 3 n", "CONFLICT ff13-00.dat 2 n", "CONFLICT ff13-00.dat 1 n"), listed());
        assertEquals(3, own.toFile().list().length);
    }

    // ---- the page's list

    @Test
    void aShortListHasEveryOneThatStays() throws IOException {
        backups.keep(Why.PLAYER, FIRST, save(50), NOON);
        for (int i = 1; i <= 5; i++) appKeeps(i);

        List<Backup> newest = backups.newest(2);

        assertEquals(3, newest.size());
        assertEquals(Why.PLAYER, newest.get(2).why());
    }
}
