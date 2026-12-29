// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: from smaller cutscenes to any other choice, and a repair of them (GameDownload, CutsceneConversion, SmallerCutscenes) over real files, a
// Steam of the test's own and a stand-in for the converter. Each story runs whole, and then once for each operation on a file, a record or a
// piece from Steam that it can be ended before. ("each smaller one goes when its file's original is whole, and plays until then", "nothing half
// made is taken for whole", "Repair fetches no original of a good smaller cutscene", "nothing is deleted while the game runs")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.CutscenesPage.Change;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(240)
class CutsceneWayBackTest {
    private static final CutsceneChoice ENGLISH = CutsceneChoice.original(Language.ENGLISH), JAPANESE = CutsceneChoice.original(Language.JAPANESE);
    private static final CutsceneChoice GOOD = CutsceneChoice.NONE.made(SmallerLevel.GOOD), SMALLEST = CutsceneChoice.NONE.made(SmallerLevel.SMALLEST);
    /** One cutscene, and three. They and z000 are all the English originals that this Steam has. */
    private static final Original FIRST = english("000"), SHORT = english("020"), THREE = english("010");
    private static final List<Original> FILES = List.of(FIRST, SHORT, THREE);
    private static final FakeDepot DEPOT = new FakeDepot().with(SHORT, THREE).withJapanese();

    @TempDir Path temp;

    private static Original english(String number) {
        return Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH && f.number().equals(number)).findFirst().orElseThrow();
    }

    @BeforeEach
    void aSteamWithoutFaults() {
        DEPOT.fault = (chunk, whole) -> whole;
        DEPOT.fetched.clear();
    }

    @AfterEach
    void unhook() {
        Folders.before = () -> {};
    }

    /** All English ones are smaller: those of FILES made here in the good quality, the others by somebody else, 9 bytes each. */
    private class World extends CutsceneConversionTest.World {
        World() throws IOException {
            super(temp);
            steam.depot = DEPOT;
            files.conversion = this;
            files.record = "cutscenes=smaller:good\nstate=DONE\n";
            record = "done\nfrom steam\n";
            Path nine = Files.write(game.resolve("nine"), new byte[9]);
            String sum = "3e7077fd2f66d689e0cee6a7cf5b37bf2dca7c979af356d0a31cbc5c85605c7d"; // (sha256sum of nine zeros)
            StringBuilder noted = new StringBuilder();
            for (Original file : Cutscenes.ALL) {
                CutsceneIndex.put(game, file);
                if (file.language() != Language.ENGLISH) continue;
                for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                    if (FILES.contains(file)) {
                        Path mp4 = Files.write(cutscene.made(game, SmallerLevel.GOOD), mp4(cutscene.scene().frames(), SmallerLevel.GOOD));
                        SmallerCutscenes.put(game, cutscene, mp4, SmallerCutscenes.check(cutscene, mp4, "good", n -> {}));
                    } else {
                        Files.copy(nine, cutscene.in(game));
                        noted.append(cutscene.name()).append(" 9 ").append(sum).append(" found\n");
                    }
                }
            }
            Files.delete(nine);
            Files.writeString(game.resolve(SmallerCutscenes.RECORD), Files.readString(game.resolve(SmallerCutscenes.RECORD)) + noted);
            assertEquals(new Cutscenes.Count(106, 0, 0), count());
        }

        CutscenesPage page(Language spoken) {
            Cutscenes there = Cutscenes.look(game);
            return CutscenesPage.of(there, CutscenesPage.wantedBy(GameDownload.last(files), there), spoken, Set.of(Language.values()));
        }

        /** The press of that row on the page, as CutscenesPane carries it out: whatever is under way has ended. */
        World press(String label) throws IOException {
            CutscenesPage page = page(Language.ENGLISH);
            press(page, page.choices().stream().filter(r -> r.label().equals(label)).findFirst().orElseThrow().change());
            return this;
        }

        void press(CutscenesPage page, Change change) throws IOException {
            if (!page.makesSmaller(change)) {
                GameDownload.change(files, change.choice(), change.delete(), change.thenAsk());
            } else if (GameDownload.unfinished(files).isPresent()) {
                CutsceneConversion.beginAfterDownload(this, page.toDownload(change) > 0);
                GameDownload.change(files, change.choice(), change.delete(), change.thenAsk());
            } else {
                assertTrue(CutsceneConversion.begin(this, files, change.choice(), page.toDownload(change) > 0));
            }
        }

        /** What the App goes on with by itself when it is opened, until there is nothing more. */
        World goOn() throws IOException {
            stopped = files.stopped = false;
            if (GameDownload.unfinished(files).isPresent()) files.run(steam, account, (stage, done, total) -> {});
            if (CutsceneConversion.goesOn(this, files)) run();
            return this;
        }

        CutsceneChoice choice() {
            return GameDownload.last(files).orElseThrow().cutscenes();
        }

        Cutscenes.Count count() {
            return Cutscenes.look(game).count(Language.ENGLISH);
        }

        /** Each cutscene of FILES can be seen: from an original that is Steam's, or from a whole MP4 beside a stand-in with its index. */
        void eachPlays(String when) throws IOException {
            for (Original file : FILES) {
                byte[] now = Files.readAllBytes(file.in(game));
                if (now.length > 1 << 20) {
                    assertArrayEquals(DEPOT.contents.get(file.name()), now, when + ": half an original has its name");
                    continue;
                }
                for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                    assertTrue(Files.exists(cutscene.in(game)), when + ": " + cutscene.label() + " can't be seen");
                    byte[] mp4 = Files.readAllBytes(cutscene.in(game));
                    int frames = cutscene.scene().frames();
                    assertTrue(Arrays.equals(mp4, mp4(frames, SmallerLevel.GOOD)) || Arrays.equals(mp4, mp4(frames, SmallerLevel.SMALLEST)), when + ": " + cutscene.label() + " isn't whole");
                }
            }
            everyStandInHasItsIndex(when);
        }

        void everyStandInHasItsIndex(String when) {
            for (Original file : Cutscenes.ALL) {
                if (file.in(game).toFile().length() == 4096) assertTrue(CutsceneIndex.path(file.in(game)).toFile().isFile(), when + ": no index of " + file.name());
            }
        }

        int fetched(Original file) {
            return (int) DEPOT.fetched.stream().filter(sha -> DEPOT.files().stream().filter(f -> f.name().equals(file.name())).anyMatch(f -> f.chunks().stream().anyMatch(c -> c.sha1().equals(sha)))).count();
        }

        /** The quality of those of FILES, by the record. */
        Set<String> qualities() throws IOException {
            Set<String> found = new HashSet<>();
            for (String line : Files.readAllLines(game.resolve(SmallerCutscenes.RECORD))) if (!line.endsWith(" found")) found.add(line.split(" ")[3]);
            return found;
        }

        long mp4s() throws IOException {
            return names().stream().filter(n -> n.endsWith(".mp4")).count();
        }
    }

    private interface Act {
        void on(World w) throws IOException;
    }

    /** What has to be true. */
    private interface Check {
        void of(World w, String when) throws IOException;
    }

    /**
     * The act ended before each operation in turn, on whichever thread, until it comes to its end; the App is opened again after each.
     *
     * @param step from the 30th operation on only each so many, where a hundred are alike
     * @param meanwhile at the moment it was ended
     * @param end at last
     */
    private void cutAnywhere(int atLeast, int step, Act prepared, Act act, Check meanwhile, Check end) throws IOException {
        class Killed extends Error {
            private static final long serialVersionUID = 1L;
        }
        for (int at = 0; ; at += at < 30 ? 1 : step) {
            String when = "cut off at " + at;
            World w = new World();
            prepared.on(w);
            CutsceneChoice before = w.choice();
            DEPOT.fetched.clear();
            w.started.clear();
            AtomicInteger operations = new AtomicInteger();
            int last = at;
            Runnable kill = () -> {
                if (operations.getAndIncrement() >= last) throw new Killed();
            };
            Folders.before = w.before = w.files.before = kill;
            DEPOT.fault = (chunk, whole) -> {
                kill.run();
                return whole;
            };
            boolean cut = false;
            try {
                act.on(w);
                w.goOn();
            } catch (Killed e) {
                cut = true;
            } catch (IOException e) { // (the end of one of the threads that get the pieces)
                if (!(e.getCause() instanceof Killed)) throw e;
                cut = true;
            }
            Folders.before = w.before = w.files.before = () -> {};
            DEPOT.fault = (chunk, whole) -> whole;
            w.alive = false;
            if (!cut) {
                end.of(w, "in one go");
                assertTrue(at >= atLeast, "cut off only " + at + " times");
                return;
            }
            meanwhile.of(w, when);
            boolean unasked = w.choice().equals(before) && !GameDownload.unfinished(w.files).isPresent();
            w.goOn();
            if (unasked) act.on(w); // (the press was lost with it)
            w.goOn();
            w.goOn(); // (nothing is left, or what a repair found)
            end.of(w, when + ", and gone on with");
            w.nothingIsLeftOver();
        }
    }

    private static final Act NOTHING = w -> {};

    // ---- to the originals

    private static void originalsAlone(World w, String when) throws IOException {
        for (Original file : FILES) {
            assertArrayEquals(DEPOT.contents.get(file.name()), Files.readAllBytes(file.in(w.game)), when + ": " + file.name());
            for (Cutscene cutscene : SmallerCutscenes.of(file)) assertFalse(Files.exists(cutscene.in(w.game)), when + ": " + cutscene.label() + " is there still");
        }
        assertEquals(106 - 5, w.mp4s(), when); // (those whose originals this Steam hasn't stay with their stand-ins)
        assertEquals(106 - 5, w.count().smaller(), when);
        assertEquals(new GameDownload(ENGLISH, GameDownload.State.DONE), GameDownload.last(w.files).get(), when);
        assertFalse(CutsceneConversion.goesOn(w, w.files), when);
    }

    @Test
    void smallerOnesPlayUntilTheirOriginalIsThereAndGoThen() throws IOException {
        World w = new World();
        Set<String> moments = new HashSet<>(); // (how many of FILES have their original, and how many have no smaller ones any more)
        Folders.before = () -> moments.add(FILES.stream().filter(f -> Cutscenes.isThere(w.game, f)).count() + " " + FILES.stream().filter(f -> Cutscenes.look(w.game).smaller().bytes(f) == 0).count());
        w.press("Original").goOn();
        originalsAlone(w, "at the end");
        assertTrue(moments.containsAll(Set.of("0 0", "1 1", "2 2")), "they didn't go one by one: " + moments);
        assertEquals(List.of(), w.started);
    }

    @Test
    void theWayToTheOriginalsCutShortAnywhere() throws IOException {
        cutAnywhere(20, 1, NOTHING, w -> w.press("Original"), World::eachPlays, CutsceneWayBackTest::originalsAlone);
    }

    /** All of them there again: the game plays them itself, as before. */
    @Test
    void withTheLastSmallerOneGoneTheGameIsTold() throws IOException {
        World w = new World();
        for (Original file : Cutscenes.ALL) if (file.language() == Language.ENGLISH && !FILES.contains(file)) MadeUpCutscenes.original(file.in(w.game));
        w.press("Original").goOn();
        assertEquals(new Cutscenes.Count(0, 106, 0), w.count());
        assertEquals(0, w.mp4s());
        assertFalse(Files.exists(w.game.resolve(SmallerCutscenes.RECORD)));
        assertTrue(w.files.cutscenesTold > 0);
        assertFalse(w.files.toldOfSmaller);
    }

    @Test
    void aNoToTheMeteredConnectionLeavesTheSmallerOnes() throws IOException {
        World w = new World();
        w.files.metered = true;
        w.files.whileWaiting = () -> w.files.question.no();
        w.press("Original");
        assertThrows(StoppedException.class, () -> w.files.run(w.steam, w.account, (stage, done, total) -> {}));
        GameDownload.decline(w.files);
        assertEquals(GOOD, w.choice());
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
        assertFalse(CutsceneConversion.goesOn(w, w.files));
    }

    // ---- to none

    private static void noneIsThere(World w, String when) throws IOException {
        assertEquals(new Cutscenes.Count(0, 0, 106), w.count(), when);
        assertEquals(0, w.mp4s(), when);
        assertFalse(Files.exists(w.game.resolve(SmallerCutscenes.RECORD)), when);
        w.everyStandInHasItsIndex(when); // (without it the game would stand on black)
        assertEquals(new GameDownload(CutsceneChoice.NONE, GameDownload.State.DONE), GameDownload.last(w.files).get(), when);
        assertFalse(CutsceneConversion.goesOn(w, w.files), when);
        assertEquals(0, w.steam.opened, when);
    }

    @Test
    void noneTakesThemAwayWithoutSteam() throws IOException {
        World w = new World();
        Path part = Files.createDirectories(w.game.resolve("white_data/movie/received/cutscenes")).resolve("part");
        Files.write(part, new byte[99]);
        w.press("None").goOn();
        noneIsThere(w, "at the end");
        assertFalse(Files.exists(part)); // (what a PC had sent of one)
    }

    @Test
    void theWayToNoneCutShortAnywhere() throws IOException {
        cutAnywhere(100, 7, NOTHING, w -> w.press("None"), (w, when) -> {
            for (Path mp4 : Folders.list(w.game.resolve("white_data/movie"), ".mp4")) assertTrue(Files.size(mp4) == 9 || Mp4.read(mp4).frames() > 0, when);
            w.everyStandInHasItsIndex(when);
        }, CutsceneWayBackTest::noneIsThere);
    }

    @Test
    void nothingGoesWhileTheGameRuns() throws IOException {
        World w = new World();
        w.files.gameRuns = true;
        AtomicInteger waits = new AtomicInteger();
        w.files.whileWaiting = () -> {
            assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
            if (waits.incrementAndGet() == 10) w.files.gameRuns = false;
        };
        w.press("None").goOn();
        assertTrue(waits.get() >= 10);
        noneIsThere(w, "after the game");
    }

    /** Somebody else's, which the App never noted. */
    @Test
    void anMp4WithoutANoteIsLeft() throws IOException {
        World w = new World();
        Cutscene cutscene = SmallerCutscenes.of(SHORT).get(0);
        String noted = Files.readString(w.game.resolve(SmallerCutscenes.RECORD));
        Files.writeString(w.game.resolve(SmallerCutscenes.RECORD), noted.lines().filter(line -> !line.startsWith(cutscene.name())).collect(Collectors.joining("\n", "", "\n")));
        w.press("None").goOn();
        assertEquals(1, w.mp4s());
        assertTrue(Files.exists(cutscene.in(w.game)));
    }

    // ---- to the other quality

    private static void allInTheOther(World w, String when) throws IOException {
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count(), when);
        assertEquals(Set.of("smallest"), w.qualities(), when);
        for (Original file : FILES) {
            assertEquals(State.SMALLER, w.state(file), when);
            for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                assertArrayEquals(World.mp4(cutscene.scene().frames(), SmallerLevel.SMALLEST), Files.readAllBytes(cutscene.in(w.game)), when + ": " + cutscene.label());
            }
        }
        assertEquals(SMALLEST, w.choice(), when);
        assertTrue(CutsceneConversion.done(w), when);
        assertEquals(List.of(), CutsceneConversion.givenUp(w), when);
    }

    @Test
    void theOtherQualityReplacesThemOneAfterTheOther() throws IOException {
        World w = new World();
        Set<Integer> originals = new HashSet<>();
        w.whileMaking = () -> {
            assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
            originals.add((int) FILES.stream().filter(f -> Cutscenes.isThere(w.game, f)).count());
        };
        w.press("Smaller: Smallest").goOn();
        allInTheOther(w, "at the end");
        assertEquals(5, w.started.size()); // (those of somebody else have no quality that the App knows, and stay)
        assertTrue(Set.of(1, 2).containsAll(originals), "originals at once: " + originals);
        assertTrue(w.shown.stream().anyMatch(p -> p.line().equals("1 of 106 cutscenes are in the new quality") || p.line().equals("102 of 106 cutscenes are in the new quality")),
                w.shown.get(0).line());
        w.goOn();
        assertEquals(5, w.started.size());
    }

    @Test
    void theOtherQualityCutShortAnywhere() throws IOException {
        cutAnywhere(40, 1, NOTHING, w -> w.press("Smaller: Smallest"), World::eachPlays, CutsceneWayBackTest::allInTheOther);
    }

    /** One that was made and not noted before the end is of the quality that it was made in. */
    @Test
    void whatWasMadeInTheOtherQualityIsNotTakenForThisOne() throws IOException {
        World w = new World();
        Cutscene cutscene = SmallerCutscenes.of(SHORT).get(0);
        Files.write(cutscene.made(w.game, SmallerLevel.GOOD), World.mp4(cutscene.scene().frames(), SmallerLevel.GOOD));
        w.press("Smaller: Smallest").goOn();
        allInTheOther(w, "at the end");
        w.nothingIsLeftOver();
    }

    /** The choice and all that was known of it: what was done is done again, and what was paused is paused. */
    @Test
    void aNoToTheMeteredConnectionGoesBackToTheOldQuality() throws IOException {
        for (String before : List.of("done\nfrom steam\n", "paused\nfrom steam\n", "from steam\nmetered=yes\nfailed=z022_us.win32.mp4 2 the encoder stopped\n")) {
            World w = new World();
            w.record = before;
            w.metered = true;
            w.whilePaused = () -> w.question.no();
            w.whileDownloadWaits = () -> w.question.no();
            w.press("Smaller: Smallest");
            assertThrows(StoppedException.class, w::run);
            CutsceneConversion.decline(w, w.files);
            assertEquals(GOOD, w.choice());
            assertEquals(before, w.record);
            assertEquals(Set.of("good"), w.qualities());
        }
    }

    /** The originals one after the other, and beside each what it takes until the old ones are replaced, each as large as usual. */
    @Test
    void theRoomThatIsAskedForTheOtherQualityIsEnough() throws IOException {
        class Tight extends World {
            long room;
            long least = Long.MAX_VALUE;

            Tight() throws IOException {}

            long used() {
                long used = 0;
                for (Original file : FILES) {
                    long part = DepotPlan.part(file.in(game)).toFile().length();
                    used += Cutscenes.isThere(game, file) || part > 4096 ? file.bytes() : part;
                    for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                        long old = cutscene.in(game).toFile().length(), usual = SmallerLevel.SMALLEST.usualBytes(cutscene.scene().frames());
                        used += old > 1_000_000 ? old : usual;
                        if (Files.exists(cutscene.made(game, SmallerLevel.SMALLEST))) used += usual;
                    }
                }
                return used;
            }

            @Override
            public long freeBytes(Path folder) {
                return room - used();
            }

            @Override
            public synchronized boolean unlessBusy(GameDownload.Change change) throws IOException {
                boolean made = super.unlessBusy(change);
                least = Math.min(least, room - used());
                return made;
            }
        }
        Tight w = new Tight();
        StringBuilder noted = new StringBuilder();
        for (Original file : FILES) {
            for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                long size = Math.max(1_000_001, SmallerLevel.GOOD.usualBytes(cutscene.scene().frames()) / 4); // (smaller than the new ones can get)
                try (RandomAccessFile old = new RandomAccessFile(cutscene.in(w.game).toFile(), "rw")) {
                    old.setLength(size);
                }
                noted.append(cutscene.name()).append(' ').append(size).append(' ').append("0".repeat(64)).append(" good\n");
            }
        }
        for (String line : Files.readAllLines(w.game.resolve(SmallerCutscenes.RECORD))) if (line.endsWith(" found")) noted.append(line).append('\n');
        Files.writeString(w.game.resolve(SmallerCutscenes.RECORD), noted);
        w.room = w.used() + CutsceneConversion.neededWithDownload(Cutscenes.look(w.game), SmallerLevel.SMALLEST);
        w.press("Smaller: Smallest").goOn();
        assertEquals(Set.of("smallest"), w.qualities());
        assertTrue(w.least > 0, "it ran out of room by " + -w.least);
    }

    // ---- another choice while the work goes on

    /** Smaller ones are being made from Steam, or made anew, and the Player picks something else at any moment of it. */
    @Test
    void anotherChoiceInTheMiddleBeginsFromWhatIsThere() throws IOException {
        for (String first : List.of("Smaller: Good", "Smaller: Smallest")) {
            for (String then : List.of("Original", "None", "Smaller: Good", "Smaller: Smallest")) {
                if (first.equals(then)) continue;
                int moments = 0;
                for (int at = 1; ; at++, moments++) {
                    String when = first + ", then " + then + " at " + at;
                    World w = new World();
                    if (first.equals("Smaller: Good")) { // (from none)
                        for (Original file : FILES) SmallerCutscenes.delete(w.game, file);
                        w.files.record = "cutscenes=no\nstate=DONE\n";
                        w.record = "";
                    }
                    w.press(first);
                    int[] looks = {0};
                    int last = at;
                    w.whileMaking = () -> w.stopped |= ++looks[0] == last; // (ConversionService.instead)
                    boolean over = true;
                    try {
                        w.run();
                    } catch (StoppedException e) {
                        over = false;
                    }
                    if (over) break;
                    w.whileMaking = () -> {};
                    w.stopped = false;
                    assertEquals(0, w.names().stream().filter(n -> n.endsWith(".new") || n.endsWith(".making")).count(), when + ": something half made is left");
                    List<String> made = FILES.stream().flatMap(f -> SmallerCutscenes.of(f).stream()).filter(Cutscenes.look(w.game).smaller()::has).map(Cutscene::name).collect(Collectors.toList());
                    w.started.clear();
                    w.press(then).goOn();
                    if (then.equals("Original")) originalsAlone(w, when);
                    else if (then.equals("Smaller: Smallest")) allInTheOther(w, when);
                    else if (then.equals("Smaller: Good")) assertEquals(Set.of("good"), w.qualities(), when);
                    else assertEquals(0, w.mp4s(), when);
                    if (then.equals("Smaller: Good")) assertTrue(w.started.size() < 5 && made.size() == 5, when + ": what is still good was made again");
                    w.nothingIsLeftOver();
                }
                assertTrue(moments >= 10, first + ", then " + then + ": only " + moments + " moments");
            }
        }
    }

    /** From the originals on their way back again: what has come is made smaller, and the smaller ones that are still there stay. */
    @Test
    void onTheWayToTheOriginalsTheMindIsChanged() throws IOException {
        World w = new World().press("Original");
        AtomicInteger pieces = new AtomicInteger();
        DEPOT.fault = (chunk, whole) -> {
            if (pieces.incrementAndGet() == 5) w.files.stopped = true;
            return whole;
        };
        assertThrows(StoppedException.class, w::goOn);
        DEPOT.fault = (chunk, whole) -> whole;
        GameDownload.pause(w.files, true);
        w.eachPlays("paused");
        List<String> there = FILES.stream().flatMap(f -> SmallerCutscenes.of(f).stream()).filter(Cutscenes.look(w.game).smaller()::has).map(Cutscene::name).collect(Collectors.toList());
        assertTrue(there.size() > 0 && there.size() < 5, there.toString());
        w.press("Smaller: Good").goOn();
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
        for (String name : there) assertFalse(w.started.contains(name), name + " was made again");
        assertEquals(5, w.started.size() + there.size());
        w.nothingIsLeftOver();
    }

    // ---- other voices

    /** The page offers the Japanese originals, and asks about the English ones once they are there. */
    @Test
    void afterTheVoicesWereChangedTheSmallerOnesCanGo() throws IOException {
        World w = new World();
        for (Original file : Cutscenes.ALL) if (file.language() == Language.JAPANESE && !file.number().equals("000")) MadeUpCutscenes.original(file.in(w.game));
        CutscenesPage page = w.page(Language.JAPANESE);
        assertTrue(page.notInTheVoices().isPresent());
        w.press(page, page.gettingThem());
        w.goOn();
        assertEquals(JAPANESE.made(SmallerLevel.GOOD), w.choice());
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
        CutscenesPage after = w.page(Language.JAPANESE);
        Change go = after.afterwards(GameDownload.asksAbout(w.files)).orElseThrow();
        assertEquals("Delete the English cutscenes?", after.question(go).orElseThrow().title());
        w.press(after, go);
        w.goOn();
        assertEquals(JAPANESE, w.choice());
        assertEquals(new Cutscenes.Count(0, 0, 106), w.count());
        assertEquals(0, w.mp4s());
        assertTrue(Cutscenes.look(w.game).complete(Language.JAPANESE));
        assertFalse(w.files.toldOfSmaller);
        assertFalse(CutsceneConversion.goesOn(w, w.files));
    }

    // ---- a repair

    private static final int SECOND = 1; // (of THREE's)

    /** One with another byte in its middle and one that is gone, of two files. */
    private static void damage(World w) throws IOException {
        damageOne(w);
        Files.delete(SmallerCutscenes.of(SHORT).get(0).in(w.game));
    }

    private static void damageOne(World w) throws IOException {
        Path one = SmallerCutscenes.of(THREE).get(SECOND).in(w.game);
        byte[] bytes = Files.readAllBytes(one);
        bytes[bytes.length / 2] ^= 1;
        Files.write(one, bytes);
    }

    private static void repair(World w) throws IOException {
        GameDownload.begin(w.files, w.choice());
    }

    private static void repaired(World w, String when) throws IOException {
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count(), when);
        w.eachPlays(when);
        for (Cutscene cutscene : SmallerCutscenes.of(THREE)) assertArrayEquals(World.mp4(cutscene.scene().frames(), SmallerLevel.GOOD), Files.readAllBytes(cutscene.in(w.game)), when);
        assertEquals(State.SMALLER, w.state(THREE), when);
        assertEquals(State.SMALLER, w.state(SHORT), when);
        assertEquals(0, w.fetched(FIRST), when + ": the original of a good one was downloaded");
        assertTrue(Set.of("z010_us.win32_118867312.mp4", "z020_us.win32.mp4").containsAll(w.started), when + ": made again: " + w.started);
        assertTrue(CutsceneConversion.done(w), when);
    }

    @Test
    void aRepairMakesOnlyWhatIsDamagedAgain() throws IOException {
        World w = new World();
        damage(w);
        repair(w);
        w.files.run(w.steam, w.account, (stage, done, total) -> {});
        assertFalse(Files.exists(SmallerCutscenes.of(THREE).get(SECOND).in(w.game)), "the damaged one plays still");
        assertEquals(new Cutscenes.Count(104, 0, 2), w.count());
        assertTrue(CutsceneConversion.goesOn(w, w.files));
        w.goOn();
        repaired(w, "at the end");
        assertEquals(List.of("z010_us.win32_118867312.mp4", "z020_us.win32.mp4"), w.started.stream().sorted().collect(Collectors.toList()));
        assertEquals(2, w.fetched(THREE)); // (its 2 pieces, once)
    }

    /** With a single one, so that no other speaks for it after the end. */
    @Test
    void aRepairCutShortAnywhere() throws IOException {
        cutAnywhere(30, 1, w -> {
            damageOne(w);
            w.files.checkedCounts = false;
        }, CutsceneWayBackTest::repair, (w, when) -> {}, CutsceneWayBackTest::repaired);
    }

    @Test
    void aRepairWithNothingDamagedBeginsNothing() throws IOException {
        World w = new World();
        repair(w);
        List<Long> read = new ArrayList<>();
        w.files.run(w.steam, w.account, (stage, done, total) -> {
            if (stage == GameDownload.Stage.CHECKING && w.steam.opened == 0) read.add(total - done);
        });
        assertEquals(0L, read.get(read.size() - 1));
        assertEquals("done\nfrom steam\n", w.record);
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
        assertEquals(0, FILES.stream().mapToInt(w::fetched).sum());
    }

    /** Paused by the Player: it is found, and made once they go on. Sent by a PC: it is awaited again, and nothing is downloaded. */
    @Test
    void aRepairBeginsNothingThatWasNotAskedFor() throws IOException {
        World paused = new World();
        damage(paused);
        paused.record = "paused\n";
        repair(paused);
        paused.goOn();
        assertEquals(List.of(), paused.started);
        assertTrue(CutsceneConversion.paused(paused) && CutsceneConversion.downloads(paused));
        CutsceneConversion.pause(paused, false);
        paused.goOn();
        repaired(paused, "gone on with");

        DEPOT.fetched.clear();
        World sent = new World();
        damage(sent);
        sent.files.record = "cutscenes=from-pc\nstate=DONE\n";
        repair(sent);
        sent.goOn();
        assertEquals(0, FILES.stream().mapToInt(sent::fetched).sum());
        assertEquals("104 of 106 have come from your PC.", CutscenesPage.awaited(Cutscenes.look(sent.game), sent.choice()).get());
    }

    /** The record is gone and the cutscenes aren't: they are looked at, and nothing is downloaded for them. */
    @Test
    void wholeOnesWithoutANoteAreFound() throws IOException {
        World w = new World();
        String noted = Files.readString(w.game.resolve(SmallerCutscenes.RECORD));
        Files.writeString(w.game.resolve(SmallerCutscenes.RECORD), noted.lines().filter(line -> line.endsWith(" found")).collect(Collectors.joining("\n", "", "\n")));
        assertEquals(101, w.count().smaller());
        repair(w);
        w.goOn();
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
        assertEquals(List.of(), w.started);
        assertEquals(0, FILES.stream().mapToInt(w::fetched).sum());
    }

    @Test
    void aDamagedOneStaysWhileTheGameRuns() throws IOException {
        World w = new World();
        damage(w);
        Path one = SmallerCutscenes.of(THREE).get(SECOND).in(w.game);
        w.files.gameRuns = true;
        AtomicInteger waits = new AtomicInteger();
        w.files.whileWaiting = () -> {
            assertTrue(Files.exists(one));
            if (waits.incrementAndGet() == 10) w.files.gameRuns = false;
        };
        repair(w);
        w.goOn();
        assertTrue(waits.get() >= 10);
        repaired(w, "after the game");
    }
}
