// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the cutscenes come last (GameDownload, DepotPlan, DepotDownloader) over real files and a Steam of the test's own: the game is there
// and can be played before the first whole one, in a new download, one that was cut short in either part, one of an older App, and a repair.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.GameDownload.State;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.ScriptedSteam;
import io.whiterecomp.android.core.steam.SteamAccount;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class CutscenesLastTest {
    private static final List<String> MOVIES = List.of(FakeDepot.MOVIE, FakeDepot.JAPANESE_MOVIE);

    @TempDir Path temp;
    private Path game;
    private final FakeDepot depot = new FakeDepot().withJapanese();
    private final ScriptedSteam steam = new ScriptedSteam();
    private DownloadDevice device;
    private final SteamAccount account = new SteamAccount(new SteamAccount.Store() {
        @Override
        public String read() {
            return "account=cid\ntoken=secret-token\n";
        }

        @Override
        public void write(String text) {}
    });

    @BeforeEach
    void aPlaceAndAGame() throws IOException {
        game = Files.createDirectory(temp.resolve("FINAL FANTASY XIII"));
        steam.depot = depot;
        device = new DownloadDevice(temp);
    }

    private void run() throws IOException {
        device.run(steam, account, (stage, done, total) -> {});
    }

    private void download() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        run();
    }

    private GameFiles.State state() {
        return GameFiles.look(device.storage()).state();
    }

    private static boolean ofAMovie(FakeDepot depot, DepotFile.Chunk chunk) {
        return MOVIES.stream().anyMatch(name -> depot.in(name, chunk));
    }

    /** A piece of a cutscene that its stand-in isn't made from. */
    private boolean ofAWholeOne(DepotFile.Chunk chunk) {
        return ofAMovie(depot, chunk) && chunk.offset() > 0;
    }

    private long size(String name) {
        return game.resolve(name).toFile().length();
    }

    private void whole() throws IOException {
        for (String name : depot.contents.keySet()) assertArrayEquals(depot.contents.get(name), Files.readAllBytes(game.resolve(name)), name);
        try (java.util.stream.Stream<Path> all = Files.walk(game)) {
            assertEquals(List.of(), all.map(Path::toString).filter(p -> p.endsWith(".part") || p.endsWith(".start")).toList());
        }
        assertEquals(State.DONE, GameDownload.last(device).orElseThrow().state());
        assertFalse(GameDownload.onlyCutscenesLeft(device));
    }

    private void eachOnce() {
        assertEquals(new HashSet<>(depot.fetched).size(), depot.fetched.size(), "a chunk was fetched twice");
    }

    /** Stops it at the first piece for which that is so. */
    private void stopAt(java.util.function.Predicate<DepotFile.Chunk> piece) throws IOException {
        depot.fault = (chunk, bytes) -> {
            if (piece.test(chunk)) device.stopped = true;
            return bytes;
        };
        assertThrows(StoppedException.class, this::run);
        device.stopped = false;
        depot.fault = (chunk, bytes) -> bytes;
    }

    private void damage(String name, int at) throws IOException {
        byte[] bytes = Files.readAllBytes(game.resolve(name));
        bytes[at] ^= 1;
        Files.write(game.resolve(name), bytes);
    }

    // ---- the order

    @Test
    void theGameIsThereBeforeTheFirstWholeCutsceneIsFetched() throws IOException {
        Set<String> seen = new HashSet<>();
        depot.fault = (chunk, bytes) -> {
            boolean whole = ofAWholeOne(chunk);
            assertEquals(whole ? GameFiles.State.THERE : GameFiles.State.MISSING, state());
            assertEquals(whole, GameDownload.onlyCutscenesLeft(device));
            if (whole && seen.add("first")) {
                for (String name : MOVIES) {
                    assertEquals(DepotPlan.STAND_IN_BYTES, size(name), name);
                    assertTrue(game.resolve(name + ".heads").toFile().exists(), "no index of " + name);
                }
            }
            return bytes;
        };
        download();
        assertEquals(Set.of("first"), seen);
        whole();
        eachOnce();
    }

    /** Beside a stand-in the game plays whole ones only when told. */
    @Test
    void theGameIsToldToPlayThemBeforeTheFirstOneHasItsName() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        // (the last piece of the second: the first is whole by then)
        DepotFile last = depot.files().stream().filter(f -> f.name().equals(FakeDepot.JAPANESE_MOVIE)).findFirst().orElseThrow();
        depot.fault = (chunk, bytes) -> {
            if (last.chunks().indexOf(chunk) > 0) {
                assertEquals(depot.contents.get(FakeDepot.MOVIE).length, size(FakeDepot.MOVIE)); // (one that has arrived plays before the last is there)
                assertEquals(1, device.cutscenesTold);
            }
            return bytes;
        };
        run();
        whole();
    }

    // ---- cut short

    @Test
    void cutShortInTheGamesPartItGoesOnThere() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        stopAt(chunk -> depot.in(FakeDepot.ZONE, chunk));
        assertEquals(GameFiles.State.MISSING, state());
        assertFalse(GameDownload.onlyCutscenesLeft(device));
        run();
        whole();
        eachOnce();
    }

    @Test
    void cutShortInTheCutscenesTheGameStaysThere() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        stopAt(this::ofAWholeOne);
        assertEquals(GameFiles.State.THERE, state());
        assertTrue(GameDownload.onlyCutscenesLeft(device));
        GameDownload.pause(device, true);
        assertTrue(GameDownload.onlyCutscenesLeft(device)); // (paused, or after a restart of the App)
        GameDownload.pause(device, false);
        steam.whenDepotOpens = () -> assertTrue(GameDownload.onlyCutscenesLeft(device), "forgotten while the files are looked at");
        run();
        whole();
        eachOnce();
    }

    /** An App before this fetched them between the other files, with no stand-in, and gave the program its name at the very end. */
    @Test
    void oneBegunByAnOlderAppGoesOnWithNothingFetchedTwice() throws IOException {
        byte[] movie = depot.contents.get(FakeDepot.MOVIE);
        byte[] part = new byte[2 * FakeDepot.CHUNK];
        System.arraycopy(movie, 0, part, 0, part.length);
        Files.createDirectories(game.resolve(FakeDepot.MOVIE).getParent());
        Files.write(game.resolve(FakeDepot.MOVIE + ".part"), part);
        device.record = "cutscenes=" + CutsceneChoice.BOTH.text() + "\nstate=RUNNING\n";
        stopAt(this::ofAWholeOne);
        assertEquals(DepotPlan.STAND_IN_BYTES, size(FakeDepot.MOVIE));
        run();
        whole();
        assertEquals(1, depot.files().stream().filter(f -> f.name().equals(FakeDepot.MOVIE)).flatMap(f -> f.chunks().stream()).filter(c -> depot.fetched.contains(c.sha1())).count());
        eachOnce();
    }

    /** That App told the game at the very end alone: those that had come whole play as soon as the game can be played. */
    @Test
    void whatAnOlderAppHadWholePlaysBeforeTheNextOneIsThere() throws IOException {
        Files.createDirectories(game.resolve(FakeDepot.MOVIE).getParent());
        Files.write(game.resolve(FakeDepot.MOVIE), depot.contents.get(FakeDepot.MOVIE));
        device.record = "cutscenes=" + CutsceneChoice.BOTH.text() + "\nstate=RUNNING\n";
        stopAt(this::ofAWholeOne);
        assertEquals(GameFiles.State.THERE, state());
        assertEquals(DepotPlan.STAND_IN_BYTES, size(FakeDepot.JAPANESE_MOVIE));
        assertEquals(1, device.cutscenesTold);
    }

    /** Another file changed since it was found whole: the rest is no longer cutscenes alone. */
    @Test
    void aFileThatIsGoneMeanwhileComesFirstAgain() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        stopAt(this::ofAWholeOne);
        Files.delete(game.resolve(FakeDepot.ZONE));
        depot.fault = (chunk, bytes) -> {
            assertEquals(!ofAWholeOne(chunk), state() == GameFiles.State.MISSING);
            assertEquals(ofAWholeOne(chunk), GameDownload.onlyCutscenesLeft(device));
            return bytes;
        };
        run();
        whole();
    }

    // ---- a repair

    @Test
    void aGameThatLacksOnlyCutscenesCanBePlayedDuringItsRepair() throws IOException {
        download();
        damage(FakeDepot.MOVIE, 7); // (in the piece that the stand-in is made from)
        damage(FakeDepot.JAPANESE_MOVIE, FakeDepot.CHUNK + 5);
        depot.fetched.clear();
        depot.fault = (chunk, bytes) -> {
            assertEquals(GameFiles.State.THERE, state());
            assertTrue(GameDownload.onlyCutscenesLeft(device));
            return bytes;
        };
        download();
        whole();
        assertEquals(2, depot.fetched.size());
    }

    @Test
    void oneWithAnotherDamagedFileCantBePlayedUntilThatIsMended() throws IOException {
        download();
        damage(FakeDepot.MOVIE, FakeDepot.CHUNK + 5);
        damage(FakeDepot.ZONE, 5);
        depot.fault = (chunk, bytes) -> {
            assertEquals(ofAMovie(depot, chunk) ? GameFiles.State.THERE : GameFiles.State.MISSING, state());
            return bytes;
        };
        download();
        whole();
    }

    /** Until its files are read nobody knows what is damaged. */
    @Test
    void aRepairSaysNothingOfTheRestBeforeItHasLooked() throws IOException {
        download();
        GameDownload.begin(device, CutsceneChoice.BOTH);
        assertFalse(GameDownload.onlyCutscenesLeft(device));
    }

    /** Another choice of cutscenes over a whole game is about nothing else from its first moment on. */
    @Test
    void anotherChoiceIsAboutTheCutscenesAlone() throws IOException {
        GameDownload.begin(device, CutsceneChoice.NONE);
        run();
        GameDownload.change(device, CutsceneChoice.BOTH, Set.of(), null);
        assertTrue(GameDownload.onlyCutscenesLeft(device));
        run();
        whole();
    }

    // ---- how much of all of it is there

    @Test
    void howFarItIsIsKnownWhileItStandsStill() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        assertEquals(Optional.empty(), GameDownload.far(device));
        stopAt(this::ofAWholeOne);
        GameDownload.pause(device, true);
        GameDownload.Far far = GameDownload.far(device).orElseThrow();
        assertEquals(depot.contents.values().stream().mapToLong(b -> b.length).sum(), far.total());
        assertTrue(far.done() >= 3 * FakeDepot.CHUNK + 1234 + 300_000 && far.done() < far.total(), far.toString());
        GameDownload.pause(device, false);
        run();
        assertEquals(Optional.empty(), GameDownload.far(device));
    }

    /** The process can end at any moment, with nothing written then. */
    @Test
    void howFarItIsIsNotedWithEachCutscene() throws IOException {
        GameDownload.begin(device, CutsceneChoice.BOTH);
        long rest = depot.contents.get(FakeDepot.JAPANESE_MOVIE).length;
        long[] seen = {0};
        depot.fault = (chunk, bytes) -> {
            if (size(FakeDepot.MOVIE) > DepotPlan.STAND_IN_BYTES) seen[0] = GameDownload.far(device).orElseThrow().done();
            return bytes;
        };
        run();
        assertEquals(depot.contents.values().stream().mapToLong(b -> b.length).sum() - rest + FakeDepot.CHUNK, seen[0]); // (the second's start is there too)
    }

    @Test
    void theQuestionAboutAMeteredConnectionCountsAllOfIt() throws IOException {
        device.metered = true;
        long[] asked = {0};
        device.whileWaiting = () -> device.question.open().ifPresent(left -> {
            assertTrue(depot.fetched.isEmpty());
            asked[0] = left;
            device.question.no();
        });
        GameDownload.begin(device, CutsceneChoice.BOTH);
        assertThrows(StoppedException.class, this::run);
        assertEquals(depot.contents.values().stream().mapToLong(b -> b.length).sum(), asked[0]);
    }
}
