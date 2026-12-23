// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the game's download and repair (GameDownload, DepotPlan, DepotDownloader) over real files in a temporary folder and a
// Steam of the test's own: begun, cut short in every way and gone on with, damaged files, no room, cutscenes left out, and a metered connection.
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
        volatile boolean gameRuns;
        volatile boolean stopped;
        volatile boolean metered;
        /** Of the run that is under way. */
        volatile MeteredQuestion question;
        /** What happens meanwhile, whenever the download waits. */
        volatile Runnable whileWaiting = () -> {};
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
        public boolean unlessGameRuns(GameDownload.Change change) throws IOException {
            if (gameRuns) return false;
            change.make();
            return true;
        }

        @Override
        public boolean stopped() {
            return stopped || question.declined();
        }

        @Override
        public boolean mayDownload(long left) {
            return question.mayDownload(left);
        }

        @Override
        public void pause(long millis) {
            pauses.incrementAndGet();
            whileWaiting.run();
        }

        @Override
        public void flush() {}

        @Override
        public void cutscenesAreThere() {
            assertFalse(gameRuns, "the game's own process writes its options now");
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
        device.question = new MeteredQuestion(() -> device.metered, GameDownload.meteredYes(device));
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

    // ---- while the game runs

    /** The game runs until the download has waited for it a few times; {@code sees} looks at each of them. */
    private void theGameRunsAnd(Runnable sees) {
        device.gameRuns = true;
        AtomicInteger waits = new AtomicInteger();
        device.whileWaiting = () -> {
            if (!device.gameRuns || stages.get(stages.size() - 1) != Stage.GAME_RUNS) return;
            sees.run();
            if (waits.incrementAndGet() == 10) device.gameRuns = false;
        };
    }

    private void assertUntouched(String name, byte[] before) {
        try {
            assertArrayEquals(before, there(name), name);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void aRepairWaitsForTheGamesEndAndGoesOnByItself() throws IOException {
        download(true);
        damage(FakeDepot.ZONE, 5);
        byte[] damaged = there(FakeDepot.ZONE);
        theGameRunsAnd(() -> {
            assertUntouched(FakeDepot.ZONE, damaged);
            assertUntouched(FakeDepot.PROGRAM, depot.contents.get(FakeDepot.PROGRAM));
        });
        download(true);
        assertFalse(device.gameRuns);
        assertTrue(stages.contains(Stage.GAME_RUNS));
        whole();
    }

    /** A cutscene gets into its place in one step, so a game that runs has the one or the other. */
    @Test
    void cutscenesGoOnWhileTheGameRuns() throws IOException {
        download(false);
        damage(FakeDepot.ZONE, 5);
        byte[] damaged = there(FakeDepot.ZONE);
        theGameRunsAnd(() -> {
            assertUntouched(FakeDepot.MOVIE, depot.contents.get(FakeDepot.MOVIE));
            assertUntouched(FakeDepot.ZONE, damaged);
            assertEquals(GameFiles.State.THERE, state());
        });
        download(true);
        whole();
        assertEquals(1, device.cutscenesTold);
    }

    @Test
    void theGameIsToldOfItsCutscenesOnceItHasEnded() throws IOException {
        download(false);
        theGameRunsAnd(() -> assertEquals(0, device.cutscenesTold));
        download(true);
        whole();
        assertEquals(1, device.cutscenesTold);
    }

    /** Its place is empty from when it is put aside until it is whole: one step it is not. */
    @Test
    void aDamagedCutsceneIsLeftToTheRunningGame() throws IOException {
        download(true);
        damage(FakeDepot.MOVIE, 7);
        byte[] damaged = there(FakeDepot.MOVIE);
        theGameRunsAnd(() -> assertUntouched(FakeDepot.MOVIE, damaged));
        download(true);
        whole();
    }

    @Test
    void aGameThatStartsMeanwhileKeepsItsFiles() throws IOException {
        download(false);
        damage(FakeDepot.ZONE, 5);
        byte[] damaged = there(FakeDepot.ZONE);
        // (it reads and compares; before it changes anything the game is there)
        steam.whenDepotOpens = () -> {
            steam.whenDepotOpens = () -> {};
            theGameRunsAnd(() -> assertUntouched(FakeDepot.ZONE, damaged));
        };
        download(false);
        assertTrue(stages.contains(Stage.GAME_RUNS));
        wholeButCutscenes();
    }

    @Test
    void aConnectionLostUnderARunningGameIsWaitedForLikeAnyOther() throws IOException {
        download(false);
        damage(FakeDepot.ZONE, 5);
        theGameRunsAnd(() -> {});
        AtomicInteger asked = new AtomicInteger();
        depot.fault = (chunk, bytes) -> {
            if (asked.incrementAndGet() < 100) throw new SteamException(Kind.NO_CONNECTION, "offline");
            return bytes;
        };
        download(true);
        assertTrue(stages.contains(Stage.WAITING) && stages.contains(Stage.GAME_RUNS));
        whole();
    }

    /** The program is only put in its place when everything else is whole. */
    @Test
    void aGameThatEndsHalfWayLeavesNoHalfRepairedGame() throws IOException {
        download(true);
        damage(FakeDepot.ZONE, 5);
        damage(FakeDepot.PROGRAM, 5);
        AtomicInteger looks = new AtomicInteger();
        device.gameRuns = true;
        steam.whenDepotOpens = () -> looks.incrementAndGet();
        device.whileWaiting = () -> device.gameRuns = false;
        depot.fault = (chunk, bytes) -> {
            assertFalse(device.gameRuns);
            assertEquals(GameFiles.State.MISSING, state());
            return bytes;
        };
        download(true);
        whole();
        assertEquals(2, looks.get()); // (no connection is kept while it waits: a new one after the game)
    }

    /** The zone had to wait and the cutscene hadn't: the program says that all is there, so its turn doesn't come then. */
    @Test
    void aGameThatEndsDuringACutsceneDoesNotGetItsProgramBeforeTheRest() throws IOException {
        download(false);
        damage(FakeDepot.ZONE, 5);
        damage(FakeDepot.PROGRAM, 5);
        byte[] damaged = there(FakeDepot.PROGRAM);
        device.gameRuns = true;
        depot.fault = (chunk, bytes) -> {
            if (depot.in(FakeDepot.MOVIE, chunk)) device.gameRuns = false;
            return bytes;
        };
        AtomicInteger opened = new AtomicInteger();
        steam.whenDepotOpens = () -> {
            if (opened.incrementAndGet() == 2) assertUntouched(FakeDepot.PROGRAM, damaged);
        };
        download(true);
        assertEquals(2, opened.get());
        whole();
    }

    @Test
    void itCanBePausedWhileItWaitsForTheGame() throws IOException {
        download(true);
        damage(FakeDepot.ZONE, 5);
        device.gameRuns = true;
        device.whileWaiting = () -> device.stopped = true;
        GameDownload.begin(device, true);
        assertThrows(StoppedException.class, this::run);
        assertEquals(State.RUNNING, GameDownload.unfinished(device).get().state());
        assertEquals(steam.opened, steam.closed);
    }

    // ---- a metered connection

    /** The download waits for the Player's answer: {@code answers} is what they do then, and the first look at the question. */
    private void askedThePlayer(Answer answers) {
        device.whileWaiting = () -> {
            if (!device.question.open().isPresent()) return;
            assertEquals(steam.opened, steam.closed, "a connection is open");
            try {
                answers.to(device.question.open().getAsLong());
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
    }

    private interface Answer {
        void to(long left) throws IOException;
    }

    /** The run ends with a no of the Player's. */
    private void runUntilTheNo() throws IOException {
        askedThePlayer(left -> device.question.no());
        assertThrows(StoppedException.class, this::run);
        assertTrue(device.question.declined());
        GameDownload.decline(device);
    }

    private long size(String... names) {
        return Arrays.stream(names).mapToLong(name -> depot.contents.get(name).length).sum();
    }

    @Test
    void onAMeteredConnectionThePlayerIsAskedOnceBeforeAnythingIsDownloaded() throws IOException {
        device.metered = true;
        List<Long> asked = new ArrayList<>();
        askedThePlayer(left -> {
            asked.add(left);
            assertTrue(depot.fetched.isEmpty());
            nothingLeftOver();
            device.question.yes();
        });
        download(true);
        whole();
        assertEquals(List.of(size(depot.contents.keySet().toArray(new String[0]))), asked);
        assertTrue(stages.contains(Stage.METERED));
    }

    @Test
    void aRepairAsksForWhatIsDamagedAlone() throws IOException {
        download(true);
        device.metered = true;
        askedThePlayer(left -> org.junit.jupiter.api.Assertions.fail("asked for " + left + " bytes of a whole game"));
        download(true);
        damage(FakeDepot.PROGRAM, 5);
        List<Long> asked = new ArrayList<>();
        askedThePlayer(left -> {
            asked.add(left);
            device.question.yes();
        });
        download(true);
        whole();
        assertEquals(List.of(size(FakeDepot.PROGRAM)), asked);
    }

    @Test
    void aNoToARepairLeavesTheGameAsItWas() throws IOException {
        download(false);
        damage(FakeDepot.ZONE, 5);
        byte[] damaged = there(FakeDepot.ZONE);
        depot.fetched.clear();
        device.metered = true;
        GameDownload.begin(device, true);
        runUntilTheNo();
        assertEquals(new GameDownload(false, State.DONE), GameDownload.last(device).get());
        assertUntouched(FakeDepot.ZONE, damaged);
        assertEquals(GameFiles.State.THERE, state());
        assertTrue(GameDownload.cutscenesLeftOut(game));
        assertTrue(depot.fetched.isEmpty());
    }

    @Test
    void aNoToTheFirstDownloadLeavesNoneBegun() throws IOException {
        device.metered = true;
        GameDownload.begin(device, true);
        runUntilTheNo();
        assertFalse(GameDownload.last(device).isPresent());
        try (Stream<Path> all = Files.list(game)) {
            assertEquals(0, all.count());
        }
    }

    @Test
    void aNoToOneThatWasPausedLeavesItPaused() throws IOException {
        GameDownload.begin(device, false);
        GameDownload.pause(device, true); // (before it changed anything)
        GameDownload.pause(device, false);
        device.metered = true;
        runUntilTheNo();
        assertEquals(new GameDownload(false, State.PAUSED), GameDownload.last(device).get());
    }

    /** The Wi-Fi goes away after three chunks. */
    private void theWifiGoes() {
        AtomicInteger left = new AtomicInteger(3);
        depot.fault = (chunk, bytes) -> {
            if (left.decrementAndGet() == 0) device.metered = true;
            return bytes;
        };
    }

    @Test
    void oneThatComesUponAMeteredConnectionPausesAndAsks() throws IOException {
        theWifiGoes();
        GameDownload.begin(device, true);
        runUntilTheNo();
        assertEquals(new GameDownload(true, State.PAUSED), GameDownload.last(device).get());
        int before = depot.fetched.size();
        assertTrue(before < CHUNKS, before + " fetched");
        // (gone on with it asks again, for the rest)
        GameDownload.pause(device, false);
        askedThePlayer(left -> {
            assertTrue(left < size(depot.contents.keySet().toArray(new String[0])));
            device.question.yes();
        });
        run();
        whole();
        assertEquals(CHUNKS, depot.fetched.size(), "a chunk was fetched twice");
    }

    @Test
    void anotherConnectionTakesItOnWithoutAnAnswer() throws IOException {
        theWifiGoes();
        askedThePlayer(left -> device.metered = false);
        download(true);
        whole();
        assertTrue(stages.contains(Stage.METERED));
    }

    @Test
    void aYesHoldsThroughPausesAndRestartsButNotForTheNextRepair() throws IOException {
        device.metered = true;
        AtomicInteger asked = new AtomicInteger();
        askedThePlayer(left -> {
            asked.incrementAndGet();
            device.question.yes();
        });
        AtomicInteger left = new AtomicInteger(3);
        depot.fault = (chunk, bytes) -> {
            if (left.decrementAndGet() == 0) device.stopped = true;
            return bytes;
        };
        GameDownload.begin(device, true);
        assertThrows(StoppedException.class, this::run);
        device.stopped = false;
        GameDownload.pause(device, true);
        GameDownload.pause(device, false);
        run();
        whole();
        assertEquals(1, asked.get());
        damage(FakeDepot.ZONE, 5);
        download(true);
        assertEquals(2, asked.get());
    }

    /** They are more than twice the rest: the yes was to another size. */
    @Test
    void cutscenesWantedLaterAreAskedAboutAnew() throws IOException {
        GameDownload.begin(device, false);
        GameDownload.meteredYes(device).keepYes();
        GameDownload.begin(device, false);
        assertTrue(GameDownload.meteredYes(device).yes());
        GameDownload.begin(device, true);
        assertFalse(GameDownload.meteredYes(device).yes());
        GameDownload.meteredYes(device).keepYes();
        GameDownload.begin(device, false);
        assertTrue(GameDownload.meteredYes(device).yes());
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
