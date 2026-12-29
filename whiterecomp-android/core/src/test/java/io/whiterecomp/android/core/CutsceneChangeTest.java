// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: from one choice of cutscenes to another (GameDownload.change, Cutscenes, DepotPlan) over real files and a Steam of the test's own:
// each choice after each other one, what an older App's record means, no connection, a game that runs, and the process ended between any two
// file operations. ("an update deletes and downloads nothing without a press", "nothing half made is taken for whole", "nothing is deleted
// or downloaded while the game runs", "Repair fetches no language that wasn't asked for")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.GameDownload.State;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.steam.ScriptedSteam;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(120)
class CutsceneChangeTest {
    private static final CutsceneChoice ENGLISH = CutsceneChoice.original(Language.ENGLISH), JAPANESE = CutsceneChoice.original(Language.JAPANESE);
    private static final List<CutsceneChoice> CHOICES = List.of(CutsceneChoice.NONE, ENGLISH, JAPANESE, CutsceneChoice.BOTH);

    @TempDir Path temp;
    private int worlds;

    @AfterEach
    void unhook() {
        Folders.before = () -> {};
    }

    /** One device with the game's folder and a Steam. */
    private final class World {
        final Path game;
        final DownloadDevice device;
        final FakeDepot depot = new FakeDepot().withJapanese();
        final ScriptedSteam steam = new ScriptedSteam();
        final List<Stage> stages = Collections.synchronizedList(new ArrayList<>());

        World() throws IOException {
            Path top = Files.createDirectory(temp.resolve("" + worlds++));
            game = Files.createDirectory(top.resolve("FINAL FANTASY XIII"));
            device = new DownloadDevice(top);
            steam.depot = depot;
        }

        void run() throws IOException {
            device.run(steam, new SteamAccount(new SteamAccount.Store() {
                @Override
                public String read() {
                    return "account=cid\ntoken=secret-token\n";
                }

                @Override
                public void write(String text) {}
            }), (stage, done, total) -> stages.add(stage));
        }

        World with(CutsceneChoice choice) throws IOException {
            GameDownload.begin(device, choice);
            run();
            depot.fetched.clear();
            stages.clear();
            return this;
        }

        /** The same device once more, for another try: quicker than downloading its game again. */
        World copy() throws IOException {
            World w = new World();
            for (Path p : Folders.walk(game)) {
                Path to = w.game.resolve(game.relativize(p));
                if (Files.isDirectory(p)) Files.createDirectories(to);
                else Files.copy(p, to);
            }
            w.device.record = device.record;
            return w;
        }

        /** As the page does it: what isn't wanted any more is deleted. */
        void change(CutsceneChoice to) throws IOException {
            Set<Language> delete = EnumSet.allOf(Language.class);
            delete.removeAll(to.originals());
            GameDownload.change(device, to, delete, null);
        }

        byte[] bytes(Language language) throws IOException {
            return Files.readAllBytes(game.resolve(name(language)));
        }

        boolean whole(Language language) throws IOException {
            return Arrays.equals(depot.contents.get(name(language)), bytes(language));
        }

        boolean standIn(Language language) throws IOException {
            return Arrays.equals(Arrays.copyOf(depot.contents.get(name(language)), 4096), bytes(language));
        }

        void is(CutsceneChoice choice, String when) throws IOException {
            for (Language language : Language.values()) {
                assertTrue(choice.originals().contains(language) ? whole(language) : standIn(language), when + ": " + language + " has " + bytes(language).length + " bytes");
            }
            everyStandInHasItsIndex(when);
            assertEquals(new GameDownload(choice, State.DONE), GameDownload.last(device).orElseThrow(), when);
            assertEquals(Set.of(), GameDownload.deleting(device), when);
            assertEquals(GameFiles.State.THERE, GameFiles.look(device.storage()).state(), when);
            try (Stream<Path> all = Files.walk(game)) {
                assertFalse(all.anyMatch(p -> p.toString().endsWith(".part")), when);
            }
        }

        /** Else the game stands on black where a later cutscene of the file would be (ticket 80). */
        void everyStandInHasItsIndex(String when) throws IOException {
            for (Cutscenes.Original file : Cutscenes.ALL) {
                if (file.in(game).toFile().length() == 4096) assertTrue(Files.exists(game.resolve(file.name() + ".heads")), when + ": no index beside " + file.name());
            }
        }

        String fetched(Language language) {
            return depot.fetched.stream().filter(sha -> depot.files().stream().filter(f -> f.name().equals(name(language))).anyMatch(f -> f.chunks().stream().anyMatch(c -> c.sha1().equals(sha))))
                    .count() + " chunks";
        }
    }

    private static String name(Language language) {
        return language == Language.ENGLISH ? FakeDepot.MOVIE : FakeDepot.JAPANESE_MOVIE;
    }

    // ---- from each choice to each other

    @Test
    void eachChoiceFollowsEachOther() throws IOException {
        for (CutsceneChoice from : CHOICES) {
            for (CutsceneChoice to : CHOICES) {
                World w = new World().with(from);
                w.is(from, "at first");
                w.change(to);
                w.run();
                w.is(to, from.text() + " to " + to.text());
                boolean wants = !from.originals().containsAll(to.originals());
                assertEquals(!wants, w.depot.fetched.isEmpty(), from.text() + " to " + to.text() + " fetched " + w.depot.fetched.size());
            }
        }
    }

    /** Whatever ends it: the process, at any file operation, any line of a record and any piece from Steam. */
    @Test
    void aChangeThatIsCutShortAnywhereGoesOnAndTakesNothingHalfForWhole() throws IOException {
        for (CutsceneChoice from : CHOICES) {
            World before = new World().with(from);
            for (CutsceneChoice to : CHOICES) {
                if (from.equals(to)) continue;
                int cuts = 0;
                for (int at = 0; ; at++) {
                    String when = from.text() + " to " + to.text() + ", cut off at " + at;
                    World w = before.copy();
                    boolean cut = cutOffAt(at, w, () -> {
                        w.change(to);
                        w.run();
                    });
                    if (!cut) break;
                    cuts++;
                    for (Language language : Language.values()) {
                        boolean had = from.originals().contains(language), wants = to.originals().contains(language);
                        assertTrue(w.whole(language) || w.standIn(language), when + ": " + language + " is neither whole nor a stand-in");
                        if (had && wants) assertTrue(w.whole(language), when + ": " + language + " is gone, and nobody asked for that");
                        if (!had && !wants) assertTrue(w.standIn(language), when + ": " + language + " came unasked");
                    }
                    w.everyStandInHasItsIndex(when);
                    assertEquals(GameFiles.State.THERE, GameFiles.look(w.device.storage()).state(), when + ": the game can't be played");
                    if (GameDownload.unfinished(w.device).isPresent()) w.run(); // (what the App does when it is opened)
                    else if (GameDownload.last(w.device).get().cutscenes().equals(from)) w.is(from, when + ", before it was asked for");
                    if (GameDownload.last(w.device).get().cutscenes().equals(to)) w.is(to, when + ", and gone on with");
                }
                assertTrue(cuts >= 5, from.text() + " to " + to.text() + " was cut off only " + cuts + " times");
            }
        }
    }

    private interface Act {
        void run() throws IOException;
    }

    /** Whether the act was ended before the operation of that number; from then on nothing of it touches the storage. */
    private static boolean cutOffAt(int at, World w, Act act) {
        AtomicInteger operations = new AtomicInteger();
        class Killed extends Error {
            private static final long serialVersionUID = 1L;
        }
        Runnable before = () -> {
            if (operations.getAndIncrement() >= at) throw new Killed();
        };
        Folders.before = before;
        w.device.before = before;
        w.depot.fault = (chunk, bytes) -> {
            before.run();
            return bytes;
        };
        try {
            act.run();
        } catch (Killed | IOException e) {
            if (operations.get() <= at) throw new AssertionError("ended by itself", e);
        } finally {
            Folders.before = () -> {};
            w.device.before = () -> {};
            w.depot.fault = (chunk, bytes) -> bytes;
        }
        return operations.get() > at;
    }

    // ---- sent from a PC

    @Test
    void awaitedFromAPcNothingIsDownloadedAndNoOriginalGoes() throws IOException {
        CutsceneChoice sent = CutsceneChoice.NONE.sent();
        for (CutsceneChoice from : CHOICES) {
            World w = new World().with(from);
            assertTrue(PcCutscenes.await(w.device, sent));
            assertEquals(new GameDownload(sent, State.DONE), GameDownload.last(w.device).get());
            assertEquals(from.originals().contains(Language.ENGLISH), w.whole(Language.ENGLISH), from.text());
            GameDownload.begin(w.device, sent); // (a repair)
            w.run();
            assertEquals("0 chunks", w.fetched(Language.ENGLISH), from.text() + ", repaired");
            assertEquals(from.originals().contains(Language.ENGLISH), w.whole(Language.ENGLISH), from.text() + ", repaired");
        }
        World setup = new World().with(sent); // (in setup: the game without them)
        assertTrue(setup.standIn(Language.ENGLISH) && setup.standIn(Language.JAPANESE));
        setup.everyStandInHasItsIndex("in setup");
        GameDownload.begin(setup.device, sent);
        String unfinished = setup.device.record;
        assertFalse(PcCutscenes.await(setup.device, CutsceneChoice.NONE));
        assertEquals(unfinished, setup.device.record);
    }

    /** Original and Smaller leave it where it is; None is asked about, and takes it away. */
    @Test
    void takingThatBackLeavesWhatHasComeButForNone() throws IOException {
        World w = full();
        w.device.record = "cutscenes=from-pc\nstate=DONE\n";
        SmallerCutscenes.Cutscene first = SmallerCutscenes.of(Cutscenes.ALL.get(0)).get(0);
        Path mp4 = Files.write(w.game.resolve("one.mp4"), MadeUpMp4.of(first.scene()));
        SmallerCutscenes.put(w.game, first, mp4, SmallerCutscenes.check(first, mp4, SmallerCutscenes.FOUND, n -> {}));
        assertTrue(GameDownload.choose(w.device, CutsceneChoice.NONE.made(SmallerLevel.GOOD)));
        assertTrue(Cutscenes.look(w.game).smaller().has(first, SmallerLevel.GOOD));
        assertEquals(1, Cutscenes.look(w.game).count(Language.ENGLISH).smaller());
        w.change(CutsceneChoice.NONE);
        w.run();
        assertEquals(new GameDownload(CutsceneChoice.NONE, State.DONE), GameDownload.last(w.device).get());
        assertEquals(0, Cutscenes.look(w.game).count(Language.ENGLISH).smaller());
    }

    // ---- what is deleted

    /** Every file of both languages, as the page's None finds them. */
    private World full(Language... originals) throws IOException {
        World w = new World();
        MadeUpCutscenes.standIns(w.game, Language.values());
        MadeUpCutscenes.originals(w.game, originals);
        Files.createDirectories(w.game.resolve(GameFiles.PROGRAM).getParent());
        Files.write(w.game.resolve(GameFiles.PROGRAM), new byte[9]);
        w.device.record = "cutscenes=" + new CutsceneChoice(Set.of(originals)).text() + "\nstate=DONE\n";
        w.steam.connectFails = SteamException.Kind.NO_CONNECTION;
        return w;
    }

    @Test
    void noneTakesNoConnectionWhereTheOriginalsAreWhole() throws IOException {
        World w = full(Language.ENGLISH, Language.JAPANESE);
        w.change(CutsceneChoice.NONE);
        w.run();
        assertEquals(0, w.steam.opened);
        assertEquals(new GameDownload(CutsceneChoice.NONE, State.DONE), GameDownload.last(w.device).get());
        Cutscenes now = Cutscenes.look(w.game);
        assertEquals(Set.of(), now.present());
        for (Cutscenes.Original file : Cutscenes.ALL) {
            assertEquals(Cutscenes.State.STAND_IN, now.there().get(file), file.name());
            assertArrayEquals(Arrays.copyOf(MadeUpCutscenes.file(7, 8000), 4096), Files.readAllBytes(file.in(w.game)));
        }
        w.everyStandInHasItsIndex("None");
        assertEquals(0, w.device.cutscenesTold);
    }

    /** Beside stand-ins the Runtime plays originals only when told to, so it is told before the first is gone. */
    @Test
    void oneLanguageGoesAndTheOtherGoesOnPlaying() throws IOException {
        World w = full(Language.ENGLISH, Language.JAPANESE);
        List<Integer> toldAt = new ArrayList<>();
        Folders.before = () -> toldAt.add(w.device.cutscenesTold);
        w.change(ENGLISH);
        w.run();
        assertEquals(0, w.steam.opened);
        assertEquals(1, toldAt.get(0));
        Cutscenes now = Cutscenes.look(w.game);
        assertTrue(now.complete(Language.ENGLISH));
        assertEquals(Set.of(Language.ENGLISH), now.present());
    }

    /** One that is damaged where it begins would leave a stand-in that isn't one: Steam has it. */
    @Test
    void anOriginalWithoutItsHeadGetsItsStandInFromSteam() throws IOException {
        World w = new World().with(ENGLISH);
        byte[] bytes = w.bytes(Language.ENGLISH);
        bytes[17] ^= 1;
        Files.write(w.game.resolve(FakeDepot.MOVIE), bytes);
        w.change(CutsceneChoice.NONE);
        w.run();
        w.is(CutsceneChoice.NONE, "afterwards");
    }

    @Test
    void nothingIsDeletedWhileTheGameRuns() throws IOException {
        World w = full(Language.ENGLISH);
        w.device.gameRuns = true;
        AtomicInteger waits = new AtomicInteger();
        w.device.whileWaiting = () -> {
            assertTrue(Cutscenes.look(w.game).complete(Language.ENGLISH));
            if (waits.incrementAndGet() == 10) w.device.gameRuns = false;
        };
        w.change(CutsceneChoice.NONE);
        w.run();
        assertTrue(waits.get() >= 10);
        assertTrue(w.stages.contains(Stage.GAME_RUNS));
        assertEquals(Set.of(), Cutscenes.look(w.game).present());
    }

    @Test
    void aGameThatStartsMeanwhileKeepsTheRest() throws IOException {
        World w = full(Language.ENGLISH);
        AtomicInteger moved = new AtomicInteger();
        List<Long> there = new ArrayList<>();
        Folders.before = () -> {
            if (moved.incrementAndGet() == 6) w.device.gameRuns = true; // (amid the third file, which comes to its end)
        };
        w.device.whileWaiting = () -> {
            there.add(Cutscenes.look(w.game).bytesThere(Language.ENGLISH));
            if (there.size() == 10) w.device.gameRuns = false;
        };
        w.change(CutsceneChoice.NONE);
        w.run();
        assertEquals(1, Set.copyOf(there).size(), "something went while the game ran");
        assertTrue(there.get(0) > 0);
        assertEquals(Set.of(), Cutscenes.look(w.game).present());
    }

    /** Wanted again before its turn came: it stays. */
    @Test
    void aLanguageThatIsWantedAgainStays() throws IOException {
        World w = full(Language.ENGLISH, Language.JAPANESE);
        w.change(CutsceneChoice.NONE);
        w.device.stopped = true;
        assertThrows(StoppedException.class, w::run);
        w.device.stopped = false;
        GameDownload.change(w.device, JAPANESE, Set.of(), null);
        w.run();
        assertEquals(Set.of(Language.JAPANESE), Cutscenes.look(w.game).present());
        assertTrue(Cutscenes.look(w.game).complete(Language.JAPANESE));
    }

    // ---- what is downloaded

    @Test
    void anotherChoiceOverAWholeGameLooksAtNothingElse() throws IOException {
        World w = new World().with(ENGLISH);
        byte[] zone = Files.readAllBytes(w.game.resolve(FakeDepot.ZONE));
        zone[5] ^= 1;
        Files.write(w.game.resolve(FakeDepot.ZONE), zone);
        List<Long> asked = new ArrayList<>();
        w.device.metered = true;
        w.device.whileWaiting = () -> w.device.question.open().ifPresent(left -> {
            asked.add(left);
            try {
                w.device.question.yes();
            } catch (IOException e) {
                fail(e);
            }
        });
        GameDownload.change(w.device, CutsceneChoice.BOTH, Set.of(), null);
        assertTrue(GameDownload.ofCutscenesAlone(w.device));
        w.run();
        assertEquals(List.of((long) w.depot.contents.get(FakeDepot.JAPANESE_MOVIE).length), asked); // (the question names what is to come)
        assertEquals("2 chunks", w.fetched(Language.JAPANESE));
        assertEquals(2, w.depot.fetched.size());
        assertArrayEquals(zone, Files.readAllBytes(w.game.resolve(FakeDepot.ZONE))); // (which is the repair's)
        w.with(CutsceneChoice.BOTH).is(CutsceneChoice.BOTH, "repaired");
        assertArrayEquals(w.depot.contents.get(FakeDepot.ZONE), Files.readAllBytes(w.game.resolve(FakeDepot.ZONE)));
    }

    @Test
    void aNoToAMeteredConnectionTakesTheChoiceBack() throws IOException {
        for (CutsceneChoice before : CHOICES) {
            if (before.equals(CutsceneChoice.BOTH)) continue;
            World w = new World().with(before);
            w.device.metered = true;
            w.device.whileWaiting = () -> w.device.question.no();
            GameDownload.change(w.device, CutsceneChoice.BOTH, Set.of(), Language.ENGLISH);
            assertThrows(StoppedException.class, w::run);
            GameDownload.decline(w.device);
            w.is(before, "after the no");
            assertEquals(Optional.empty(), GameDownload.asksAbout(w.device));
        }
    }

    @Test
    void withoutRoomNothingOfTheChoiceIsBegun() throws IOException {
        World w = new World().with(ENGLISH);
        w.device.free = 200_000_000L;
        GameDownload.change(w.device, CutsceneChoice.BOTH, Set.of(), null);
        assertTrue(GameDownload.problem(assertThrows(IOException.class, w::run)).contains("Make some room"));
        assertTrue(w.depot.fetched.isEmpty());
        assertTrue(w.standIn(Language.JAPANESE));
    }

    /** A setup that isn't over goes on with the new choice, and with the rest of the game. */
    @Test
    void aChoiceChangedAmidTheFirstDownloadChangesNothingElse() throws IOException {
        World w = new World();
        w.depot.fault = (chunk, bytes) -> {
            if (w.depot.in(FakeDepot.JAPANESE_MOVIE, chunk)) w.device.stopped = true;
            return bytes;
        };
        GameDownload.begin(w.device, CutsceneChoice.BOTH);
        assertThrows(StoppedException.class, w::run);
        w.depot.fault = (chunk, bytes) -> bytes;
        w.device.stopped = false;
        assertTrue(w.whole(Language.ENGLISH));
        w.change(CutsceneChoice.NONE);
        assertFalse(GameDownload.ofCutscenesAlone(w.device));
        w.run();
        w.is(CutsceneChoice.NONE, "gone on with");
    }

    /** A folder that has cutscenes and not the game's program, and that no record is about: setup picks None over it. */
    @Test
    void noneInSetupDeletesWhatIsThereAndDownloadsTheRest() throws IOException {
        World w = new World().with(CutsceneChoice.BOTH);
        Files.delete(w.game.resolve(FakeDepot.PROGRAM));
        w.device.record = "";
        w.change(CutsceneChoice.NONE);
        w.run();
        w.is(CutsceneChoice.NONE, "set up");
        assertEquals("0 chunks", w.fetched(Language.ENGLISH));
    }

    // ---- the index beside each stand-in

    /** The process ended at any operation of a first download without cutscenes. */
    @Test
    void aFirstDownloadCutShortAnywhereLeavesNoStandInWithoutItsIndex() throws IOException {
        int cuts = 0;
        for (int at = 0; ; at++, cuts++) {
            World w = new World();
            GameDownload.begin(w.device, CutsceneChoice.NONE);
            if (!cutOffAt(at, w, w::run)) break;
            w.everyStandInHasItsIndex("cut off at " + at);
            w.run();
            w.is(CutsceneChoice.NONE, "gone on with after " + at);
        }
        assertTrue(cuts >= 10, cuts + " cuts");
    }

    /** An App before this wrote none. Its folder gets them at the App's next look, and nothing else of it changes. */
    @Test
    void anOlderFolderGetsItsIndexesWithoutADownload() throws IOException {
        World w = full(Language.JAPANESE);
        assertEquals(18, CutsceneIndex.completeAll(w.game));
        w.everyStandInHasItsIndex("looked at");
        assertFalse(Files.exists(w.game.resolve("white_data/movie/z000.win32.wmp.heads"))); // (the original there says it all)
        assertEquals(Set.of(Language.JAPANESE), Cutscenes.look(w.game).present());
        assertEquals(0, CutsceneIndex.completeAll(w.game));
        assertEquals(0, CutsceneIndex.completeAll(temp.resolve("no such game")));
    }

    @Test
    void aRepairGivesTheIndexesToo() throws IOException {
        World w = new World().with(ENGLISH);
        Files.delete(w.game.resolve(FakeDepot.JAPANESE_MOVIE + ".heads"));
        w.with(ENGLISH).is(ENGLISH, "repaired");
        assertEquals(List.of(), w.depot.fetched);
    }

    /** One made by another program for the same file stays, if it has every cutscene; one that was cut off is made anew. */
    @Test
    void anIndexThatIsThereStaysWhenItIsWhole() throws IOException {
        World w = full();
        Path index = w.game.resolve("white_data/movie/z016_us.win32.wmp.heads");
        CutsceneIndex.completeAll(w.game);
        String whole = Files.readString(index);
        String other = whole.replace(" 6480 ", " 848 ");
        Files.writeString(index, other);
        CutsceneIndex.completeAll(w.game);
        assertEquals(other, Files.readString(index));
        Files.writeString(index, whole.substring(0, 60));
        assertEquals(1, CutsceneIndex.completeAll(w.game));
        assertEquals(whole, Files.readString(index));
    }

    /** The lines that cutscene.sh printed from the original's own headers (ticket 80); the whole table was compared with all 36 by a script. */
    @Test
    void theIndexHasTheOriginalsNumbers() throws IOException {
        World w = full();
        CutsceneIndex.completeAll(w.game);
        assertTrue(Files.readString(w.game.resolve("white_data/movie/z016_us.win32.wmp.heads")).startsWith(
                "16 3782 1280 736 5000000 166833\n183886044 6480 1280 736 5000000 166833\n535752572 1859 1280 736 10000000 333667\n"));
        assertEquals("16 5160 1280 736 5000000 166833\n", Files.readString(w.game.resolve("white_data/movie/z000.win32.wmp.heads")));
        for (Language language : Language.values()) {
            assertEquals(106, Cutscenes.ALL.stream().filter(f -> f.language() == language).mapToInt(f -> CutsceneIndex.scenes(f).size()).sum());
        }
    }

    // ---- a repair

    @Test
    void aRepairFetchesNoLanguageThatWasNotAskedFor() throws IOException {
        for (Language asked : Language.values()) {
            World w = new World().with(CutsceneChoice.original(asked));
            Files.delete(w.game.resolve(name(asked)));
            w.with(CutsceneChoice.original(asked)); // (fetched again)
            w.is(CutsceneChoice.original(asked), "repaired");
            byte[] damaged = w.bytes(asked);
            damaged[99] ^= 1;
            Files.write(w.game.resolve(name(asked)), damaged);
            GameDownload.begin(w.device, CutsceneChoice.original(asked));
            w.run();
            w.is(CutsceneChoice.original(asked), "repaired once more");
            assertEquals("1 chunks", w.fetched(asked));
            assertEquals("0 chunks", w.fetched(asked.other()));
        }
    }

    @Test
    void aRepairLeavesOriginalsAloneThatWereNotAskedFor() throws IOException {
        World w = new World().with(CutsceneChoice.BOTH);
        w.with(ENGLISH);
        assertTrue(w.whole(Language.JAPANESE));
        assertTrue(w.whole(Language.ENGLISH));
        assertEquals("0 chunks", w.fetched(Language.JAPANESE));
    }

    /** The one of English is made, and its original is gone. */
    private World smaller() throws IOException {
        World w = new World().with(CutsceneChoice.NONE);
        Cutscenes.Original file = Cutscenes.ALL.get(0);
        assertEquals(FakeDepot.MOVIE, file.name());
        SmallerCutscenes.Cutscene cutscene = SmallerCutscenes.of(file).get(0);
        Path mp4 = Files.write(cutscene.made(w.game, SmallerLevel.GOOD), MadeUpMp4.of(cutscene.scene()));
        SmallerCutscenes.put(w.game, cutscene, mp4, SmallerCutscenes.check(cutscene, mp4, "good", n -> {}));
        w.device.record = "cutscenes=smaller:good\nstate=DONE\n";
        assertEquals(Cutscenes.State.SMALLER, Cutscenes.look(w.game).there().get(file));
        return w;
    }

    /** The whole repair, with the choice that the Steam page gives it. */
    @Test
    void aRepairLeavesSmallerCutscenesAloneAndFetchesNoOriginal() throws IOException {
        World w = smaller();
        byte[] mp4 = Files.readAllBytes(w.game.resolve("white_data/movie/z000_us.win32.mp4"));
        CutsceneChoice wanted = CutscenesPage.wantedBy(GameDownload.last(w.device), Cutscenes.look(w.game));
        GameDownload.begin(w.device, wanted);
        w.run();
        assertEquals(List.of(), w.depot.fetched);
        assertArrayEquals(mp4, Files.readAllBytes(w.game.resolve("white_data/movie/z000_us.win32.mp4")));
        assertEquals(new GameDownload(wanted, State.DONE), GameDownload.last(w.device).get());
        assertEquals(Cutscenes.State.SMALLER, Cutscenes.look(w.game).there().get(Cutscenes.ALL.get(0)));
        assertTrue(w.device.toldOfSmaller);
        assertTrue(w.standIn(Language.JAPANESE));
    }

    /** Halfway through: the original that isn't made yet stays, and what is damaged elsewhere is mended. */
    @Test
    void aRepairHalfwayLeavesTheOriginalsThatAreStillToBeMade() throws IOException {
        World w = new World().with(ENGLISH);
        w.device.record = "cutscenes=smaller:good\nstate=DONE\n";
        byte[] zone = Files.readAllBytes(w.game.resolve(FakeDepot.ZONE));
        zone[5] ^= 1;
        Files.write(w.game.resolve(FakeDepot.ZONE), zone);
        GameDownload.begin(w.device, ENGLISH.made(SmallerLevel.GOOD));
        w.run();
        assertTrue(w.whole(Language.ENGLISH));
        assertEquals(1, w.depot.fetched.size());
        assertFalse(w.device.toldOfSmaller);
    }

    /** The other voices' originals beside them. */
    @Test
    void theOtherLanguageComesAndGoesBesideSmallerOnes() throws IOException {
        World w = smaller();
        GameDownload.change(w.device, JAPANESE.made(SmallerLevel.GOOD), Set.of(), null);
        w.run();
        assertTrue(w.whole(Language.JAPANESE));
        assertEquals("0 chunks", w.fetched(Language.ENGLISH));
        assertTrue(w.device.toldOfSmaller);
        GameDownload.change(w.device, CutsceneChoice.NONE.made(SmallerLevel.GOOD), Set.of(Language.JAPANESE), null);
        w.run();
        assertTrue(w.standIn(Language.JAPANESE));
        assertEquals(Cutscenes.State.SMALLER, Cutscenes.look(w.game).there().get(Cutscenes.ALL.get(0)));
    }

    /** Found on a card by an App that has no record: what is there is what is wanted, and nothing goes on by itself. */
    @Test
    void smallerOnesWithoutARecordCountAsWanted() throws IOException {
        World w = smaller();
        w.device.record = "";
        assertEquals(CutsceneChoice.NONE.made(SmallerLevel.GOOD), CutscenesPage.wantedBy(GameDownload.last(w.device), Cutscenes.look(w.game)));
    }

    // ---- records of the App before this

    @Test
    void anOlderRecordMeansWhatItDid() throws IOException {
        DownloadDevice device = new World().device;
        device.record = "cutscenes=yes\nstate=DONE\n";
        assertEquals(new GameDownload(CutsceneChoice.BOTH, State.DONE), GameDownload.last(device).get());
        device.record = "cutscenes=no\nstate=DONE\n";
        assertEquals(new GameDownload(CutsceneChoice.NONE, State.DONE), GameDownload.last(device).get());
        assertEquals(Optional.empty(), GameDownload.unfinished(device)); // (so nothing goes on by itself)
        assertEquals(Set.of(), GameDownload.deleting(device));
        assertEquals(Optional.empty(), GameDownload.asksAbout(device));
    }

    @Test
    void anOlderDownloadThatIsNotOverGoesOnAsItWasBegun() throws IOException {
        for (boolean with : new boolean[] {true, false}) {
            World w = new World();
            w.device.record = "cutscenes=" + (with ? "yes" : "no") + "\nstate=RUNNING\nnothing changed since=none\n";
            assertFalse(GameDownload.ofCutscenesAlone(w.device));
            w.run();
            w.is(with ? CutsceneChoice.BOTH : CutsceneChoice.NONE, "an older record");
        }
    }

    /** The words that an older App wrote for what there was before. */
    @Test
    void aNoToAnOlderRepairGoesBackToWhatItSays() throws IOException {
        DownloadDevice device = new World().device;
        device.record = "cutscenes=no\nstate=RUNNING\nnothing changed since=with\n";
        GameDownload.decline(device);
        assertEquals(new GameDownload(CutsceneChoice.BOTH, State.DONE), GameDownload.last(device).get());
        device.record = "cutscenes=yes\nstate=RUNNING\nnothing changed since=without\n";
        GameDownload.decline(device);
        assertEquals(new GameDownload(CutsceneChoice.NONE, State.DONE), GameDownload.last(device).get());
        device.record = "cutscenes=yes\nstate=RUNNING\nnothing changed since=none\n";
        GameDownload.decline(device);
        assertEquals(Optional.empty(), GameDownload.last(device));
    }

    // ---- the question about the voices before

    @Test
    void theOtherLanguageIsAskedAboutOnceItsSuccessorIsThere() throws IOException {
        World w = new World().with(ENGLISH);
        GameDownload.change(w.device, CutsceneChoice.BOTH, Set.of(), Language.ENGLISH);
        assertEquals(Optional.empty(), GameDownload.asksAbout(w.device)); // (nothing is there yet)
        GameDownload.pause(w.device, true);
        GameDownload.pause(w.device, false);
        w.run();
        assertEquals(Optional.of(Language.ENGLISH), GameDownload.asksAbout(w.device));
        GameDownload.asked(w.device);
        assertEquals(Optional.empty(), GameDownload.asksAbout(w.device));
        w.is(CutsceneChoice.BOTH, "asked");
    }
}
