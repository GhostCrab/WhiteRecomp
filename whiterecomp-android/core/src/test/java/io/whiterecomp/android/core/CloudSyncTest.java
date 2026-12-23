// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.CloudSync.State;
import io.whiterecomp.android.core.Conflict.Answer;
import io.whiterecomp.android.core.Conflict.Keep;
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
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The core's CloudSync over a real folder, with a scripted Steam: which save goes where, what the Player is asked, and what is kept of a save that
 * is replaced. */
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
    /** How often the sync's record can still be written before one time fails; -1 for always. */
    private int writesUntilFull = -1;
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
        public void write(String text) throws IOException {
            if (writesUntilFull >= 0 && writesUntilFull-- == 0) throw new IOException("no space left on the device");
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

    /** @param conflicts the saves that the Player is to be asked about */
    private static void assertCounts(int toSteam, int fromSteam, List<String> conflicts, Result result) {
        assertEquals(State.DONE, result.state(), result.problem());
        assertEquals(toSteam, result.toSteam());
        assertEquals(fromSteam, result.fromSteam());
        assertEquals(conflicts, result.conflicts().stream().map(Conflict::save).collect(Collectors.toList()));
    }

    /** Save 1 was in step; then it became 2 here and 3 on Steam. */
    private Conflict inConflict() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(3), NOON + 2 * HOUR);
        Result found = sync.sync();
        assertCounts(0, 0, List.of(SAVE), found);
        return found.conflicts().get(0);
    }

    private Result decide(Conflict shown, Keep keep) {
        return sync.settle(List.of(new Answer(shown, keep)));
    }

    private static byte[] described(int chapter, int what) {
        return MadeUpSave.of("Chapter " + chapter + ": A\n\nHere\nPlay Time: 00" + chapter + ":00:00", what);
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
    void whenBothChangedNeitherWinsWhateverTheTimesSay() throws IOException {
        inStep();
        long synced = sync.lastSynced();
        for (int hours : new int[] {0, 2}) { // (older here than Steam's, then newer)
            gameWrites(SAVE, 2, NOON + hours * HOUR);
            cloud.put(SAVE, save(3), NOON + HOUR);

            assertCounts(0, 0, List.of(SAVE), sync.sync());

            assertHere(SAVE, 2);
            assertOnSteam(SAVE, 3);
            assertEquals(List.of(), kept());
        }
        assertEquals(synced, sync.lastSynced()); // (not everything is in step)
        assertFalse(sync.due()); // (and no sync changes that, only the Player)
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

    @Test
    void theSameNewSaveSlotOnBothSidesIsAConflict() throws IOException {
        inStep();
        gameWrites(THIRD, 2, NOON + 2 * HOUR);
        cloud.put(THIRD, save(3), NOON + HOUR);

        assertCounts(0, 0, List.of(THIRD), sync.sync());

        assertHere(THIRD, 2);
        assertOnSteam(THIRD, 3);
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
    void onTheFirstSyncSteamsDoesNotWinEither() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON + 9 * HOUR);

        assertCounts(0, 0, List.of(SAVE), sync.sync());

        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);
        assertEquals(0, sync.lastSynced());
    }

    @Test
    void onTheFirstSyncTheSameSaveOnBothSidesIsInStep() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(1), NOON + HOUR);
        assertCounts(0, 0, List.of(), sync.sync());

        cloud.put(SAVE, save(2), NOON);
        assertCounts(0, 1, List.of(), sync.sync()); // (only Steam's has changed since)
        assertHere(SAVE, 2);
    }

    @Test
    void aFirstSyncCutShortGoesOnAsTheFirst() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        gameWrites(THIRD, 3, NOON);
        cloud.put(THIRD, save(4), NOON + 9 * HOUR);
        cloud.breaksAt = "upload 1";
        assertEquals(State.OFFLINE, sync.sync().state());

        assertCounts(1, 0, List.of(THIRD), open().sync());
        assertOnSteam(SAVE, 1);
        assertHere(THIRD, 3);
        assertOnSteam(THIRD, 4);
    }

    @Test
    void anotherAccountsSyncIsOffAndThenItsFirst() throws IOException {
        inConflict();
        assertEquals(1, sync.conflicts().size());
        account = "account=other\ntoken=t\n";
        assertFalse(sync.on());
        assertEquals(State.OFF, sync.sync().state());
        assertEquals(List.of(), sync.conflicts());

        sync.switchOn();
        assertEquals(List.of(), sync.conflicts()); // (what the other account's Steam has says nothing about this one's)
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON - HOUR);
        assertCounts(0, 0, List.of(SAVE), sync.sync());
        assertHere(SAVE, 1);
    }

    // ---- the Player decides a Conflict

    @Test
    void theQuestionShowsBothSides() throws IOException {
        sync.switchOn();
        Files.write(saves.resolve(SAVE), described(1, 1));
        Files.setLastModifiedTime(saves.resolve(SAVE), FileTime.fromMillis(NOON + HOUR));
        cloud.put(SAVE, described(8, 2), NOON);

        Conflict c = sync.sync().conflicts().get(0);

        assertEquals("Save Data 01", c.title());
        assertEquals(new SaveDescription("Chapter 1: A", "Here", "Play time 1:00:00"), c.here().description());
        assertEquals(NOON + HOUR, c.here().writtenAt());
        assertEquals(new SaveDescription("Chapter 8: A", "Here", "Play time 8:00:00"), c.there().description());
        assertEquals(NOON, c.there().writtenAt());
    }

    @Test
    void keepingThisDevicesGivesItToSteam() throws IOException {
        assertCounts(1, 0, List.of(), decide(inConflict(), Keep.HERE));

        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 2);
        assertEquals(NOON + HOUR, cloud.files.get(SAVE).changedAt());
        assertEquals(List.of("CONFLICT ff13-00.dat 3"), kept());
        assertEquals(NOON + 2 * HOUR, sync.backups().list().get(0).about().writtenAt());
        assertCounts(0, 0, List.of(), sync.sync());
    }

    @Test
    void keepingSteamsBringsItHere() throws IOException {
        assertCounts(0, 1, List.of(), decide(inConflict(), Keep.STEAMS));

        assertHere(SAVE, 3);
        assertOnSteam(SAVE, 3);
        assertEquals(List.of("CONFLICT ff13-00.dat 2"), kept());
        assertEquals(NOON + HOUR, sync.backups().list().get(0).about().writtenAt());
        assertCounts(0, 0, List.of(), sync.sync());
    }

    /** From then on it is a Save like any other. */
    @Test
    void afterAnAnswerOnlyWhatChangesNextIsLookedAt() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON);
        decide(sync.sync().conflicts().get(0), Keep.STEAMS);
        assertTrue(sync.lastSynced() > NOON); // (with the last answer everything is in step)

        gameWrites(SAVE, 3, NOON + HOUR);
        assertCounts(1, 0, List.of(), sync.sync());
        assertOnSteam(SAVE, 3);
    }

    @Test
    void anAnswerIsNotAppliedToASaveThatChangedHere() throws IOException {
        Conflict shown = inConflict();
        gameWrites(SAVE, 4, NOON + 3 * HOUR);

        for (Keep keep : Keep.values()) {
            Result result = decide(shown, keep);
            assertCounts(0, 0, List.of(SAVE), result);
            assertEquals(NOON + 3 * HOUR, result.conflicts().get(0).here().writtenAt()); // (the new facts)
            assertHere(SAVE, 4);
            assertOnSteam(SAVE, 3);
        }
        assertEquals(List.of(), kept());
    }

    @Test
    void anAnswerIsNotAppliedToASaveThatChangedOnSteam() throws IOException {
        Conflict shown = inConflict();
        cloud.put(SAVE, described(8, 4), NOON + 3 * HOUR);

        for (Keep keep : Keep.values()) {
            Result result = decide(shown, keep);
            assertCounts(0, 0, List.of(SAVE), result);
            assertEquals("Chapter 8: A", result.conflicts().get(0).there().description().chapter());
            assertEquals("Save Data 01 has changed meanwhile, so it was left as it is. Save Data 01 differs here and on Steam: it waits for your decision.", result.text());
            assertHere(SAVE, 2);
            assertArrayEquals(described(8, 4), cloud.bytes(SAVE));
        }
        assertEquals(List.of(), kept());
        assertEquals("Chapter 8: A", sync.conflicts().get(0).there().description().chapter());
    }

    /** It is no Conflict any more, but that isn't what the Player decided: the next sync settles it. */
    @Test
    void anAnswerIsNotAppliedEitherOnceThereIsNothingToDecide() throws IOException {
        Conflict shown = inConflict();
        cloud.put(SAVE, save(1), NOON); // (as it was when both were in step)

        assertCounts(0, 0, List.of(), decide(shown, Keep.STEAMS));
        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 1);
        assertEquals(List.of(), sync.conflicts());

        cloud.files.remove(SAVE);
        assertCounts(0, 0, List.of(), decide(shown, Keep.STEAMS));
        assertHere(SAVE, 2);
        cloud.put(SAVE, new byte[12], NOON);
        assertCounts(0, 0, List.of(), decide(shown, Keep.HERE));
        assertEquals(12, cloud.bytes(SAVE).length);
    }

    /** Another handheld's, in the moment after this one's Backup was made. */
    @Test
    void aSaveThatChangesOnSteamDuringTheAnswerIsNotReplaced() throws IOException {
        Conflict shown = inConflict();
        cloud.onceDownloaded = () -> {
            cloud.onceDownloaded = () -> {};
            cloud.put(SAVE, save(5), NOON + 5 * HOUR);
        };

        assertCounts(0, 0, List.of(SAVE), decide(shown, Keep.HERE));

        assertOnSteam(SAVE, 5);
        assertHere(SAVE, 2);
    }

    @Test
    void aConflictHoldsUpNoOtherSave() throws IOException {
        inConflict();
        gameWrites(THIRD, 5, NOON);
        cloud.put("ff13-07.dat", save(7), NOON);

        assertCounts(1, 1, List.of(SAVE), sync.sync());

        assertOnSteam(THIRD, 5);
        assertHere("ff13-07.dat", 7);
        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 3);
    }

    @Test
    void ofSeveralOnlyTheAnsweredOnesAreSettledAndTheOthersWait() throws IOException {
        sync.switchOn();
        for (String name : List.of(SAVE, "ff13-01.dat", THIRD)) {
            gameWrites(name, 1, NOON);
            cloud.put(name, save(2), NOON);
        }
        Result found = sync.sync();
        assertEquals("3 saves differ here and on Steam: they wait for your decision.", found.text());
        List<Conflict> all = found.conflicts();

        assertCounts(1, 1, List.of(), sync.settle(List.of(new Answer(all.get(0), Keep.HERE), new Answer(all.get(2), Keep.STEAMS))));

        assertOnSteam(SAVE, 1);
        assertHere(THIRD, 2);
        assertHere("ff13-01.dat", 1);
        assertOnSteam("ff13-01.dat", 2);
        assertEquals(0, sync.lastSynced());
        assertCounts(0, 0, List.of("ff13-01.dat"), open().sync()); // (asked about again before the next Play)
    }

    /** What waits is known without asking Steam, also when the App was closed meanwhile. */
    @Test
    void aConflictThatWaitsIsRememberedWithBothSides() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, described(8, 3), NOON + 2 * HOUR);
        Conflict found = sync.sync().conflicts().get(0);
        int before = steam.opened;

        assertEquals(List.of(found), open().conflicts());

        Files.write(saves.resolve(SAVE), described(2, 4)); // (played on: the question shows the save there is now)
        assertEquals("Chapter 2: A", open().conflicts().get(0).here().description().chapter());
        assertEquals("Chapter 8: A", open().conflicts().get(0).there().description().chapter());
        Files.write(saves.resolve(SAVE), described(8, 3));
        assertEquals(List.of(), open().conflicts());
        Files.delete(saves.resolve(SAVE));
        assertEquals(List.of(), open().conflicts());
        assertEquals(before, steam.opened);
    }

    @Test
    void nothingWaitsOnceItWasDecidedOrTheSyncIsOff() throws IOException {
        Conflict c = inConflict();
        assertEquals(1, sync.conflicts().size());
        sync.switchOff();
        assertEquals(List.of(), sync.conflicts());
        assertEquals(State.OFF, decide(c, Keep.STEAMS).state());
        assertHere(SAVE, 2);

        sync.switchOn();
        assertEquals(State.DONE, decide(c, Keep.STEAMS).state());
        assertEquals(List.of(), sync.conflicts());
    }

    /** Steam's is fetched to describe it, and once is enough. */
    @Test
    void aWaitingConflictIsNotDownloadedWithEachSync() throws IOException {
        inConflict();
        sync.sync();
        open().sync();
        assertEquals(1, cloud.calls("download"));
        cloud.put(SAVE, save(4), NOON);
        sync.sync();
        assertEquals(2, cloud.calls("download"));
    }

    /** The Player can still decide by the dates, and an answer fetches the whole save again. */
    @Test
    void aConflictWhoseSaveOnSteamCanNotBeReadIsAskedAboutAllTheSame() throws IOException {
        inStep();
        gameWrites(SAVE, 2, NOON + HOUR);
        gameWrites(THIRD, 5, NOON);
        cloud.put(SAVE, described(8, 3), NOON + 2 * HOUR);
        cloud.garbled = save(9);

        Result result = sync.sync();

        assertCounts(1, 0, List.of(SAVE), result);
        assertFalse(result.conflicts().get(0).there().description().known());
        assertEquals(State.FAILED, decide(result.conflicts().get(0), Keep.STEAMS).state());
        assertEquals(State.FAILED, decide(result.conflicts().get(0), Keep.HERE).state());
        assertHere(SAVE, 2);
        assertArrayEquals(described(8, 3), cloud.bytes(SAVE));
        assertEquals(List.of(), kept());

        cloud.garbled = null;
        assertEquals("Chapter 8: A", sync.sync().conflicts().get(0).there().description().chapter());
    }

    @Test
    void withoutAConnectionAnAnswerChangesNothing() throws IOException {
        Conflict shown = inConflict();
        online = false;
        Result result = decide(shown, Keep.HERE);
        assertEquals(State.OFFLINE, result.state());
        assertEquals("Steam can't be reached now. Once it can, decide again what still waits.", result.text());
        assertEquals(1, sync.conflicts().size());
        assertOnSteam(SAVE, 3);
    }

    @Test
    void underAGameAnAnswerChangesNothing() throws IOException {
        Conflict shown = inConflict();
        assertEquals("", sync.whyNoAnswer());
        gameRuns = true;
        int before = steam.opened;
        for (Keep keep : Keep.values()) {
            Result result = decide(shown, keep);
            assertEquals(State.FAILED, result.state());
            assertEquals("The game is running. Quit it before you decide: it doesn't expect its saves to change.", result.text());
            assertEquals(result.text(), sync.whyNoAnswer());
        }
        assertEquals(before, steam.opened);
        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 3);
    }

    /** The Player doesn't wait for it, and plays. */
    @Test
    void aGameThatStartsDuringTheAnswerKeepsItsSaves() throws IOException {
        for (Keep keep : Keep.values()) {
            record = "";
            cloud.files.clear();
            later += HOUR; // (the game before is over)
            Conflict shown = inConflict();
            cloud.whileDownloading = () -> {
                try {
                    sync.gameStarts();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            };
            assertEquals(State.STOPPED, decide(shown, keep).state());
            cloud.whileDownloading = () -> {};
            assertHere(SAVE, 2);
            assertOnSteam(SAVE, 3);
            // (to keep both is something that the next sync can do by itself)
            assertEquals(keep == Keep.BOTH ? 0 : 1, sync.conflicts().size());
            assertEquals(keep == Keep.BOTH, sync.sync().waiting() == 1);
            for (Backup b : sync.backups().list()) sync.backups().delete(b);
        }
    }

    /**
     * Whatever ends it, and wherever: at every moment both saves are somewhere, whole; and done again, it ends as the Player decided,
     * with the other one among the Backups once.
     */
    @Test
    void anAnswerCutShortAnywhereLosesNothing() throws IOException {
        int cuts = 0;
        for (Keep keep : List.of(Keep.HERE, Keep.STEAMS)) { // (both: keepingBothCutShortAnywhereIsFinishedByTheNextSync)
            for (String at : List.of("files 1", "download 1", "files 2", "upload 1", "record 0", "record 1", "record 2", "record 3", "backup")) {
                record = "";
                cloud.reset();
                sync = open();
                Files.deleteIfExists(saves.resolve(SAVE));
                Conflict shown = inConflict();
                cloud.forgetCalls();
                if (at.startsWith("record")) writesUntilFull = Integer.parseInt(at.substring(7));
                else if (at.equals("backup")) {
                    Files.deleteIfExists(app.resolve(CloudSync.BACKUPS));
                    Files.write(app.resolve(CloudSync.BACKUPS), new byte[1]); // (a file where the folder has to be)
                } else cloud.breaksAt = at;

                Result cut = decide(shown, keep);

                writesUntilFull = -1;
                cloud.breaksAt = "";
                if (at.equals("backup")) {
                    assertEquals(State.FAILED, cut.state());
                    assertHere(SAVE, 2);
                    assertOnSteam(SAVE, 3);
                    Files.delete(app.resolve(CloudSync.BACKUPS));
                }
                if (cut.state() != State.DONE) cuts++;
                String where = keep + " at " + at;
                List<String> somewhere = new ArrayList<>(kept());
                somewhere.add("here " + Files.readAllBytes(saves.resolve(SAVE))[0]);
                somewhere.add("there " + cloud.bytes(SAVE)[0]);
                assertTrue(somewhere.stream().anyMatch(s -> s.endsWith(" 2")), where + ": " + somewhere);
                assertTrue(somewhere.stream().anyMatch(s -> s.endsWith(" 3")), where + ": " + somewhere);

                sync = open();
                Result next = sync.sync();
                if (!next.conflicts().isEmpty()) next = decide(next.conflicts().get(0), keep);
                assertCounts(next.toSteam(), next.fromSteam(), List.of(), next);
                assertHere(SAVE, keep == Keep.HERE ? 2 : 3);
                assertOnSteam(SAVE, keep == Keep.HERE ? 2 : 3);
                assertEquals(List.of("CONFLICT ff13-00.dat " + (keep == Keep.HERE ? 3 : 2)), kept(), where);
                assertEquals(List.of(), sync.conflicts());
                for (Backup b : sync.backups().list()) sync.backups().delete(b);
            }
        }
        assertTrue(cuts >= 14, "only " + cuts + " were cut short"); // (or this proves nothing)
    }

    // ---- both are kept

    @Test
    void keepingBothMovesThisDevicesToTheLowestFreeNumberAndLeavesSteamsWhereItIs() throws IOException {
        Conflict shown = inConflict();
        assertEquals("ff13-01.dat", shown.movesTo());

        assertCounts(1, 1, List.of(), decide(shown, Keep.BOTH));

        assertHere(SAVE, 3);
        assertOnSteam(SAVE, 3);
        assertHere("ff13-01.dat", 2);
        assertOnSteam("ff13-01.dat", 2);
        assertEquals(List.of(), sync.conflicts());
        assertTrue(sync.lastSynced() > NOON);
    }

    /** Whether it is the game's here, Steam's, or waits for the next game in the Shared save folder. */
    @Test
    void theNumberIsFreeHereOnSteamAndInTheSharedSaveFolder() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON);
        Files.write(saves.resolve("ff13-01.dat"), new byte[12]); // (not whole, but something of the game's)
        cloud.put("ff13-02.dat", new byte[12], NOON);
        arrivesInTheSharedFolder("ff13-03.dat", save(6), NOON);
        gameWrites("ff13-05.dat", 7, NOON);

        Conflict found = sync.sync().conflicts().get(0);

        assertEquals("ff13-04.dat", found.movesTo());
        assertEquals("ff13-06.dat", found.free().get(1));
        assertEquals(List.of(found), open().conflicts()); // (also without asking Steam)
        decide(found, Keep.BOTH);
        assertHere("ff13-04.dat", 1);
        assertOnSteam("ff13-04.dat", 1);
        assertEquals(12, Files.size(saves.resolve("ff13-01.dat")));
        assertEquals(12, cloud.bytes("ff13-02.dat").length);
        assertFalse(Files.exists(shared.resolve("ff13-04.dat"))); // (that folder is the Runtime's)
    }

    /** The game knows 00 to 98. */
    @Test
    void withNoFreeNumberBothCanNotBeKept() throws IOException {
        sync.switchOn();
        for (int i = 1; i < 98; i++) gameWrites(String.format("ff13-%02d.dat", i), 1, NOON);
        gameWrites(SAVE, 2, NOON);
        cloud.put(SAVE, save(3), NOON);
        Conflict last = sync.sync().conflicts().get(0);
        assertEquals(List.of("ff13-98.dat"), last.free());

        gameWrites("ff13-98.dat", 1, NOON);
        Conflict none = sync.sync().conflicts().get(0);
        assertEquals("", none.movesTo());
        Result refused = decide(none, Keep.BOTH);
        assertCounts(0, 0, List.of(SAVE), refused);
        assertEquals("No number is free, so Save Data 01 was left as it is.", refused.problem());
        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 3);
        assertFalse(Files.exists(saves.resolve("ff13-99.dat")));
    }

    @Test
    void afterBothWereKeptTheyAreOrdinarySaves() throws IOException {
        decide(inConflict(), Keep.BOTH);
        assertCounts(0, 0, List.of(), open().sync());

        gameWrites(SAVE, 4, NOON + 3 * HOUR);
        cloud.put("ff13-01.dat", save(5), NOON + 3 * HOUR);
        assertCounts(1, 1, List.of(), sync.sync());
        assertOnSteam(SAVE, 4);
        assertHere("ff13-01.dat", 5);

        gameWrites("ff13-01.dat", 6, NOON + 4 * HOUR);
        cloud.put("ff13-01.dat", save(7), NOON + 4 * HOUR);
        assertCounts(0, 0, List.of("ff13-01.dat"), sync.sync());
    }

    @Test
    void theMovedOneKeepsItsDateHereAndOnSteam() throws IOException {
        decide(inConflict(), Keep.BOTH);

        assertEquals(NOON + HOUR, cloud.files.get("ff13-01.dat").changedAt());
        assertEquals(List.of(NOON + 2 * HOUR, NOON + HOUR), sync.saves().stream().map(Save::writtenAt).collect(Collectors.toList()));
        // (the Runtime goes by the file's own time: it must be later than anything in the Shared save folder)
        assertTrue(Files.getLastModifiedTime(saves.resolve("ff13-01.dat")).toMillis() > NOON + 2 * HOUR);
    }

    @Test
    void severalAtOnceEachGetANumberOfTheirOwn() throws IOException {
        sync.switchOn();
        for (String name : List.of(SAVE, "ff13-01.dat")) {
            gameWrites(name, name.equals(SAVE) ? 1 : 2, NOON);
            cloud.put(name, save(name.equals(SAVE) ? 3 : 4), NOON);
        }
        ConflictQuestions questions = new ConflictQuestions(sync.sync().conflicts());
        questions.answer(Keep.BOTH);
        questions.answer(Keep.BOTH);

        assertCounts(2, 2, List.of(), sync.settle(questions.answers()));

        assertHere(SAVE, 3);
        assertHere("ff13-01.dat", 4);
        assertOnSteam("ff13-02.dat", 1);
        assertOnSteam("ff13-03.dat", 2);
    }

    /** The Player was told a number: it isn't quietly another one. */
    @Test
    void whenTheNumberIsTakenMeanwhileNothingMovesAndTheQuestionComesAgain() throws IOException {
        Conflict shown = inConflict();
        cloud.put("ff13-01.dat", save(9), NOON);

        Result result = decide(shown, Keep.BOTH);

        assertCounts(0, 0, List.of(SAVE), result);
        assertEquals("ff13-02.dat", result.conflicts().get(0).movesTo());
        assertEquals("Save Data 02 isn't free any more, so Save Data 01 was left as it is. Save Data 01 differs here and on Steam: it waits for your decision.", result.text());
        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 3);
        assertOnSteam("ff13-01.dat", 9);
        assertEquals("ff13-02.dat", open().conflicts().get(0).movesTo());
    }

    /** Another handheld's, sent in the moment before this one's: they differ, so that is asked about. */
    @Test
    void aSaveThatArrivesOnSteamUnderTheNewNumberIsNotReplaced() throws IOException {
        Conflict shown = inConflict();
        cloud.onceDownloaded = () -> cloud.put("ff13-01.dat", save(9), NOON);

        assertCounts(0, 1, List.of("ff13-01.dat"), decide(shown, Keep.BOTH));

        assertHere("ff13-01.dat", 2);
        assertOnSteam("ff13-01.dat", 9);
        assertHere(SAVE, 3);
    }

    /** Also when it is what this number held long ago: that says nothing about the Save that has just moved there. */
    @Test
    void whatTheNewNumberOnceHeldDecidesNothing() throws IOException {
        inStep();
        gameWrites("ff13-01.dat", 9, NOON);
        sync.sync();
        Files.delete(saves.resolve("ff13-01.dat")); // (by the Player, here and on Steam)
        cloud.files.remove("ff13-01.dat");
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(3), NOON + 2 * HOUR);
        Conflict shown = sync.sync().conflicts().get(0);
        assertEquals("ff13-01.dat", shown.movesTo());
        cloud.onceDownloaded = () -> cloud.put("ff13-01.dat", save(9), NOON);

        assertCounts(0, 1, List.of("ff13-01.dat"), decide(shown, Keep.BOTH));

        assertOnSteam("ff13-01.dat", 9);
        assertHere("ff13-01.dat", 2);
    }

    /**
     * Whatever ends it, and wherever: at every moment both Saves are whole somewhere, and the next sync does the rest or, when nothing was
     * begun, asks again. It never ends with a second copy.
     */
    @Test
    void keepingBothCutShortAnywhereIsFinishedByTheNextSync() throws IOException {
        List<String> askedAgain = new ArrayList<>();
        List<String> finished = new ArrayList<>();
        for (String at : List.of("files 1", "download 1", "record 0", "looks 1", "looks 2", "record 1", "record 2", "files 2", "upload 1", "record 3", "record 4", "backup")) {
            startAnew();
            Conflict shown = inConflict();
            cloud.forgetCalls();
            if (at.startsWith("record")) writesUntilFull = Integer.parseInt(at.substring(7));
            else if (at.startsWith("looks")) looksUntilItRuns = Integer.parseInt(at.substring(6));
            else if (at.equals("backup")) {
                Files.deleteIfExists(app.resolve(CloudSync.BACKUPS));
                Files.write(app.resolve(CloudSync.BACKUPS), new byte[1]);
            } else cloud.breaksAt = at;

            Result cut = decide(shown, Keep.BOTH);

            boolean ended = writesUntilFull == -1 && !at.startsWith("looks") || looksUntilItRuns == -1 && at.startsWith("looks");
            assertTrue(ended, at + " never came"); // (or it proves nothing)
            assertTrue(cut.state() != State.DONE, at);
            writesUntilFull = -1;
            looksUntilItRuns = -1;
            cloud.breaksAt = "";
            if (at.equals("backup")) Files.delete(app.resolve(CloudSync.BACKUPS));
            List<Integer> somewhere = everywhere();
            assertTrue(somewhere.contains(2) && somewhere.contains(3), at + ": " + somewhere);

            sync = open();
            boolean waits = !sync.conflicts().isEmpty();
            Result next = sync.sync();
            assertEquals(waits, !next.conflicts().isEmpty(), at); // (what is listed as waiting is what is asked about)
            (waits ? askedAgain : finished).add(at);
            if (waits) next = decide(next.conflicts().get(0), Keep.BOTH);
            assertCounts(next.toSteam(), next.fromSteam(), List.of(), next);
            assertBothKeptOnce(at);
            assertCounts(0, 0, List.of(), sync.sync());
            assertBothKeptOnce(at);
        }
        assertEquals(List.of("files 1", "download 1", "record 0", "backup"), askedAgain);
        assertEquals(8, finished.size());
    }

    private void startAnew() throws IOException {
        record = "";
        cloud.reset();
        sync = open();
        for (Backup b : sync.backups().list()) sync.backups().delete(b);
        for (Save s : Save.in(saves)) Files.delete(saves.resolve(s.name()));
        for (Save s : Save.in(shared)) Files.delete(shared.resolve(s.name()));
    }

    /** What the Saves here, on Steam and in the Backups are. */
    private List<Integer> everywhere() throws IOException {
        List<Integer> found = new ArrayList<>();
        for (Save s : Save.in(saves)) found.add((int) Files.readAllBytes(saves.resolve(s.name()))[0]);
        for (ScriptedCloud.File f : cloud.files.values()) found.add((int) f.bytes()[0]);
        for (Backup b : sync.backups().list()) found.add((int) sync.backups().read(b)[0]);
        return found;
    }

    private void assertBothKeptOnce(String where) throws IOException {
        assertEquals(List.of(SAVE, "ff13-01.dat"), sync.saves().stream().map(Save::name).collect(Collectors.toList()), where);
        assertEquals(List.of(SAVE, "ff13-01.dat"), new ArrayList<>(cloud.files.keySet()), where);
        assertHere(SAVE, 3);
        assertOnSteam(SAVE, 3);
        assertHere("ff13-01.dat", 2);
        assertOnSteam("ff13-01.dat", 2);
        assertEquals(List.of("APP ff13-00.dat 2"), kept(), where);
    }

    /** This device's is under its new number, and Steam's hasn't come yet. */
    private Conflict bothKeptHalfway() throws IOException {
        Conflict shown = inConflict();
        looksUntilItRuns = 2;
        Result cut = decide(shown, Keep.BOTH);
        looksUntilItRuns = -1;
        assertEquals(State.STOPPED, cut.state());
        assertEquals("What you decided was cut short: the next sync goes on with it.", cut.text());
        assertHere(SAVE, 2);
        assertHere("ff13-01.dat", 2);
        assertTrue(sync.due());
        return shown;
    }

    /** The one with the new number can go at once; Steam's comes when the game is over. */
    @Test
    void underAGameTheRestOfKeepingBothWaits() throws IOException {
        bothKeptHalfway();
        gameRuns = true;

        Result during = sync.sync();

        assertCounts(1, 0, List.of(), during);
        assertEquals(1, during.waiting());
        assertHere(SAVE, 2);
        assertOnSteam("ff13-01.dat", 2);
        gameRuns = false;
        assertCounts(0, 1, List.of(), sync.sync());
        assertBothKeptOnce("after the game");
    }

    /** The decision was about another Save on Steam; but this device's has its new number already, and gets no second one. */
    @Test
    void whenSteamsChangesHalfwayTheQuestionComesAgainAndMovesNothingTwice() throws IOException {
        bothKeptHalfway();
        cloud.put(SAVE, save(4), NOON + 5 * HOUR);

        Result again = sync.sync();
        assertCounts(1, 0, List.of(SAVE), again);
        assertHere(SAVE, 2);
        assertEquals("ff13-01.dat", again.conflicts().get(0).movesTo());
        assertCounts(0, 1, List.of(), decide(again.conflicts().get(0), Keep.BOTH));

        assertHere(SAVE, 4);
        assertHere("ff13-01.dat", 2);
        assertEquals(2, sync.saves().size());
        assertEquals(2, cloud.files.size());
    }

    @Test
    void theSameAnswerAgainHalfwayMovesNothingTwice() throws IOException {
        Conflict shown = bothKeptHalfway();
        assertCounts(1, 1, List.of(), decide(shown, Keep.BOTH));
        assertBothKeptOnce("again");
    }

    /** Played on halfway: that is no Save the Player has decided about. */
    @Test
    void aSaveThatWasPlayedOnHalfwayIsAskedAbout() throws IOException {
        bothKeptHalfway();
        gameWrites(SAVE, 5, NOON + 5 * HOUR);
        Result again = sync.sync();
        assertCounts(1, 0, List.of(SAVE), again);
        assertHere(SAVE, 5);
        assertOnSteam(SAVE, 3);
        assertOnSteam("ff13-01.dat", 2);
        assertEquals("ff13-02.dat", again.conflicts().get(0).movesTo());

        startAnew();
        bothKeptHalfway();
        gameWrites("ff13-01.dat", 6, NOON + 5 * HOUR); // (the moved one)
        again = sync.sync();
        assertCounts(1, 0, List.of(SAVE), again);
        assertHere(SAVE, 2);
        assertHere("ff13-01.dat", 6);
    }

    /** Then the next game puts another Save over the moved one: Steam's doesn't replace the only other copy before that. */
    @Test
    void aNewerSaveInTheSharedSaveFolderUnderTheNewNumberStopsTheRest() throws IOException {
        bothKeptHalfway();
        arrivesInTheSharedFolder("ff13-01.dat", save(8), System.currentTimeMillis() + HOUR);

        Result result = sync.sync();

        assertCounts(0, 0, List.of(SAVE), result);
        assertEquals(1, result.notTakenIn());
        assertHere(SAVE, 2);
        assertEquals("ff13-02.dat", result.conflicts().get(0).movesTo());
    }

    // ---- nothing is replaced before its Backup is whole

    @Test
    void whenItCanNotBeBackedUpASyncReplacesNothing() throws IOException {
        inStep();
        Files.write(app.resolve(CloudSync.BACKUPS), new byte[1]); // (a file where the folder has to be)

        cloud.put(SAVE, save(2), NOON);
        assertEquals(State.FAILED, sync.sync().state());
        assertHere(SAVE, 1);

        cloud.put(SAVE, save(1), NOON);
        gameWrites(SAVE, 3, NOON);
        assertEquals(State.FAILED, sync.sync().state());
        assertOnSteam(SAVE, 1);
    }

    /** It came there after the sync had asked for the list, so nothing of it is among the Backups. */
    @Test
    void aSaveThatArrivesOnSteamDuringASyncIsNotReplaced() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON);
        gameWrites(THIRD, 5, NOON);
        cloud.onceDownloaded = () -> cloud.put(THIRD, save(6), NOON);

        assertCounts(0, 1, List.of(THIRD), sync.sync());

        assertOnSteam(THIRD, 6);
        assertHere(THIRD, 5);
    }

    // ---- when a save was written

    /** Its file has the time it came here, for the Runtime's sake. */
    @Test
    void aSaveFromSteamHasTheDateThatSteamHasForIt() throws IOException {
        sync.switchOn();
        cloud.put(SAVE, save(2), NOON);
        sync.sync();
        assertEquals(NOON, open().saves().get(0).writtenAt());

        cloud.put(SAVE, save(3), NOON + HOUR);
        sync.sync();
        assertEquals(NOON + HOUR, sync.saves().get(0).writtenAt());
        assertEquals(NOON, sync.backups().list().get(0).about().writtenAt()); // (the one that was replaced)
        assertEquals(NOON + HOUR, sync.backups().make(SAVE).about().writtenAt());

        gameWrites(SAVE, 4, NOON + 3 * HOUR);
        assertEquals(NOON + 3 * HOUR, sync.saves().get(0).writtenAt());
        cloud.put(SAVE, save(5), NOON);
        assertEquals(NOON + 3 * HOUR, sync.sync().conflicts().get(0).here().writtenAt());
    }

    @Test
    void theDateIsRightInTheQuestionToo() throws IOException {
        inStep();
        cloud.put(SAVE, save(2), NOON + HOUR);
        sync.sync();
        account = "account=other\ntoken=t\n"; // (whose Steam has another one)
        sync.switchOn();
        cloud.put(SAVE, save(3), NOON);

        assertEquals(NOON + HOUR, sync.sync().conflicts().get(0).here().writtenAt());
    }

    @Test
    void theDateIsKnownAgainAfterASyncThatWasCutShort() throws IOException {
        inStep();
        String old = record;
        cloud.put(SAVE, save(2), NOON + HOUR);
        sync.sync();
        record = old; // (the save is here, and the App never wrote that down)

        open().sync();

        assertEquals(NOON + HOUR, sync.saves().get(0).writtenAt());
    }

    @Test
    void aRestoredSaveKeepsItsDate() throws IOException {
        gameWrites(SAVE, 1, NOON);
        Backup old = sync.backups().make(SAVE);
        gameWrites(SAVE, 2, NOON + HOUR);
        sync.restore(old);
        assertEquals(NOON, open().saves().get(0).writtenAt());

        sync.switchOn(); // (which starts a record for that account)
        assertEquals(NOON, sync.saves().get(0).writtenAt());
        sync.sync();
        assertEquals(NOON, cloud.files.get(SAVE).changedAt());
    }

    // ---- a Conflict during play

    @Test
    void aConflictFoundDuringPlayWaitsForTheLauncher() throws IOException {
        inStep();
        sync.gameStarts();
        gameRuns = true;
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(3), NOON + 2 * HOUR);

        assertCounts(0, 0, List.of(SAVE), sync.sync());
        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 3);
        assertTrue(sync.due());

        gameRuns = false;
        later = HOUR;
        assertEquals(1, open().conflicts().size());
        assertCounts(0, 1, List.of(), decide(sync.sync().conflicts().get(0), Keep.STEAMS));
        assertHere(SAVE, 3);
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
        inStep();
        cloud.put(SAVE, save(2), NOON);

        assertCounts(0, 1, List.of(), sync.sync());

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
        assertCounts(0, 0, List.of(SAVE), sync.sync()); // (Steam's had changed as well)
        assertHere(SAVE, 3);
        assertOnSteam(SAVE, 2);
    }

    /** Whatever the Player answers, the next game would put the shared one over it. */
    @Test
    void aConflictIsNotAskedAboutWhileANewerSaveIsInTheSharedSaveFolder() throws IOException {
        Conflict shown = inConflict();
        arrivesInTheSharedFolder(SAVE, save(4), NOON + 3 * HOUR);

        assertEquals(List.of(), sync.conflicts());
        for (Keep keep : Keep.values()) {
            Result result = decide(shown, keep);
            assertCounts(0, 0, List.of(), result);
            assertEquals(1, result.notTakenIn());
        }
        assertCounts(0, 0, List.of(), sync.sync());

        assertHere(SAVE, 2);
        assertOnSteam(SAVE, 3);
        assertEquals(List.of(), kept());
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

    @Test
    void onTheFirstSyncToTheSharedSaveFoldersComesFirst() throws IOException {
        sync.switchOn();
        gameWrites(SAVE, 1, NOON);
        cloud.put(SAVE, save(2), NOON);
        arrivesInTheSharedFolder(SAVE, save(3), NOON + HOUR);

        Result result = sync.sync();

        assertCounts(0, 0, List.of(), result);
        assertEquals(1, result.notTakenIn());
        assertHere(SAVE, 1);
        assertOnSteam(SAVE, 2);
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
        decide(inConflict(), Keep.STEAMS);
        Backup mine = sync.backups().list().get(0);
        long before = System.currentTimeMillis() - 2000;

        assertEquals("", sync.restore(mine));

        assertHere(SAVE, 2);
        assertTrue(Files.getLastModifiedTime(saves.resolve(SAVE)).toMillis() >= before);
        assertEquals(List.of("APP ff13-00.dat 3", "CONFLICT ff13-00.dat 2"), kept());
        assertCounts(1, 0, List.of(), sync.sync());
        assertOnSteam(SAVE, 2);
    }

    /** It is what both sides had last, but the Player has just chosen it: that is no sign that only Steam's changed. */
    @Test
    void aRestoredSaveIsNotReplacedBySteamsWithoutAQuestion() throws IOException {
        inStep();
        Backup old = sync.backups().make(SAVE);
        gameWrites(SAVE, 2, NOON + HOUR);
        cloud.put(SAVE, save(3), NOON + 2 * HOUR);

        assertEquals("", sync.restore(old));

        assertCounts(0, 0, List.of(SAVE), sync.sync());
        assertHere(SAVE, 1);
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
        assertCounts(1, 0, List.of(), decide(inConflict(), Keep.HERE));
        for (int i = 4; i <= 16; i++) {
            later += HOUR;
            gameWrites(SAVE, i, NOON + i * HOUR);
            assertCounts(1, 0, List.of(), sync.sync());
        }
        List<String> kept = kept();
        assertEquals("APP ff13-00.dat 15", kept.get(0));
        assertEquals("APP ff13-00.dat 6", kept.get(9));
        assertEquals(List.of("CONFLICT ff13-00.dat 3"), kept.subList(10, kept.size()));
    }

    /** The Runtime puts one aside for each save the Player makes, which must not hide the few that lost. */
    @Test
    void aShortListStillHasEverySaveThatLost() throws IOException {
        decide(inConflict(), Keep.HERE);
        Path runtimes = Files.createDirectories(saves.resolveSibling("save_cloud_backup"));
        for (int i = 1; i <= 5; i++) Files.write(runtimes.resolve("ff13-00.dat.shared-2099010" + i + "-120000"), save(i));

        List<String> newest = new ArrayList<>();
        for (Backup b : sync.backups().newest(2)) newest.add(b.why() + " " + Files.readAllBytes(b.file())[0]);

        assertEquals(List.of("GAME 5", "GAME 4", "CONFLICT 3"), newest);
        assertEquals(6, kept().size());
    }

    @Test
    void eachBackupSaysWhatIsInIt() throws IOException {
        inStep();
        Files.write(saves.resolve(SAVE), described(1, 1));
        cloud.put(SAVE, save(98), NOON + 2 * HOUR);
        decide(sync.sync().conflicts().get(0), Keep.STEAMS);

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
        Result found = sync.sync();
        assertEquals("Save Data 03 differs here and on Steam: it waits for your decision.", found.text());
        assertEquals("1 save came from Steam.", decide(found.conflicts().get(0), Keep.STEAMS).text());
        assertTrue(sync.lastSynced() > NOON);
    }
}
