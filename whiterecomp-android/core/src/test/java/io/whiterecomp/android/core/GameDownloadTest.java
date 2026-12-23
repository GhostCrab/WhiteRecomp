// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the game's download and repair (GameDownload, DepotPlan, DepotDownloader) over real files in a temporary folder and a
// Steam of the test's own: begun, cut short in every way and gone on with, damaged files, no room, and cutscenes left out.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.GameDownload.State;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.ScriptedSteam;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class GameDownloadTest {
    /** The program's 1, the zone's 4, the movie's 3 and one each of the two small files. */
    private static final int CHUNKS = 10;

    @TempDir Path temp;
    private Path game;
    private final FakeDepot depot = new FakeDepot();
    private final ScriptedSteam steam = new ScriptedSteam();
    private final TestDevice device = new TestDevice();
    private final List<Stage> stages = Collections.synchronizedList(new ArrayList<>());
    private volatile long lastDone;
    private volatile long lastTotal;
    private String accountText = "account=cid\ntoken=secret-token\n";
    private final SteamAccount account = new SteamAccount(new SteamAccount.Store() {
        @Override
        public String read() {
            return accountText;
        }

        @Override
        public void write(String text) {
            accountText = text;
        }
    });

    private final class TestDevice implements GameDownload.Device {
        String record = "";
        String checked = "";
        long free = Long.MAX_VALUE;
        boolean gameRuns;
        volatile boolean stopped;
        int cutscenesTold;
        final AtomicInteger pauses = new AtomicInteger();

        @Override
        public GameFiles.Storage storage() {
            return new GameFiles.Storage() {
                @Override
                public String appFolder() {
                    return temp.toString().replace('\\', '/');
                }

                @Override
                public String chosenFolder() {
                    return "";
                }

                @Override
                public boolean allFilesAccess() {
                    return true;
                }

                @Override
                public boolean hasFolder(String path) {
                    return Files.isDirectory(Path.of(path));
                }

                @Override
                public long fileSize(String path) {
                    return Path.of(path).toFile().isFile() ? Path.of(path).toFile().length() : -1;
                }
            };
        }

        @Override
        public long freeBytes(Path folder) {
            return free;
        }

        @Override
        public boolean gameRuns() {
            return gameRuns;
        }

        @Override
        public boolean stopped() {
            return stopped;
        }

        @Override
        public void pause(long millis) {
            pauses.incrementAndGet();
        }

        @Override
        public void flush() {}

        @Override
        public void cutscenesAreThere() {
            cutscenesTold++;
        }

        @Override
        public String download() {
            return record;
        }

        @Override
        public void download(String text) {
            record = text;
        }

        @Override
        public String checked() {
            return checked;
        }

        @Override
        public void addChecked(String line) {
            checked += line + "\n";
        }

        @Override
        public void clearChecked() {
            checked = "";
        }
    }

    @BeforeEach
    void aPlaceAndAGame() throws IOException {
        game = Files.createDirectory(temp.resolve("FINAL FANTASY XIII"));
        steam.depot = depot;
    }

    private void run() throws IOException {
        GameDownload.run(device, steam, account, (stage, done, total) -> {
            stages.add(stage);
            if (stage == Stage.DOWNLOADING) {
                lastDone = done;
                lastTotal = total;
            }
        });
    }

    private void download(boolean cutscenes) throws IOException {
        GameDownload.begin(device, cutscenes);
        run();
    }

    private byte[] there(String name) throws IOException {
        return Files.readAllBytes(game.resolve(name));
    }

    private void wholeButCutscenes() throws IOException {
        for (String name : depot.contents.keySet()) {
            if (!name.equals(FakeDepot.MOVIE)) assertArrayEquals(depot.contents.get(name), there(name), name);
        }
        nothingLeftOver();
    }

    private void whole() throws IOException {
        wholeButCutscenes();
        assertArrayEquals(depot.contents.get(FakeDepot.MOVIE), there(FakeDepot.MOVIE));
        assertEquals(State.DONE, GameDownload.last(device).get().state());
    }

    private void nothingLeftOver() throws IOException {
        try (Stream<Path> all = Files.walk(game)) {
            assertFalse(all.anyMatch(p -> p.toString().endsWith(".part")));
        }
    }

    private GameFiles.State state() {
        return GameFiles.look(device.storage()).state();
    }

    private void damage(String name, int at) throws IOException {
        byte[] bytes = there(name);
        bytes[at] ^= 1;
        Files.write(game.resolve(name), bytes);
    }

    // ---- a whole download

    @Test
    void theWholeGameIsDownloaded() throws IOException {
        download(true);
        whole();
        assertEquals(CHUNKS, depot.fetched.size()); // (each once)
        assertEquals(lastTotal, lastDone);
        assertEquals(1, device.cutscenesTold);
        assertEquals("", device.checked);
    }

    @Test
    void cutscenesLeftOutBecomeTheirFirst4KB() throws IOException {
        download(false);
        wholeButCutscenes();
        assertArrayEquals(Arrays.copyOf(depot.contents.get(FakeDepot.MOVIE), 4096), there(FakeDepot.MOVIE));
        assertEquals(0, device.cutscenesTold);
        assertTrue(GameDownload.cutscenesLeftOut(game));
        assertEquals(lastTotal, lastDone);
    }

    @Test
    void cutscenesCanBeAddedLaterAndTheGameStaysPlayableMeanwhile() throws IOException {
        download(false);
        depot.fetched.clear();
        depot.fault = (chunk, bytes) -> {
            assertEquals(GameFiles.State.THERE, state());
            return bytes;
        };
        download(true);
        whole();
        assertEquals(3, depot.fetched.size());
        assertFalse(GameDownload.cutscenesLeftOut(game));
    }

    @Test
    void aWholeCutsceneStaysWhenTheyAreLeftOut() throws IOException {
        download(true);
        depot.fetched.clear();
        download(false);
        assertTrue(depot.fetched.isEmpty());
        assertArrayEquals(depot.contents.get(FakeDepot.MOVIE), there(FakeDepot.MOVIE));
    }

    @Test
    void theFolderNeverLooksLikeTheGameBeforeItIsWhole() throws IOException {
        depot.fault = (chunk, bytes) -> {
            assertEquals(GameFiles.State.MISSING, state());
            return bytes;
        };
        download(true);
        assertEquals(GameFiles.State.THERE, state());
    }

    // ---- what is there already

    @Test
    void repairingAWholeGameDownloadsNothing() throws IOException {
        download(true);
        depot.fetched.clear();
        download(true);
        assertTrue(depot.fetched.isEmpty());
        whole();
    }

    @Test
    void onlyTheDamagedPartOfAFileIsFetchedAgain() throws IOException {
        download(true);
        damage(FakeDepot.ZONE, 2 * FakeDepot.CHUNK + 5);
        depot.fetched.clear();
        download(true);
        assertEquals(1, depot.fetched.size());
        whole();
    }

    @Test
    void aDamagedCutsceneIsRepairedWithCutscenesLeftOutToo() throws IOException {
        download(true);
        damage(FakeDepot.MOVIE, 7);
        depot.fetched.clear();
        download(false);
        assertEquals(1, depot.fetched.size());
        assertArrayEquals(depot.contents.get(FakeDepot.MOVIE), there(FakeDepot.MOVIE));
    }

    @Test
    void aFileOfAnotherLengthIsMadeWhole() throws IOException {
        download(true);
        Files.write(game.resolve(FakeDepot.ZONE), Arrays.copyOf(depot.contents.get(FakeDepot.ZONE), 5 * FakeDepot.CHUNK));
        Files.write(game.resolve("steam_appid.txt"), new byte[2]);
        download(true);
        whole();
    }

    @Test
    void aFolderWithPartsOfTheGameKeepsWhatIsWhole() throws IOException {
        Files.createDirectories(game.resolve(FakeDepot.ZONE).getParent());
        Files.write(game.resolve(FakeDepot.ZONE), depot.contents.get(FakeDepot.ZONE));
        Files.createDirectories(game.resolve(FakeDepot.PROGRAM).getParent());
        Files.write(game.resolve(FakeDepot.PROGRAM), depot.contents.get(FakeDepot.PROGRAM));
        assertEquals(GameFiles.State.THERE, state()); // (though it isn't: the download puts that right at once)
        theFolderNeverLooksLikeTheGameBeforeItIsWhole();
        assertEquals(5, depot.fetched.size()); // (the movie's 3, and the two small files)
        whole();
    }

    // ---- cut short

    @Test
    void goingOnFetchesOnlyWhatIsMissing() throws IOException {
        AtomicInteger left = new AtomicInteger(5);
        depot.fault = (chunk, bytes) -> {
            if (left.decrementAndGet() == 0) device.stopped = true;
            return bytes;
        };
        GameDownload.begin(device, true);
        assertThrows(StoppedException.class, this::run);
        assertEquals(State.RUNNING, GameDownload.unfinished(device).get().state());
        int before = depot.fetched.size();
        assertTrue(before < CHUNKS, before + " fetched");
        device.stopped = false;
        run();
        whole();
        assertEquals(CHUNKS, depot.fetched.size(), "a chunk was fetched twice");
    }

    @Test
    void aFileFoundWholeIsNotReadAgainWhenGoingOn() throws IOException {
        depot.fault = (chunk, bytes) -> {
            if (depot.in(FakeDepot.MOVIE, chunk)) throw new SteamException(Kind.OTHER, "test");
            return bytes;
        };
        GameDownload.begin(device, true);
        assertThrows(SteamException.class, this::run);
        assertTrue(device.checked.contains("white_z000u_img"));
        // (a change that keeps size and time isn't seen: so nobody read the file)
        Path zone = game.resolve(FakeDepot.ZONE);
        java.nio.file.attribute.FileTime time = Files.getLastModifiedTime(zone);
        damage(FakeDepot.ZONE, 3);
        Files.setLastModifiedTime(zone, time);
        depot.fault = (chunk, bytes) -> bytes;
        run();
        assertFalse(Arrays.equals(depot.contents.get(FakeDepot.ZONE), there(FakeDepot.ZONE)));
        // (a repair does read it)
        download(true);
        whole();
    }

    @Test
    void aPausedDownloadWaitsForThePlayer() throws IOException {
        GameDownload.begin(device, false);
        GameDownload.pause(device, true);
        assertEquals(new GameDownload(false, State.PAUSED), GameDownload.unfinished(device).get());
        GameDownload.pause(device, false);
        assertEquals(new GameDownload(false, State.RUNNING), GameDownload.unfinished(device).get());
        run();
        assertFalse(GameDownload.unfinished(device).isPresent());
        GameDownload.pause(device, true); // (it is over)
        assertFalse(GameDownload.unfinished(device).isPresent());
    }

    @Test
    void cutscenesLeftOutHalfWayGiveTheirRoomBack() throws IOException {
        AtomicInteger movie = new AtomicInteger();
        depot.fault = (chunk, bytes) -> {
            if (depot.in(FakeDepot.MOVIE, chunk) && movie.incrementAndGet() >= 2) throw new SteamException(Kind.OTHER, "test");
            return bytes;
        };
        GameDownload.begin(device, true);
        assertThrows(SteamException.class, this::run);
        depot.fault = (chunk, bytes) -> bytes;
        download(false);
        assertEquals(4096, there(FakeDepot.MOVIE).length);
        wholeButCutscenes();
    }

    // ---- what goes wrong

    @Test
    void aServerThatFailsIsAskedAgain() throws IOException {
        AtomicInteger asked = new AtomicInteger();
        depot.fault = (chunk, bytes) -> {
            if (asked.incrementAndGet() % 3 != 0) throw new SteamException(Kind.NO_CONNECTION, "503");
            return bytes;
        };
        download(true);
        whole();
        assertTrue(device.pauses.get() > 0);
    }

    @Test
    void aChunkWithAWrongSha1IsNeverWritten() throws IOException {
        AtomicInteger asked = new AtomicInteger();
        depot.fault = (chunk, bytes) -> asked.incrementAndGet() == 2 ? new byte[bytes.length] : bytes;
        download(true);
        whole();
    }

    @Test
    void aLostConnectionIsWaitedForAndTheDownloadGoesOn() throws IOException {
        AtomicInteger asked = new AtomicInteger();
        depot.fault = (chunk, bytes) -> {
            if (asked.incrementAndGet() > 3 && asked.get() < 200) throw new SteamException(Kind.NO_CONNECTION, "offline");
            return bytes;
        };
        download(true);
        whole();
        assertTrue(stages.contains(Stage.WAITING));
    }

    @Test
    void aSteamThatStaysAwayEndsItInTheEnd() throws IOException {
        steam.connectFails = Kind.NO_CONNECTION;
        GameDownload.begin(device, true);
        SteamException e = assertThrows(SteamException.class, this::run);
        assertTrue(GameDownload.problem(e).contains("can't be reached"));
        assertTrue(GameDownload.unfinished(device).isPresent());
        steam.connectFails = null;
        run();
        whole();
    }

    @Test
    void aRevokedTokenEndsItAtOnceAndAsksForANewSignIn() throws IOException {
        steam.logOnFails = Kind.SIGNED_OUT;
        GameDownload.begin(device, true);
        assertThrows(SteamException.class, this::run);
        assertFalse(account.signedIn());
        assertFalse(stages.contains(Stage.WAITING));
    }

    @Test
    void anAccountWithoutTheDepotIsToldSo() throws IOException {
        steam.depot = null;
        GameDownload.begin(device, true);
        assertTrue(GameDownload.problem(assertThrows(SteamException.class, this::run)).contains("doesn't have"));
    }

    @Test
    void withoutRoomNothingIsBegun() throws IOException {
        device.free = 200_000_000L;
        GameDownload.begin(device, true);
        String problem = GameDownload.problem(assertThrows(IOException.class, this::run));
        assertTrue(problem.contains("0.3 GB free") && problem.contains("0.2 GB"), problem);
        assertTrue(depot.fetched.isEmpty());
    }

    @Test
    void roomThatRunsOutMeanwhileStopsItWithWhatItHas() throws IOException {
        AtomicInteger asked = new AtomicInteger();
        depot.fault = (chunk, bytes) -> {
            if (asked.incrementAndGet() == 4) device.free = 1000;
            return bytes;
        };
        GameDownload.begin(device, true);
        assertTrue(GameDownload.problem(assertThrows(IOException.class, this::run)).contains("no room left"));
        device.free = Long.MAX_VALUE;
        run();
        whole();
    }

    @Test
    void aRunningGameKeepsItsFiles() throws IOException {
        device.gameRuns = true;
        GameDownload.begin(device, true);
        assertTrue(GameDownload.problem(assertThrows(IOException.class, this::run)).contains("Close the game"));
    }

    @Test
    void aPlaceThatIsGoneIsSaid() throws IOException {
        Files.delete(game);
        GameDownload.begin(device, true);
        assertTrue(GameDownload.problem(assertThrows(IOException.class, this::run)).contains("can't be reached now"));
        assertFalse(Files.exists(game));
    }

    @Test
    void aNameThatLeadsOutOfTheFolderIsRefused() {
        DepotFile bad = new DepotFile("../ff13.cfg", 0, "", Collections.emptyList());
        assertThrows(IOException.class, () -> DepotPlan.path(game, bad));
    }

    @Test
    void whatAndroidSaysOfAFileGetsAWordAboutIt() {
        assertEquals("A file of the game couldn't be written: EIO", GameDownload.problem(new IOException("EIO")));
    }
}
