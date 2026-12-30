// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: when setup asks about the Saves and when not, what each answer does, and what is said of the first Sync, over the core's CloudSync with a scripted Steam.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.CloudSync.State;
import io.whiterecomp.android.core.SetupFlow.Download;
import io.whiterecomp.android.core.steam.ScriptedSteam;
import io.whiterecomp.android.core.steam.SteamAccount;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SavesInSetupTest {
    private static final String GAME_FOLDER = FakeStorage.APP + "/FINAL FANTASY XIII";
    private static final String SAVE = "ff13-00.dat";

    @TempDir Path app;
    private final FakeStorage storage = new FakeStorage();
    private final ScriptedSteam steam = new ScriptedSteam();
    private final ScriptedCloud cloud = new ScriptedCloud();
    private String account = "account=cid\ntoken=secret-token\n";
    private String record = "";
    private boolean online = true;
    private boolean randomized;
    private boolean library;
    private boolean builtBefore;
    private Download download = Download.RUNS;
    private CloudSync sync;
    private SavesInSetup setup;

    @BeforeEach
    void setUp() {
        steam.cloud = cloud;
        storage.folders.add(GAME_FOLDER);
        open();
    }

    /** The App started anew: only what was written stays. */
    private void open() {
        sync = new CloudSync(new CloudSync.Device() {
            @Override
            public Path appFolder() {
                return app;
            }

            @Override
            public boolean gameRuns() {
                return false;
            }

            @Override
            public boolean online() {
                return online;
            }

            @Override
            public long now() {
                return System.currentTimeMillis();
            }

            @Override
            public boolean randomized() {
                return randomized;
            }

            @Override
            public Path sharedSaves() {
                return null;
            }

            @Override
            public SaveBackups.Lasting lastingBackups() {
                return null;
            }

            @Override
            public long arrivedAt(Path file) throws IOException {
                return Files.getLastModifiedTime(file).toMillis();
            }
        }, new CloudSync.Records() {
            @Override
            public String read() {
                return record;
            }

            @Override
            public void write(String text) {
                record = text;
            }
        }, steam, new SteamAccount(new SteamAccount.Store() {
            @Override
            public String read() {
                return account;
            }

            @Override
            public void write(String text) {
                account = text;
            }
        }));
        setup = new SavesInSetup(sync);
    }

    private void downloadFetches() throws IOException {
        setup.downloadFetches(new SetupFlow.Results(true, GameFiles.look(storage), !account.isEmpty(), false, library, false, download, false), builtBefore);
    }

    private static byte[] save(int what) {
        byte[] b = new byte[300_600];
        Arrays.fill(b, (byte) what);
        return b;
    }

    private Result yes() throws IOException {
        downloadFetches();
        setup.yes();
        return sync.sync();
    }

    // ---- when it is asked

    @Test
    void itIsAskedOnceTheDownloadFetchesAndUntilItIsAnswered() throws IOException {
        assertFalse(setup.asks());
        downloadFetches();
        assertTrue(setup.asks());
        assertEquals("", setup.line(false, null));

        // (the Build and the download can be over before the Player looks)
        library = true;
        builtBefore = true;
        storage.gameIn(GAME_FOLDER);
        open();
        assertTrue(setup.asks());
        assertFalse(sync.on());
        assertEquals(State.OFF, sync.sync().state());
        assertEquals(0, steam.opened);
    }

    @Test
    void itIsNotAskedBeforeSomethingIsFetched() throws IOException {
        for (Download d : new Download[] {Download.NONE, Download.BEGINS, Download.STOPPED}) {
            download = d;
            downloadFetches();
            assertFalse(setup.asks(), d.name());
        }
    }

    @Test
    void whoHasFinishedSetupBeforeIsNotAsked() throws IOException {
        library = true;
        downloadFetches();
        assertFalse(setup.asks());
        library = false; // (deleted since, with the game)
        builtBefore = true;
        downloadFetches();
        assertFalse(setup.asks());
    }

    @Test
    void whoHasNoSignInOrTheGameAlreadyIsNotAsked() throws IOException {
        account = "";
        open();
        downloadFetches();
        assertFalse(setup.asks());
        account = "account=cid\ntoken=secret-token\n";
        open();
        storage.gameIn(GAME_FOLDER);
        downloadFetches();
        assertFalse(setup.asks());
        assertEquals("", record);
    }

    @Test
    void whoHasUsedTheSwitchIsNotAsked() throws IOException {
        sync.switchOn();
        downloadFetches();
        assertFalse(setup.asks());
        sync.switchOff();
        downloadFetches();
        assertFalse(setup.asks());
        assertEquals("", setup.line(false, null));
    }

    @Test
    void theSwitchAnswersAQuestionThatIsOpen() throws IOException {
        downloadFetches();
        sync.switchOn();
        assertFalse(setup.asks());
        sync.switchOff();
        assertFalse(setup.asks());
    }

    /** Its Saves would be a randomized game's, and nothing would come. */
    @Test
    void whileTheRandomizerIsOnTheQuestionWaits() throws IOException {
        downloadFetches();
        randomized = true;
        assertFalse(setup.asks());
        randomized = false;
        assertTrue(setup.asks());
    }

    // ---- the answers

    @Test
    void notNowLeavesTheSyncOffAndSaysWhereTheSwitchIs() throws IOException {
        cloud.put(SAVE, save(1), 1);
        downloadFetches();
        setup.no();
        assertFalse(sync.on());
        assertEquals(State.OFF, sync.sync().state());
        assertEquals(0, steam.opened);
        assertTrue(setup.line(false, null).contains("Settings, Saves"), setup.line(false, null));

        open();
        downloadFetches();
        assertFalse(setup.asks());
        sync.switchOn();
        assertEquals("", setup.line(false, null));
    }

    @Test
    void aYesBringsTheSaves() throws IOException {
        cloud.put(SAVE, save(1), 1);
        cloud.put("ff13-01.dat", save(2), 1);
        Result result = yes();
        assertTrue(sync.on());
        assertFalse(setup.asks());
        assertEquals("2 saves came from Steam.", setup.line(false, result));
        assertTrue(setup.line(true, null).startsWith("Syncing"));
        assertFalse(sync.due());
        assertEquals("", setup.line(false, null)); // (the App was closed since)
        downloadFetches();
        assertFalse(setup.asks());
    }

    @Test
    void aYesWithNoSavesOnSteam() throws IOException {
        assertEquals(SavesInSetup.NONE_YET, setup.line(false, yes()));
    }

    @Test
    void aYesWithoutAConnectionIsMadeUpFor() throws IOException {
        online = false;
        Result result = yes();
        assertEquals(State.OFFLINE, result.state());
        assertEquals("Steam can't be reached now. Your saves are synced once it can.", setup.line(false, result));
        assertTrue(sync.due());
        online = true;
        cloud.put(SAVE, save(1), 1);
        assertEquals("1 save came from Steam.", setup.line(false, sync.sync()));
        assertFalse(sync.due());
    }

    /** Also where the App ends before the first Sync does. */
    @Test
    void whatGoesWrongIsSaidAndTriedAgain() throws IOException {
        cloud.put("folder/" + SAVE, save(1), 1);
        Result result = yes();
        assertEquals(State.FAILED, result.state());
        assertEquals(result.text() + " It is tried again when you next open WhiteRecomp.", setup.line(false, result));
        open();
        assertTrue(sync.due());
    }

    @Test
    void aConflictWaitsForThePlayer() throws IOException {
        Files.createDirectories(app.resolve(CloudSync.SAVES));
        Files.write(app.resolve(CloudSync.SAVES).resolve(SAVE), save(1));
        cloud.put(SAVE, save(2), 1);
        Result result = yes();
        assertEquals(1, result.conflicts().size());
        assertEquals("Save Data 01 differs here and on Steam: it waits for your decision.", setup.line(false, result));
        assertEquals(1, sync.conflicts().size());
    }
}
