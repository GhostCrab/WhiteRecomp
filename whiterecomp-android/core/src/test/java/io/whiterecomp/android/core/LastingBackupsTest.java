// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: where the Backups lie, over real folders: the one that outlives an uninstall, the App's own when that can't be written to, the
// move from one to the other, and those of an earlier installation, which Android may keep out of sight (here: the names in "hidden").
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveBackups.BroughtIn;
import io.whiterecomp.android.core.SaveBackups.Why;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LastingBackupsTest {
    private static final long NOON = 1_766_491_200_000L;
    private static final long HOUR = 3_600_000;
    private static final String FIRST = "ff13-00.dat";
    private static final String THIRD = "ff13-02.dat";

    @TempDir Path storage;
    private int installation;
    private Path inApp;
    private Path lasting;
    private Path saves;
    private long now = NOON;
    /** The files there that Android doesn't show the App. */
    private final Set<Path> hidden = new HashSet<>();
    private SaveBackups backups;

    @BeforeEach
    void setUp() throws IOException {
        lasting = Files.createDirectories(storage.resolve("Documents")).resolve("WhiteRecomp Backups");
        install();
    }

    /** A new App folder, and none of the files that are in the lasting one are the App's any more. */
    private void install() throws IOException {
        Path app = storage.resolve("app" + ++installation);
        inApp = app.resolve("save-backups");
        saves = Files.createDirectories(app.resolve("game/save"));
        hidden.addAll(filesIn(lasting));
        start();
    }

    /** The App started anew: only what was written stays. */
    private void start() {
        backups = new SaveBackups(inApp, new SaveBackups.Lasting(lasting, file -> !hidden.contains(file)), saves, () -> now, (save, bytes, fileTime) -> fileTime);
    }

    private static List<Path> filesIn(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.toList();
        }
    }

    private static byte[] save(int game) {
        return MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", game);
    }

    private Backup keep(Why why, String save, int game) throws IOException {
        now += HOUR;
        return backups.keep(why, save, save(game), NOON);
    }

    /** All of them, newest first: "PLAYER ff13-00.dat 1", and the name behind it when there is one. */
    private List<String> listed() throws IOException {
        List<String> listed = new ArrayList<>();
        for (Backup b : backups.list()) {
            byte[] bytes = backups.read(b);
            listed.add((b.why() + " " + b.save() + " " + bytes[bytes.length - 1] + " " + b.about().name()).trim());
        }
        return listed;
    }

    private void assertAllIn(Path folder) throws IOException {
        for (Backup b : backups.list()) assertEquals(folder, b.file().getParent());
    }

    /** What the Player's picking the folder gives: every file in it, whoever wrote it. */
    private class Picked implements PickedFolder {
        private final Path folder;
        /** So many more files are read, then nothing more. */
        int reads = Integer.MAX_VALUE;
        boolean deletesNone;

        Picked(Path folder) {
            this.folder = folder;
        }

        @Override
        public List<Document> files() throws IOException {
            List<Document> all = new ArrayList<>();
            for (Path p : filesIn(folder)) all.add(new Document(p.toString(), p.getFileName().toString(), Files.size(p), 0));
            all.sort((a, b) -> a.name().compareTo(b.name()));
            return all;
        }

        @Override
        public InputStream read(Document d) throws IOException {
            if (reads-- <= 0) throw new IOException("the App was closed");
            return Files.newInputStream(Path.of(d.id()));
        }

        @Override
        public void delete(Document d) throws IOException {
            if (deletesNone) throw new IOException("not this time");
            Files.delete(Path.of(d.id()));
        }

        @Override
        public Document create(String name) {
            throw new AssertionError("nothing is made there");
        }

        @Override
        public void write(Document d, byte[] bytes) {
            throw new AssertionError("nothing is written there");
        }

        @Override
        public void rename(Document d, String name) {
            throw new AssertionError("nothing is renamed there");
        }
    }

    // ---- which folder

    @Test
    void newOnesOutliveAnUninstall() throws IOException {
        keep(Why.PLAYER, FIRST, 1);

        assertAllIn(lasting);
        assertEquals(1, filesIn(lasting).size()); // (nothing is left of trying the folder)
        assertFalse(backups.goWithTheApp());
        start();
        Backup b = backups.name(backups.list().get(0), "before the boss");
        assertEquals(List.of("PLAYER ff13-00.dat 1 before the boss"), listed());
        backups.delete(b);
        assertEquals(List.of(), listed());
    }

    @Test
    void withoutSuchAFolderTheyGoWithTheApp() throws IOException {
        backups = new SaveBackups(inApp, null, saves, () -> now, (save, bytes, fileTime) -> fileTime);
        assertTrue(backups.goWithTheApp());
        keep(Why.PLAYER, FIRST, 1);
        assertEquals(0, backups.bringAlong());

        assertAllIn(inApp);
        assertEquals(List.of("PLAYER ff13-00.dat 1"), listed());
        assertFalse(backups.earlier());
    }

    /** Then the folder can be written to again, and the App is started. */
    @Test
    void whereItCanNotBeWrittenToTheyWaitInTheAppsFolder() throws IOException {
        Files.write(lasting, new byte[1]); // (a file where the folder has to be)
        keep(Why.PLAYER, FIRST, 1);
        assertTrue(backups.goWithTheApp());
        assertAllIn(inApp);
        assertEquals(List.of("PLAYER ff13-00.dat 1"), listed());

        Files.delete(lasting);
        start();
        assertEquals(1, backups.bringAlong());

        assertFalse(backups.goWithTheApp());
        assertAllIn(lasting);
        assertEquals(List.of("PLAYER ff13-00.dat 1"), listed());
    }

    /** It worked at first. The one that is being made isn't lost for it. */
    @Test
    void aFolderThatIsGoneBadMeanwhileIsNoLongerUsed() throws IOException {
        Backup first = keep(Why.PLAYER, FIRST, 1);
        backups.delete(first);
        Files.delete(lasting);
        Files.write(lasting, new byte[1]);

        keep(Why.PLAYER, FIRST, 2);

        assertAllIn(inApp);
        assertTrue(backups.goWithTheApp());
        assertEquals(List.of("PLAYER ff13-00.dat 2"), listed());
    }

    // ---- the move there

    private void fromBeforeThereWasSuchAFolder() throws IOException {
        SaveBackups before = new SaveBackups(inApp, null, saves, () -> now, (save, bytes, fileTime) -> fileTime);
        now = NOON;
        before.keep(Why.APP, FIRST, save(1), NOON);
        now += HOUR;
        before.name(before.keep(Why.PLAYER, FIRST, save(2), NOON), "before the boss");
        Files.write(inApp.resolve("ff13-02.dat.steam-20251220-101500"), save(3));
    }

    private static final List<String> MOVED = List.of("PLAYER ff13-00.dat 2 before the boss", "APP ff13-00.dat 1", "CONFLICT ff13-02.dat 3");

    @Test
    void thoseThereAreMoveToItWithAllTheySay() throws IOException {
        fromBeforeThereWasSuchAFolder();
        List<BackupFile> said = new ArrayList<>();
        for (Backup b : backups.list()) said.add(b.about());

        assertEquals(3, backups.bringAlong());

        assertEquals(MOVED, listed());
        assertAllIn(lasting);
        assertEquals(said.get(0), backups.list().get(0).about());
        assertEquals(said.get(1), backups.list().get(1).about());
        assertEquals(0, backups.bringAlong());
    }

    /** Ended after some were there and before the old ones were deleted, and in the middle of writing the next. */
    @Test
    void aMoveCutShortLosesNoneAndLeavesNoneTwice() throws IOException {
        fromBeforeThereWasSuchAFolder();
        backups.bringAlong();
        fromBeforeThereWasSuchAFolder();
        Files.write(lasting.resolve("ff13-02-20251220-101500-00000000.backup.part"), new byte[1000]);
        start();

        assertEquals(3, backups.bringAlong());

        assertEquals(MOVED, listed());
        assertAllIn(lasting);
        assertEquals(3, filesIn(lasting).size());
    }

    @Test
    void aDamagedOneStaysAndKeepsNoOtherFromMoving() throws IOException {
        fromBeforeThereWasSuchAFolder();
        Path damaged = filesIn(inApp).stream().filter(p -> p.toString().endsWith(".backup")).findFirst().orElseThrow();
        byte[] bytes = Files.readAllBytes(damaged);
        bytes[1000]++;
        Files.write(damaged, bytes);

        assertEquals(2, backups.bringAlong());

        assertTrue(Files.exists(damaged));
        assertEquals(3, backups.list().size());
    }

    @Test
    void twoOfTheSameSaveMoveAsOne() throws IOException {
        fromBeforeThereWasSuchAFolder();
        Files.write(inApp.resolve("ff13-00.dat.both-20251220-101500"), save(1));

        backups.bringAlong();

        assertEquals(MOVED, listed());
        assertAllIn(lasting);
    }

    // ---- after the App was installed again

    @Test
    void aNewPlayerIsNotAskedForEarlierOnes() throws IOException {
        backups.bringAlong();
        assertFalse(backups.earlier());
        keep(Why.PLAYER, FIRST, 1);
        start();
        backups.bringAlong();
        assertFalse(backups.earlier());
    }

    /** The folder is still there, without a file in it that Android shows, as it is with hidden ones. */
    @Test
    void norIsOneWhoHadDeletedThemAll() throws IOException {
        backups.delete(keep(Why.PLAYER, FIRST, 1));
        install();
        backups.bringAlong();
        assertFalse(backups.earlier());
    }

    @Test
    void whereAndroidShowsThemTheyAreListedByThemselves() throws IOException {
        keep(Why.PLAYER, FIRST, 1);
        install();
        hidden.clear();
        backups.bringAlong();

        assertEquals(List.of("PLAYER ff13-00.dat 1"), listed());
        assertFalse(backups.earlier());
    }

    private void anInstallationBefore() throws IOException {
        keep(Why.APP, THIRD, 1);
        backups.name(keep(Why.CONFLICT, FIRST, 2), "before the boss");
        install();
    }

    /** Whatever happens first there: a Sync that backs a Save up may come before the page is opened. */
    @Test
    void hiddenOnesAreKnownOfAlsoAfterNewOnesWereMade() throws IOException {
        anInstallationBefore();
        keep(Why.APP, FIRST, 3);
        assertEquals(List.of("APP ff13-00.dat 3"), listed());
        assertTrue(backups.earlier());
        start();
        backups.bringAlong();
        assertTrue(backups.earlier());
    }

    @Test
    void hiddenOnesComeBackThroughThePickedFolderWithAllTheySay() throws IOException {
        keep(Why.APP, THIRD, 1);
        backups.name(keep(Why.CONFLICT, FIRST, 2), "before the boss");
        List<Backup> before = backups.list();
        install();
        backups.bringAlong();
        now += 100 * HOUR;

        assertEquals(new BroughtIn(2, 0), backups.bringIn(new Picked(lasting)));

        assertEquals(List.of("CONFLICT ff13-00.dat 2 before the boss", "APP ff13-02.dat 1"), listed());
        for (int i = 0; i < 2; i++) assertEquals(before.get(i).about(), backups.list().get(i).about());
        assertAllIn(lasting);
        assertEquals(2, filesIn(lasting).size());
        assertFalse(backups.earlier());
        start();
        assertFalse(backups.earlier());
    }

    @Test
    void cutShortNoneIsLostAndTheRestComesTheNextTime() throws IOException {
        anInstallationBefore();
        backups.bringAlong();
        Picked closed = new Picked(lasting);
        closed.reads = 1;

        assertThrows(IOException.class, () -> backups.bringIn(closed));

        assertEquals(1, listed().size());
        assertEquals(2, filesIn(lasting).size());
        assertTrue(backups.earlier());
        start();
        backups.bringIn(new Picked(lasting));
        assertEquals(2, listed().size());
        assertEquals(2, filesIn(lasting).size());
        assertFalse(backups.earlier());
    }

    /** Where Android shows them after all, what is there already is the very file. */
    @Test
    void oneThatIsShownIsNotDeletedForBeingThereAlready() throws IOException {
        anInstallationBefore();
        backups.bringAlong();
        hidden.clear();

        assertEquals(new BroughtIn(2, 0), backups.bringIn(new Picked(lasting)));

        assertEquals(List.of("CONFLICT ff13-00.dat 2 before the boss", "APP ff13-02.dat 1"), listed());
    }

    @Test
    void theSameSaveIsNotThereTwiceAndTakesTheEarlierName() throws IOException {
        anInstallationBefore();
        keep(Why.PLAYER, FIRST, 2);

        backups.bringIn(new Picked(lasting));

        assertEquals(List.of("PLAYER ff13-00.dat 2 before the boss", "APP ff13-02.dat 1"), listed());
    }

    @Test
    void whatIsNotWholeIsLeftAlone() throws IOException {
        anInstallationBefore();
        Path cut = lasting.resolve("ff13-05-20251220-101500-00000000.backup");
        Path mine = lasting.resolve("notes.txt");
        hidden.addAll(Set.of(cut, mine));
        Files.write(cut, save(5));
        Files.write(mine, new byte[5]);
        backups.bringAlong();

        assertEquals(new BroughtIn(2, 1), backups.bringIn(new Picked(lasting)));

        assertArrayEquals(save(5), Files.readAllBytes(cut));
        assertTrue(Files.exists(mine));
        assertFalse(backups.earlier());
    }

    @Test
    void anOldOneThatCanNotBeDeletedIsStillBroughtIn() throws IOException {
        anInstallationBefore();
        Picked picked = new Picked(lasting);
        picked.deletesNone = true;

        assertEquals(new BroughtIn(2, 0), backups.bringIn(picked));

        assertEquals(2, listed().size());
    }

    /** The copy in the App's folder would go with it, so the lasting one isn't deleted for it. */
    @Test
    void withNoWayToWriteThereTheEarlierOnesStay() throws IOException {
        anInstallationBefore();
        backups.bringAlong();
        Path before = Files.move(lasting, lasting.resolveSibling("moved"));
        Files.write(lasting, new byte[1]);

        assertThrows(IOException.class, () -> backups.bringIn(new Picked(before)));

        assertEquals(2, filesIn(before).size());
        assertTrue(backups.earlier());
    }
}
