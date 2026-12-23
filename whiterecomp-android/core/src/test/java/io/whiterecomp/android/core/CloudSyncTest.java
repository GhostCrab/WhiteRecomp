// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.CloudSync.State;
import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.steam.ScriptedSteam;
import io.whiterecomp.android.core.steam.SteamAccount;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The core's CloudSync over a real folder, with a scripted Steam: which save wins, and what is kept of the other. */
class CloudSyncTest {
    private static final long NOON = 1_766_491_200_000L;
    private static final long HOUR = 3_600_000;
    private static final String SAVE = "ff13-00.dat";
    /** The one the game calls "Save Data 03". */
    private static final String THIRD = "ff13-02.dat";

    @TempDir Path app;
    /** The Shared save folder, which the App only ever looks at; null where Android doesn't let it. */
    @TempDir Path shared;
    /** Where Backups outlive an uninstall; null for a device without such a folder. */
    private SaveBackups.Lasting lasting;
    private Path saves;
    private String account = "account=cid\ntoken=secret-token\n";
    private String record = "";
    private boolean gameRuns;
    /** A game that is seen for the first time after so many looks; -1 for none. */
    private int looksUntilItRuns = -1;
    private boolean online = true;
    /** Later than the clock, for what has to be some time ago. */
    private long later;
    private final ScriptedSteam steam = new ScriptedSteam();
    private final ScriptedCloud cloud = new ScriptedCloud();
    private CloudSync sync;

    @BeforeEach
    void setUp() throws IOException {
        steam.cloud = cloud;
        saves = Files.createDirectories(app.resolve("cdrive/Users/Player/AppData/Local/SquareEnix/FinalFantasyXIII/save"));
        sync = open();
    }

    /** The App started anew: only what was written stays. */
    private CloudSync open() {
        return new CloudSync(new Device(), new Records(), steam, new SteamAccount(new Account()));
    }

    private final class Device implements CloudSync.Device {
        @Override
        public Path appFolder() {
            return app;
        }

        @Override
        public boolean gameRuns() {
            return gameRuns || looksUntilItRuns >= 0 && looksUntilItRuns-- == 0;
        }

        @Override
        public boolean online() {
            return online;
        }

        @Override
        public long now() {
            return System.currentTimeMillis() + later;
        }

        @Override
        public Path sharedSaves() {
            return shared;
        }

        @Override
        public SaveBackups.Lasting lastingBackups() {
            return lasting;
        }

        /** (a file's second time can't be set: here the first stands for both) */
        @Override
        public long arrivedAt(Path file) throws IOException {
            return Files.getLastModifiedTime(file).toMillis();
        }
    }

    private final class Records implements CloudSync.Records {
        @Override
        public String read() {
            return record;
        }

        @Override
        public void write(String text) {
            record = text;
        }
    }

    private final class Account implements SteamAccount.Store {
        @Override
        public String read() {
            return account;
        }

        @Override
        public void write(String text) {
            account = text;
        }
    }

    /** A save's bytes: as many as each of the game's has, told apart by {@code what}. */
    private static byte[] save(int what) {
        byte[] b = new byte[300_600];
        Arrays.fill(b, (byte) what);
        return b;
    }

    private void gameWrites(String name, int what, long at) throws IOException {
        Files.write(saves.resolve(name), save(what));
        Files.setLastModifiedTime(saves.resolve(name), FileTime.fromMillis(at));
    }

    private void arrivesInTheSharedFolder(String name, byte[] bytes, long at) throws IOException {
        Files.write(shared.resolve(name), bytes);
        Files.setLastModifiedTime(shared.resolve(name), FileTime.fromMillis(at));
    }

    private void assertHere(String name, int what) throws IOException {
        assertArrayEquals(save(what), Files.readAllBytes(saves.resolve(name)));
    }

    private void assertOnSteam(String name, int what) {
        assertArrayEquals(save(what), cloud.bytes(name));
    }

    /** Save 1 is here and on Steam, and the sync knows it. */
    private void inStep() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        assertEquals(State.DONE, sync.sync().state());
        assertOnSteam(SAVE, 1);
        assertEquals(List.of(), kept());
    }

    /** What was put aside, newest first: "CONFLICT ff13-00.dat 2". */
    private List<String> kept() throws IOException {
        List<String> kept = new ArrayList<>();
        for (Backup b : sync.backups().list()) kept.add(b.why() + " " + b.save() + " " + Files.readAllBytes(b.file())[0]);
        return kept;
    }

    private static void assertCounts(int toSteam, int fromSteam, List<String> bothChanged, Result result) {
        assertEquals(State.DONE, result.state(), result.problem());
        assertEquals(toSteam, result.toSteam());
        assertEquals(fromSteam, result.fromSteam());
        assertEquals(bothChanged, result.bothChanged());
    }

    // ---- off until the Player switches it on

    @Test
    void nothingAsksSteamForAnythingUntilThePlayerSwitchesItOn() throws IOException {
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON + HOUR);

        assertFalse(sync.on());
        assertEquals(State.OFF, sync.sync().state());
        sync.gameStarts();
        gameRuns = true;
        assertEquals(State.OFF, sync.sync().state());
        gameRuns = false;
        assertFalse(sync.due());
        assertEquals(State.OFF, open().sync().state());

        assertEquals(0, steam.opened);
        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);
        assertEquals("", record);
    }

    // ---- one side

    @Test
    void aSaveThatOnlyThisDeviceHasGoesToSteam() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);

        assertEquals(State.DONE, sync.sync().state());

        assertOnSteam(SAVE, 1);
        assertEquals(NOON, cloud.files.get(SAVE).changedAt());
        assertEquals(0, steam.opened - steam.closed);
    }

    @Test
    void aSaveThatOnlySteamHasComesHere() throws IOException {
        sync.switchOn();
        cloud.put(THIRD, save(2), NOON);

        assertCounts(0, 1, List.of(), sync.sync());

        assertHere(THIRD, 2);
        assertEquals(List.of(), kept());
    }

    /** Never played: the Runtime makes its folders only with the first game. */
    @Test
    void aSaveComesHereBeforeTheGameHasEverMadeItsFolder() throws IOException {
        Files.delete(saves);
        sync.switchOn();
        cloud.put(SAVE, save(2), NOON);

        assertCounts(0, 1, List.of(), sync.sync());

        assertHere(SAVE, 2);
    }

    @Test
    void withNothingChangedNothingIsMoved() throws IOException {
        inStep();
        assertCounts(0, 0, List.of(), sync.sync());
        assertEquals(1, cloud.calls("upload"));
        assertEquals(0, cloud.calls("download"));
    }

    @Test
    void aSaveChangedOnlyHereGoesToSteamWhateverTheTimesSay() throws IOException {
        inStep();
        cloud.put(SAVE, save(1), NOON + 5 * HOUR); // (the same save, with another clock's time)
        gameWrites(SAVE, 2, NOON + HOUR);

        assertCounts(1, 0, List.of(), sync.sync());

        assertOnSteam(SAVE, 2);
        assertHere(SAVE, 2);
        assertEquals(List.of("APP ff13-00.dat 1"), kept());
    }

    @Test
    void aSaveChangedOnlyOnSteamComesHereWhateverTheTimesSay() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON - HOUR);

        assertCounts(0, 1, List.of(), sync.sync());

        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 2);
        assertEquals(List.of("APP ff13-00.dat 1"), kept());
    }

    // ---- both sides

    @Test
    void whenBothChangedTheNewerOneHereWins() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + 2 * HOUR);
        cloud.put(SAVE, save(3), NOON + HOUR);

        assertCounts(1, 0, List.of(SAVE), sync.sync());

        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 2);
        assertEquals(List.of("CONFLICT ff13-00.dat 3"), kept());
    }

    @Test
    void whenBothChangedTheNewerOneOnSteamWins() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(3), NOON + 2 * HOUR);

        assertCounts(0, 1, List.of(SAVE), sync.sync());

        assertHere(SAVE, 3);
        assertOnSteam(SAVE, 3);
        assertEquals(List.of("CONFLICT ff13-00.dat 2"), kept());
    }

    @Test
    void bothMadeTheSameChange() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(2), NOON + 2 * HOUR);
        assertCounts(0, 0, List.of(), sync.sync());

        cloud.put(SAVE, save(3), NOON); // (only Steam's has changed since, however old it says it is)
        assertCounts(0, 1, List.of(), sync.sync());
        assertHere(SAVE, 3);
    }

    /** A new save made on each side since the last sync is no first sync: the newer one wins. */
    @Test
    void theSameNewSaveSlotOnBothSides() throws IOException {
        inStep();
        gameWrites(THIRD, 2, NOON + 2 * HOUR);
        cloud.put(THIRD, save(3), NOON + HOUR);

        assertCounts(1, 0, List.of(THIRD), sync.sync());

        assertOnSteam(THIRD, 2);
        assertEquals(List.of("CONFLICT ff13-02.dat 3"), kept());
    }

    @Test
    void eachSaveIsDecidedByItself() throws IOException {
        inStep();
        gameWrites(THIRD, 5, NOON);
        cloud.put(SAVE, save(2), NOON);
        cloud.put("ff13-07.dat", save(7), NOON);

        assertCounts(1, 2, List.of(), sync.sync());

        assertHere(SAVE, 2);
        assertOnSteam(THIRD, 5);
        assertHere("ff13-07.dat", 7);
    }

    // ---- the very first sync

    @Test
    void onTheFirstSyncSteamsWinsEvenWhenItIsOlder() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON + 9 * HOUR);
        cloud.put(SAVE, save(2), NOON);

        assertCounts(0, 1, List.of(SAVE), sync.sync());

        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 2);
        assertEquals(List.of("CONFLICT ff13-00.dat 1"), kept());
    }

    @Test
    void aFirstSyncCutShortGoesOnAsTheFirst() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        gameWrites(THIRD, 3, NOON + 9 * HOUR);
        cloud.put(THIRD, save(4), NOON);
        cloud.breaksAt = "download 1";
        assertEquals(State.OFFLINE, sync.sync().state());
        assertOnSteam(SAVE, 1);
        assertHere(THIRD, 3);

        assertEquals(State.DONE, open().sync().state());
        assertHere(THIRD, 4);
        assertEquals(List.of("CONFLICT ff13-02.dat 3"), kept());
    }

    @Test
    void anotherAccountsSyncIsOffAndThenItsFirst() throws IOException {
        inStep();
        account = "account=other\ntoken=t\n";
        assertFalse(sync.on());
        assertEquals(State.OFF, sync.sync().state());

        sync.switchOn();
        cloud.put(SAVE, save(2), NOON - HOUR);
        assertCounts(0, 1, List.of(SAVE), sync.sync());
        assertEquals(List.of("CONFLICT ff13-00.dat 1"), kept());
    }

    // ---- a save that is gone on one side

    @Test
    void nothingIsEverDeletedASaveGoneOnOneSideComesBack() throws IOException {
        inStep();
        Files.delete(saves.resolve(SAVE));
        assertCounts(0, 1, List.of(), sync.sync());
        assertHere(SAVE, 1);

        cloud.files.clear();
        assertCounts(1, 0, List.of(), sync.sync());
        assertOnSteam(SAVE, 1);
    }

    // ---- the Runtime and the Shared save folder

    /** The Runtime keeps the time of the save it takes in, which may be older than Steam's. */
    @Test
    void aSaveTheRuntimeTookInFromTheSharedSaveFolderIsAChangeHereAndNoConflict() throws IOException {
        sync.switchOn();
        cloud.put(SAVE, save(1), NOON);
        sync.sync();
        gameWrites(SAVE, 2, NOON - 24 * HOUR);

        assertCounts(1, 0, List.of(), sync.sync());

        assertOnSteam(SAVE, 2);
        assertEquals(List.of("APP ff13-00.dat 1"), kept());
    }

    /**
     * The Runtime takes in the Shared save folder's copy, which is the save that was replaced here, when it got there later than
     * the time that the save here has. A save from Steam with Steam's time would be undone by the next game.
     */
    @Test
    void aSaveFromSteamIsNewerHereThanAnythingInTheSharedSaveFolder() throws IOException {
        long before = System.currentTimeMillis() - 2000; // (some file systems have a time in whole seconds)
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON);

        sync.sync();

        assertTrue(Files.getLastModifiedTime(saves.resolve(SAVE)).toMillis() >= before);
    }

    /**
     * Steam's would get the time it came here, and the Runtime then take the newer save in the Shared save folder for older and
     * put Steam's over it.
     */
    @Test
    void aNewerSaveInTheSharedSaveFolderWaitsForTheGameAndIsThenSyncedLikeAnyOther() throws IOException {
        inStep();
        long synced = sync.lastSynced();
        cloud.put(SAVE, save(2), NOON + HOUR);
        cloud.put(THIRD, save(4), NOON);
        arrivesInTheSharedFolder(SAVE, save(3), NOON + 2 * HOUR);

        Result before = sync.sync();

        assertCounts(0, 1, List.of(), before);
        assertEquals("1 save came from Steam. 1 newer save is in the shared save folder: the next game takes it in, and it is synced after that.", before.text());
        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);
        assertHere(THIRD, 4);
        assertArrayEquals(save(3), Files.readAllBytes(shared.resolve(SAVE)));
        assertEquals(synced, sync.lastSynced());
        assertFalse(sync.due()); // (only a game changes anything about it, and that makes it due)

        sync.gameStarts();
        gameWrites(SAVE, 3, NOON + 2 * HOUR); // (the Runtime takes it in)
        later = HOUR;
        assertCounts(1, 0, List.of(SAVE), sync.sync());
        assertOnSteam(SAVE, 3);
        assertEquals(List.of("CONFLICT ff13-00.dat 2"), kept());
    }

    /** The game is about to replace the save here, so that one doesn't go to Steam any more either. */
    @Test
    void aSaveThatTheNextGameReplacesDoesNotGoToSteam() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        arrivesInTheSharedFolder(SAVE, save(3), NOON + 2 * HOUR);

        assertCounts(0, 0, List.of(), sync.sync());

        assertOnSteam(SAVE, 1);
        assertHere(SAVE, 2);
    }

    /** The game's save folder was emptied, or a slot is new: the Runtime takes in the one that is there. */
    @Test
    void aSaveThatOnlyTheSharedSaveFolderHasOnThisDeviceWaitsToo() throws IOException {
        inStep();
        cloud.put(THIRD, save(2), NOON);
        arrivesInTheSharedFolder(THIRD, save(3), NOON + HOUR);

        assertCounts(0, 0, List.of(), sync.sync());

        assertFalse(Files.exists(saves.resolve(THIRD)));
    }

    @Test
    void whatTheRuntimeWouldNotTakeInHoldsNothingUp() throws IOException {
        inStep();
        for (int i = 0; i < 4; i++) {
            shared = Files.createDirectories(app.resolve("shared" + i));
            if (i == 0) arrivesInTheSharedFolder(SAVE, save(9), NOON + 400); // (it got there in the second of the one here: the Runtime counts whole ones)
            if (i == 1) arrivesInTheSharedFolder(SAVE, new byte[12], System.currentTimeMillis() + HOUR);
            if (i == 2) arrivesInTheSharedFolder(SAVE, save(i + 1), System.currentTimeMillis() + HOUR); // (the same as here)
            if (i == 3) shared = null; // (Android doesn't let the App see into it)
            cloud.put(SAVE, save(i + 2), NOON + i * HOUR);
            assertCounts(0, 1, List.of(), sync.sync());
            assertHere(SAVE, i + 2);
        }
    }

    /** Steam's wins that one whatever its time, so there is nothing to wait for: the Runtime puts the other aside. */
    @Test
    void onTheFirstSyncSteamsWinsOverTheSharedSaveFolderToo() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON);
        arrivesInTheSharedFolder(SAVE, save(3), NOON + HOUR);

        assertCounts(0, 1, List.of(SAVE), sync.sync());

        assertHere(SAVE, 2);
        assertArrayEquals(save(3), Files.readAllBytes(shared.resolve(SAVE)));
    }

    /** The game's own files, and half of a save that is being written. */
    @Test
    void onlyTheGamesSavesAreTouched() throws IOException {
        inStep();
        Files.write(saves.resolve("ff13-00.dat.xrctmp"), save(8));
        Files.write(saves.resolve("notes.dat"), save(8));
        cloud.put("settings.dat", save(9), NOON);

        assertCounts(0, 0, List.of(), sync.sync());

        assertEquals(List.of(SAVE, "settings.dat"), List.copyOf(cloud.files.keySet()));
        assertFalse(Files.exists(saves.resolve("settings.dat")));
    }

    @Test
    void aFileThatIsNoWholeSaveNeverWins() throws IOException {
        inStep();
        Files.write(saves.resolve(SAVE), new byte[0]);
        assertCounts(0, 1, List.of(), sync.sync());
        assertHere(SAVE, 1);

        cloud.put(SAVE, new byte[12], NOON + HOUR);
        assertCounts(0, 0, List.of(), sync.sync());
        assertHere(SAVE, 1);
        assertEquals(12, cloud.bytes(SAVE).length);

        Files.write(saves.resolve(THIRD), new byte[12]);
        assertCounts(0, 0, List.of(), sync.sync());
        assertFalse(cloud.files.containsKey(THIRD));
    }

    /** Such saves would be left unseen, and new ones put beside them. */
    @Test
    void savesInAFolderOnSteamAreNotKnownAndNothingIsDone() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put("%WinAppDataLocal%SquareEnix\\FinalFantasyXIII\\save\\ff13-00.dat", save(2), NOON);

        assertEquals(State.FAILED, sync.sync().state());

        assertHere(SAVE, 1);
        assertFalse(cloud.files.containsKey(SAVE));
    }

    // ---- offline, and cut short

    @Test
    void offlineNothingIsTriedAndItIsStillDueOnceOnline() throws IOException {
        inStep();
        sync.gameStarts();
        gameRuns = true;
        gameWrites(SAVE, 2, NOON + HOUR);
        online = false;
        int before = steam.opened;

        assertEquals(State.OFFLINE, sync.sync().state());
        gameRuns = false;
        assertEquals(State.OFFLINE, sync.sync().state());
        assertEquals(before, steam.opened);
        assertTrue(open().due());

        online = true;
        later = HOUR;
        assertCounts(1, 0, List.of(), sync.sync());
        assertOnSteam(SAVE, 2);
        assertFalse(sync.due());
    }

    /** "Sync now" with no connection: the App does it once there is one. */
    @Test
    void aSyncThatFoundNoConnectionStaysDue() throws IOException {
        inStep();
        assertFalse(sync.due());
        online = false;
        assertEquals("Steam can't be reached now. Your saves are synced once it can.", sync.sync().text());
        assertTrue(open().due());
        online = true;
        sync.sync();
        assertFalse(open().due());
    }

    @Test
    void anUploadCutShortIsDoneAgainAndLeavesTheOldSaveThere() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.breaksAt = "upload 2";
        assertEquals(State.OFFLINE, sync.sync().state());
        assertOnSteam(SAVE, 1);

        assertCounts(1, 0, List.of(), open().sync());
        assertOnSteam(SAVE, 2);
        assertEquals(List.of("APP ff13-00.dat 1"), kept()); // (backed up once, not once for each try)
    }

    /** Steam has the save, and the App never heard so. */
    @Test
    void aSyncEndedBeforeItsRecordWasWrittenIsNoConflict() throws IOException {
        inStep();
        String old = record;
        gameWrites(SAVE, 2, NOON + HOUR);
        sync.sync();
        record = old;

        assertCounts(0, 0, List.of(), open().sync());
        gameWrites(SAVE, 3, NOON + 2 * HOUR);
        assertCounts(1, 0, List.of(), sync.sync());
    }

    @Test
    void savesSyncedBeforeTheConnectionWentStayInStep() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON + HOUR);
        cloud.put(THIRD, save(3), NOON);
        cloud.breaksAt = "download 2";
        assertEquals(State.OFFLINE, sync.sync().state());
        assertHere(SAVE, 2);
        assertFalse(Files.exists(saves.resolve(THIRD)));

        assertCounts(0, 1, List.of(), open().sync());
        assertHere(THIRD, 3);
    }

    @Test
    void aSaveThatArrivesDamagedReplacesNothing() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON + HOUR);
        cloud.garbled = save(9);

        assertEquals(State.FAILED, sync.sync().state());

        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);
    }

    @Test
    void whenSteamEndedTheSignInThePlayerIsTold() throws IOException {
        inStep();
        steam.logOnFails = io.whiterecomp.android.core.steam.SteamException.Kind.SIGNED_OUT;
        Result ended = sync.sync();
        assertEquals(State.SIGNED_OUT, ended.state());
        assertEquals("Steam ended this sign-in. Sign in again.", ended.text());
        assertEquals(State.SIGNED_OUT, sync.sync().state());
        assertTrue(sync.on()); // (signed in again, it goes on)
    }

    // ---- while the game runs

    @Test
    void aSaveWrittenDuringPlayGoesToSteamAtOnce() throws IOException {
        inStep();
        sync.gameStarts();
        gameRuns = true;
        gameWrites(SAVE, 2, NOON + HOUR);

        assertCounts(1, 0, List.of(), sync.sync());

        assertOnSteam(SAVE, 2);
        assertTrue(sync.due()); // (the game may write another before it ends)
    }

    @Test
    void aSaveHereIsNeverReplacedWhileTheGameRuns() throws IOException {
        inStep();
        sync.gameStarts();
        cloud.put(SAVE, save(2), NOON + HOUR);

        assertEquals(1, sync.sync().waiting()); // (Android doesn't list the game's process yet)
        later = HOUR;
        gameRuns = true;
        assertEquals(1, sync.sync().waiting());
        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);

        gameRuns = false;
        assertCounts(0, 1, List.of(), sync.sync());
        assertHere(SAVE, 2);
        assertFalse(sync.due());
    }

    /** The Player doesn't wait for the sync before Play. */
    @Test
    void aGameThatStartsDuringASyncKeepsItsSaves() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON + HOUR);
        cloud.whileDownloading = () -> {
            try {
                sync.gameStarts();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };

        assertEquals(State.STOPPED, sync.sync().state());

        assertHere(SAVE, 1);
        assertTrue(sync.due());
        assertEquals(0, steam.opened - steam.closed);
    }

    @Test
    void aSaveTheGameWroteDuringASyncIsNotReplaced() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON + HOUR);
        cloud.whileDownloading = () -> {
            try {
                gameWrites(SAVE, 3, NOON + 2 * HOUR);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        };

        assertEquals(State.STOPPED, sync.sync().state());
        assertHere(SAVE, 3);
    }

    // ---- switched off again

    @Test
    void switchedOffNothingAsksSteamAnyMore() throws IOException {
        inStep();
        int before = steam.opened;
        sync.switchOff();
        gameWrites(SAVE, 2, NOON + HOUR);
        assertEquals(State.OFF, sync.sync().state());
        assertEquals(before, steam.opened);

        sync.switchOn();
        assertEquals(before, steam.opened);
        assertCounts(1, 0, List.of(), sync.sync()); // (and what was in step is still known)
    }

    // ---- restoring a Backup

    @Test
    void aRestoredSaveGoesToSteamToo() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(3), NOON + 2 * HOUR);
        sync.sync();
        Backup mine = sync.backups().list().get(0);
        long before = System.currentTimeMillis() - 2000;

        assertEquals("", sync.restore(mine));

        assertHere(SAVE, 2);
        assertTrue(Files.getLastModifiedTime(saves.resolve(SAVE)).toMillis() >= before);
        assertEquals(List.of("APP ff13-00.dat 3", "CONFLICT ff13-00.dat 2"), kept());
        assertCounts(1, 0, List.of(), sync.sync());
        assertOnSteam(SAVE, 2);
    }

    @Test
    void aBackupCanBeRestoredWithTheSyncOffButNotUnderAGame() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON + HOUR);
        sync.sync();
        sync.switchOff();
        Backup old = sync.backups().list().get(0);

        gameRuns = true;
        assertEquals("The game is running. Quit it before you restore a backup: it doesn't expect its saves to change.", sync.restore(old));
        assertEquals(sync.restore(old), sync.whyNoRestore()); // (the page says so before anything is pressed)
        assertHere(SAVE, 2);

        gameRuns = false;
        assertEquals("", sync.whyNoRestore());
        assertEquals("", sync.restore(old));
        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);
    }

    /** Named as the Runtime names them, in the folder that it makes for them. */
    @Test
    void whatTheRuntimePutAsideCanBeRestoredToo() throws IOException {
        Path runtimes = Files.createDirectories(saves.resolveSibling("save_cloud_backup"));
        Files.write(runtimes.resolve("ff13-02.dat.shared-20251223-101500"), save(4));
        Files.write(runtimes.resolve("ff13-02.dat.local-20251223-101500.cloudtmp"), save(5));
        assertEquals(List.of("GAME ff13-02.dat 4"), kept());

        assertEquals("", sync.restore(sync.backups().list().get(0)));
        assertHere(THIRD, 4);
    }

    /** Android lists the game's process only after a moment, and with the sync off nothing else tells of Play. */
    @Test
    void fromPlayOnNothingIsRestoredWithTheSyncOffEither() throws IOException {
        gameWrites(SAVE, 1, NOON);
        Backup old = sync.backups().make(SAVE);
        gameWrites(SAVE, 2, NOON + HOUR);

        sync.gameStarts();

        assertFalse(sync.restore(old).isEmpty());
        assertHere(SAVE, 2);
        assertEquals("", record);
        later = HOUR;
        assertEquals("", sync.restore(old));
        assertHere(SAVE, 1);
    }

    @Test
    void theOneThatARestoreReplacesIsBackedUpWithItsDate() throws IOException {
        gameWrites(SAVE, 1, NOON);
        Backup old = sync.backups().make(SAVE);
        gameWrites(SAVE, 2, NOON + HOUR);

        assertEquals("", sync.restore(old));

        assertHere(SAVE, 1);
        assertEquals(List.of("APP ff13-00.dat 2", "PLAYER ff13-00.dat 1"), kept());
        assertEquals(NOON + HOUR, sync.backups().list().get(0).about().writtenAt());
    }

    @Test
    void backupsThatOutliveAnUninstallAreMadeAndRestoredToo(@TempDir Path documents) throws IOException {
        lasting = new SaveBackups.Lasting(documents.resolve("WhiteRecomp Backups"), file -> true);
        sync = open();
        gameWrites(SAVE, 1, NOON);
        Backup old = sync.backups().make(SAVE);
        gameWrites(SAVE, 2, NOON + HOUR);

        assertEquals("", sync.restore(old));

        assertHere(SAVE, 1);
        assertEquals(List.of("APP ff13-00.dat 2", "PLAYER ff13-00.dat 1"), kept());
        for (Backup b : sync.backups().list()) assertEquals(lasting.folder(), b.file().getParent());
    }

    @Test
    void whenItCanNotBeBackedUpNothingIsReplaced() throws IOException {
        Path runtimes = Files.createDirectories(saves.resolveSibling("save_cloud_backup"));
        Files.write(runtimes.resolve("ff13-00.dat.shared-20251223-101500"), save(4));
        gameWrites(SAVE, 2, NOON);
        Files.write(app.resolve(CloudSync.BACKUPS), new byte[1]); // (a file where the folder has to be)

        assertEquals("That backup can't be restored: this device's storage may be full. Your saves are as they were.", sync.restore(sync.backups().list().get(0)));

        assertHere(SAVE, 2);
    }

    @Test
    void aDamagedBackupReplacesNothing() throws IOException {
        gameWrites(SAVE, 1, NOON);
        Backup old = sync.backups().make(SAVE);
        gameWrites(SAVE, 2, NOON);
        byte[] damaged = Files.readAllBytes(old.file());
        damaged[1000]++;
        Files.write(old.file(), damaged);

        assertEquals("That backup is damaged. Your saves are as they were.", sync.restore(old));

        assertHere(SAVE, 2);
    }

    /** It is the oldest of the App's own: the one that makes room for the Save it replaces. */
    @Test
    void theOldestOfTheAppsOwnCanBeRestored() throws IOException {
        for (int i = 1; i <= 11; i++) {
            later += HOUR;
            gameWrites(SAVE, i, NOON + i * HOUR);
            sync.backups().keep(SaveBackups.Why.APP, SAVE, save(i), NOON);
        }
        gameWrites(SAVE, 99, NOON);
        List<Backup> all = sync.backups().list();
        Backup oldest = all.get(all.size() - 1);

        looksUntilItRuns = 1; // (a game starts in the middle of it)
        assertEquals("The game started meanwhile, and its saves are as they were.", sync.restore(oldest));
        assertHere(SAVE, 99);
        assertTrue(Files.exists(oldest.file()));
        assertEquals("", sync.restore(oldest));

        assertHere(SAVE, 1);
        assertEquals(10, kept().size());
        assertEquals("APP ff13-00.dat 99", kept().get(0));
    }

    /** It is no Save, so it is no Backup either, but it isn't thrown away. */
    @Test
    void whatLayInTheSavesPlaceIsPutAsideToo() throws IOException {
        gameWrites(SAVE, 1, NOON);
        Backup old = sync.backups().make(SAVE);
        Files.write(saves.resolve(SAVE), new byte[] {7, 7, 7});

        assertEquals("", sync.restore(old));

        assertHere(SAVE, 1);
        assertEquals(1, kept().size());
        try (var files = Files.list(app.resolve(CloudSync.BACKUPS))) {
            assertTrue(files.anyMatch(p -> p.toFile().length() == 3));
        }
    }

    /** One old save for each new one the Player makes: these alone are thinned out. */
    @Test
    void theNewestOldSavesAreKeptAndEveryOneThatLost() throws IOException {
        inStep();
        gameWrites(SAVE, 99, NOON + HOUR);
        cloud.put(SAVE, save(98), NOON);
        assertCounts(1, 0, List.of(SAVE), sync.sync());
        for (int i = 2; i <= 16; i++) {
            later += HOUR;
            gameWrites(SAVE, i, NOON + i * HOUR);
            assertCounts(1, 0, List.of(), sync.sync());
        }
        List<String> kept = kept();
        assertEquals("APP ff13-00.dat 15", kept.get(0));
        assertEquals("APP ff13-00.dat 6", kept.get(9));
        assertEquals(List.of("CONFLICT ff13-00.dat 98"), kept.subList(10, kept.size()));
    }

    /** The Runtime puts one aside for each save the Player makes, which must not hide the few that lost. */
    @Test
    void aShortListStillHasEverySaveThatLost() throws IOException {
        inStep();
        gameWrites(SAVE, 99, NOON + HOUR);
        cloud.put(SAVE, save(98), NOON);
        sync.sync();
        Path runtimes = Files.createDirectories(saves.resolveSibling("save_cloud_backup"));
        for (int i = 1; i <= 5; i++) Files.write(runtimes.resolve("ff13-00.dat.shared-2099010" + i + "-120000"), save(i));

        List<String> newest = new ArrayList<>();
        for (Backup b : sync.backups().newest(2)) newest.add(b.why() + " " + Files.readAllBytes(b.file())[0]);

        assertEquals(List.of("GAME 5", "GAME 4", "CONFLICT 98"), newest);
        assertEquals(6, kept().size());
    }

    @Test
    void eachBackupSaysWhatIsInIt() throws IOException {
        inStep();
        Files.write(saves.resolve(SAVE), MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", 1));
        Files.setLastModifiedTime(saves.resolve(SAVE), FileTime.fromMillis(NOON + HOUR));
        cloud.put(SAVE, save(98), NOON + 2 * HOUR);
        sync.sync();

        assertEquals(new SaveDescription("Chapter 1: A", "Here", "Play time 1:00:00"), sync.backups().list().get(0).description());
    }

    // ---- the list of the game's Saves

    @Test
    void theSavesAreListedWithNobodySignedInAndAnewEachTime() throws IOException {
        account = "";
        sync = open();
        assertEquals(List.of(), sync.saves());

        Files.write(saves.resolve(THIRD), MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:00:00", 1));
        assertEquals("Play time 1:00:00", sync.saves().get(0).description().playTime());
        Files.write(saves.resolve(THIRD), MadeUpSave.of("Chapter 1: A\n\nHere\nPlay Time: 001:10:00", 2));

        assertEquals("Save Data 03", sync.saves().get(0).title());
        assertEquals("Play time 1:10:00", sync.saves().get(0).description().playTime());
        assertEquals(0, steam.opened);
    }

    @Test
    void withoutTheStorageNothingIsKnownOfTheSaves() throws IOException {
        app = null;
        assertNull(sync.saves());
    }

    // ---- what the Player reads

    @Test
    void thePlayerReadsWhatWentWhere() throws IOException {
        inStep();
        assertEquals("Your saves are the same here and on Steam.", sync.sync().text());
        gameWrites(SAVE, 2, NOON + HOUR);
        assertEquals("1 save went to Steam.", sync.sync().text());
        gameWrites(THIRD, 2, NOON + HOUR);
        cloud.put(THIRD, save(3), NOON + 2 * HOUR);
        assertEquals("1 save came from Steam. Save Data 03 had changed here and on Steam: the one that was replaced is among the backups.", sync.sync().text());
        assertTrue(sync.lastSynced() > NOON);
    }
}
