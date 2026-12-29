// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the smaller cutscenes straight from Steam (CutsceneConversion with CutsceneDownload) over real files, a Steam of the test's own and a
// stand-in for the converter; the download runs on a thread of its own, as on the device. ("an original is never gone before every cutscene of its
// file is there, checked and noted, whatever is cut off when", "nothing half downloaded is taken for whole", "never more originals are on the
// device than allowed, and the space is looked at before each", "nothing is converted or downloaded while the game runs", "an update downloads
// nothing without a press")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CutsceneConversion.Progress;
import io.whiterecomp.android.core.CutsceneConversion.Stage;
import io.whiterecomp.android.core.CutsceneConversionTest.Does;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(120)
class SmallerFromSteamTest {
    private static final CutsceneChoice SMALLER = CutsceneChoice.original(Language.ENGLISH).made(SmallerLevel.GOOD);
    /** One cutscene (46 MB), three (605 MB), one (149 MB) and five (579 MB). */
    private static final Original SHORT = english("020"), THREE = english("010"), ONE = english("022"), FIVE = english("015");
    private static final FakeDepot DEPOT = new FakeDepot().withEnglish(); // (making it takes longer than a test)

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

    /** How large the smaller ones come out in a world with a storage of its own, against what is usual. */
    private double sizes = 1;

    /** What one takes that is being made: its original, and its smaller ones as large as they can come out. */
    private static long takes(Original file) {
        return file.bytes() + most(file);
    }

    private static long most(Original file) {
        return SmallerLevel.GOOD.mostBytes(SmallerCutscenes.of(file).stream().mapToLong(cutscene -> cutscene.scene().frames()).sum());
    }

    private static final long TO_SPARE = 256_000_000;

    // ---- the worlds

    /** One where only these are left to do: the others are noted as made, each of 9 bytes. */
    private final class World extends CutsceneConversionTest.World {
        /** How much its storage has beside the game; -1 for more than is ever needed. The files count with the sizes that real ones have. */
        volatile long room = -1;
        private final List<Original> left;
        volatile int mostOriginals;
        volatile long leastFree = Long.MAX_VALUE;

        World(Original... left) throws IOException {
            super(temp);
            this.left = Arrays.asList(left);
            steam.depot = DEPOT;
            files.record = "cutscenes=no\nstate=DONE\n";
            StringBuilder record = new StringBuilder();
            for (Original file : Cutscenes.ALL) {
                if (file.language() != Language.ENGLISH || Arrays.asList(left).contains(file)) continue;
                for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                    Files.write(cutscene.in(game), new byte[9]);
                    record.append(cutscene.name()).append(" 9 ").append("0".repeat(64)).append(" good\n");
                }
            }
            Files.write(game.resolve(SmallerCutscenes.RECORD), record.toString().getBytes(StandardCharsets.UTF_8));
        }

        World pressed() throws IOException {
            assertTrue(CutsceneConversion.begin(this, files, SMALLER, true));
            return this;
        }

        private File part(Original file) {
            return DepotPlan.part(file.in(game)).toFile();
        }

        /** Originals of the game's, whole or in parts. */
        private List<Original> originals() {
            return Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH && (f.in(game).toFile().length() > 1 << 20 || part(f).length() > 4096)).collect(Collectors.toList());
        }

        void look() {
            mostOriginals = Math.max(mostOriginals, originals().size());
            if (room >= 0) leastFree = Math.min(leastFree, room - used());
        }

        @Override
        public long freeBytes(Path folder) {
            return room < 0 ? free : Math.max(0, room - used());
        }

        private long used() {
            long used = 0;
            for (Original file : left) {
                used += file.in(game).toFile().length() > 1 << 20 ? file.bytes() : part(file).length();
                for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                    if (Files.exists(cutscene.in(game)) || Files.exists(cutscene.made(game, SmallerLevel.GOOD))) used += (long) (sizes * SmallerLevel.GOOD.usualBytes(cutscene.scene().frames()));
                }
            }
            return used;
        }

        @Override
        public synchronized boolean unlessBusy(GameDownload.Change change) throws IOException {
            before.run();
            look();
            boolean made = super.unlessBusy(change);
            look();
            return made;
        }

        @Override
        public void pause(long millis) {
            look();
            super.pause(millis);
        }

        void made(String when, Original... of) throws IOException {
            for (Original file : of) {
                assertEquals(State.SMALLER, state(file), when + ": " + file.name());
                for (Cutscene cutscene : SmallerCutscenes.of(file)) assertArrayEquals(MadeUpMp4.of(cutscene.scene()), Files.readAllBytes(cutscene.in(game)), when + ": " + cutscene.label());
                assertArrayEquals(Arrays.copyOf(DEPOT.contents.get(file.name()), 4096), Files.readAllBytes(file.in(game)), when + ": the stand-in of " + file.name());
                assertTrue(Files.exists(game.resolve(file.name() + ".heads")), when + ": no index");
            }
            nothingIsLeftOver();
        }

        int fetched(Original file) {
            return (int) DEPOT.fetched.stream().filter(sha -> DEPOT.files().stream().filter(f -> f.name().equals(file.name())).anyMatch(f -> f.chunks().stream().anyMatch(c -> c.sha1().equals(sha))))
                    .count();
        }

        boolean said(String start) {
            return shown.stream().map(Progress::downloading).anyMatch(line -> line.startsWith(start));
        }

        /** What is there of the game's movie folder, by name and size. */
        Set<String> sizes() {
            try {
                return names().stream().map(n -> n + " " + game.resolve(Cutscenes.FOLDER + n).toFile().length()).collect(Collectors.toSet());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    // ---- the whole way

    @Test
    void eachIsDownloadedMadeSmallerAndItsOriginalGoes() throws IOException {
        World w = new World(SHORT, THREE, ONE).pressed();
        w.run();
        w.made("at the end", SHORT, THREE, ONE);
        assertEquals(List.of("z010_us.win32.mp4", "z010_us.win32_118867312.mp4", "z010_us.win32_290475520.mp4", "z020_us.win32.mp4", "z022_us.win32.mp4"), w.started);
        assertEquals(6, DEPOT.fetched.size()); // (2 chunks each, each once)
        assertEquals("done\nfrom steam\n", w.record);
        assertEquals("cutscenes=smaller:good\nstate=DONE\n", w.files.record);
        assertFalse(CutsceneConversion.goesOn(w, w.files));
        assertEquals(w.steam.opened, w.steam.closed);
        assertTrue(w.said("Downloading z010_us"));
        assertTrue(w.mostOriginals <= 2, w.mostOriginals + " originals at once");
        w.run(); // (nothing is left)
        assertEquals(6, DEPOT.fetched.size());
    }

    @Test
    void theDownloadIsSaidInOneUnit() {
        assertEquals("Downloading z022_us: 25 of 150 MB", new CutsceneConversion.Download(ONE, GameDownload.Stage.DOWNLOADING, 25_165_824, 149_432_204).line());
        assertEquals("Downloading z008_us: 0.4 GB of 3.0 GB", new CutsceneConversion.Download(english("008"), GameDownload.Stage.DOWNLOADING, 419_430_400, 2_908_082_948L).line());
    }

    /** With None before, on a device with just the room that the page asks for, all 106 of them. */
    @Test
    void theRoomThatIsAskedForIsEnoughForAll() throws IOException {
        World w = new World(Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH).toArray(Original[]::new));
        w.room = CutsceneConversion.neededWithDownload(Cutscenes.look(w.game), SmallerLevel.GOOD);
        w.pressed().run();
        assertEquals(new Cutscenes.Count(106, 0, 0), Cutscenes.look(w.game).count(Language.ENGLISH));
        assertEquals(106, w.started.size());
        assertTrue(w.mostOriginals <= 2, w.mostOriginals + " originals at once");
        assertTrue(w.leastFree > 0, "it ran out of room by " + -w.leastFree);
    }

    /** As much room, and all of them come out larger than usual: it goes as far as it can, and stops before a file, which it says. */
    @Test
    void largerOnesThanUsualStopItCleanlyBeforeAFile() throws IOException {
        for (double larger : new double[] {1.05, 1.15, 1.4}) {
            sizes = larger;
            World w = new World(Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH).toArray(Original[]::new));
            w.room = CutsceneConversion.neededWithDownload(Cutscenes.look(w.game), SmallerLevel.GOOD);
            w.pressed();
            String said = "";
            try {
                w.run();
            } catch (GameFilesException e) {
                said = e.getMessage();
            }
            String when = "larger by " + larger;
            Cutscenes there = Cutscenes.look(w.game);
            assertTrue(w.leastFree > 0, when + ": it ran out of room by " + -w.leastFree);
            assertEquals(List.of(), w.originals(), when + ": an original is left halfway");
            w.nothingIsLeftOver();
            int made = 0;
            for (Original file : Cutscenes.ALL) {
                if (file.language() != Language.ENGLISH) continue;
                long of = SmallerCutscenes.of(file).stream().filter(there.smaller()::has).count();
                assertTrue(of == 0 || there.there().get(file) == State.SMALLER, when + ": " + file.name() + " has " + of);
                made += of;
            }
            assertEquals(made == 106, said.isEmpty(), when + ": " + made + " made, and it said: " + said);
            if (made < 106) assertTrue(said.startsWith("The next original and what is made of it need "), said);
            if (larger > 1.3) assertTrue(made < 106, "there was room for all, so nothing is shown");
            assertTrue(made > 80, when + ": only " + made);
            w.room += 8_000_000_000L; // (somebody made room, and pressed "Try again")
            w.run();
            assertEquals(new Cutscenes.Count(106, 0, 0), Cutscenes.look(w.game).count(Language.ENGLISH), when);
        }
    }

    /** The next one comes while the converter works, and not before there is room for both. */
    @Test
    void theNextIsDownloadedMeanwhileWhereThereIsRoomForTwo() throws IOException {
        for (boolean two : new boolean[] {true, false}) {
            World w = new World(SHORT, ONE);
            w.room = takes(SHORT) + takes(ONE) + TO_SPARE - (two ? 0 : 1);
            boolean[] both = {false};
            w.whileMaking = () -> {
                if (w.started.size() > 1) return;
                for (int i = 0; two && i < 2000 && w.originals().size() < 2; i++) sleep(); // (the download has the time that a converter takes)
                both[0] |= w.originals().size() == 2;
            };
            w.pressed().run();
            w.made("room for two: " + two, SHORT, ONE);
            assertEquals(two, both[0], "room for two: " + two);
            assertEquals(two ? 2 : 1, w.mostOriginals);
        }
    }

    private static void sleep() {
        try {
            Thread.sleep(1);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Whatever ends it: the process, between any two operations on the files and records, and at any piece from Steam. */
    @Test
    void cutShortAnywhereItGoesOnWhereItWas() throws IOException {
        class Killed extends Error {
            private static final long serialVersionUID = 1L;
        }
        int cuts = 0;
        for (int at = 0; ; at++, cuts++) {
            String when = "cut off at " + at;
            World w = new World(SHORT, THREE);
            AtomicInteger operations = new AtomicInteger();
            int last = at;
            Runnable before = () -> {
                if (operations.getAndIncrement() >= last) throw new Killed(); // (and nothing is done after it, on either thread)
            };
            Folders.before = before;
            w.before = before;
            w.files.before = before;
            DEPOT.fault = (chunk, whole) -> {
                before.run();
                return whole;
            };
            boolean cut = false;
            try {
                w.pressed().run();
            } catch (Killed e) {
                cut = true;
            } catch (IOException e) { // (the end of one of the threads that get the pieces)
                if (!(e.getCause() instanceof Killed)) throw e;
                cut = true;
            }
            Folders.before = () -> {};
            w.before = () -> {};
            w.files.before = () -> {};
            DEPOT.fault = (chunk, whole) -> whole;
            w.alive = false;
            if (!cut) break;
            Cutscenes there = Cutscenes.look(w.game);
            for (Original file : List.of(SHORT, THREE)) {
                byte[] now = Files.readAllBytes(file.in(w.game));
                if (now.length > 4096) assertArrayEquals(DEPOT.contents.get(file.name()), now, when + ": half an original has its name");
            }
            List<String> noted = SmallerCutscenes.of(THREE).stream().filter(there.smaller()::has).map(Cutscene::name).collect(Collectors.toList());
            // (one that has its original or is made isn't downloaded again)
            List<Original> done = new ArrayList<>(List.of(SHORT, THREE));
            done.removeIf(file -> there.there().get(file) == State.STAND_IN);
            w.started.clear();
            DEPOT.fetched.clear();
            boolean asked = GameDownload.last(w.files).get().cutscenes().equals(SMALLER);
            if (!asked) {
                assertFalse(CutsceneConversion.goesOn(w, w.files), when);
                continue;
            }
            if (CutsceneConversion.goesOn(w, w.files)) w.run(); // (what the App does when it is opened)
            w.made(when, SHORT, THREE);
            for (Original file : done) assertEquals(0, w.fetched(file), when + ": " + file.name() + " was downloaded again");
            for (String name : noted) assertFalse(w.started.contains(name), when + ": " + name + " was made again");
            assertEquals(List.of(), CutsceneConversion.givenUp(w), when);
        }
        assertTrue(cuts > 50, cuts + " cuts");
    }

    /** What is there of a part is used: only what is missing comes. */
    @Test
    void aPartThatIsThereIsGoneOnWithFirst() throws IOException {
        World w = new World(SHORT, THREE).pressed();
        byte[] whole = DEPOT.contents.get(SHORT.name());
        Files.write(w.part(SHORT).toPath(), Arrays.copyOf(whole, FakeDepot.CHUNK));
        w.run();
        assertEquals("z020_us.win32.mp4", w.started.get(0)); // (though z010 is before it in the story)
        assertEquals(1, w.fetched(SHORT));
        w.made("at the end", SHORT, THREE);
    }

    /** A repair of the game in between, and the choice over a download of the originals that was paused: the part stays. */
    @Test
    void aRepairLeavesThePartOfOneThatIsToCome() throws IOException {
        World w = new World(THREE).pressed();
        Files.write(w.part(THREE).toPath(), Arrays.copyOf(DEPOT.contents.get(THREE.name()), FakeDepot.CHUNK));
        GameDownload.begin(w.files, SMALLER);
        w.files.run(w.steam, w.account, (stage, done, total) -> {});
        assertEquals(FakeDepot.CHUNK, w.part(THREE).length());
        assertEquals(0, w.fetched(THREE));
        w.run();
        assertEquals(1, w.fetched(THREE));
        w.made("at the end", THREE);
    }

    // ---- what is there already

    @Test
    void originalsThatAreThereAreUsedAndOnlyTheRestIsDownloaded() throws IOException {
        World w = new World(SHORT, THREE, ONE, FIVE);
        for (Original file : List.of(SHORT, THREE, ONE)) Files.write(file.in(w.game), DEPOT.contents.get(file.name()));
        w.whileMaking = () -> {
            if (w.originals().contains(FIVE)) assertTrue(w.originals().size() <= 2, "downloaded beside " + w.originals());
        };
        w.pressed().run();
        w.made("at the end", SHORT, THREE, ONE, FIVE);
        assertEquals(Set.of(2), Set.of(DEPOT.fetched.size()));
        assertEquals(2, w.fetched(FIVE));
        assertEquals(3, w.mostOriginals); // (those that were there)
    }

    /** "Make smaller" over originals, or cutscenes that a PC is to send: what isn't there isn't fetched. And nothing after an update. */
    @Test
    void withoutThatPressNothingIsDownloaded() throws IOException {
        World w = new World(SHORT, ONE);
        Files.write(SHORT.in(w.game), DEPOT.contents.get(SHORT.name()));
        for (String before : List.of("", "cutscenes=yes\nstate=DONE\n", "cutscenes=no\nstate=DONE\n")) {
            w.files.record = before;
            assertFalse(CutsceneConversion.goesOn(w, w.files));
            w.run();
        }
        assertEquals(State.ORIGINAL, w.state(SHORT));
        assertTrue(CutsceneConversion.begin(w, w.files, SMALLER, false));
        w.run();
        assertEquals(State.SMALLER, w.state(SHORT));
        assertEquals(State.STAND_IN, w.state(ONE));
        assertEquals(List.of(), DEPOT.fetched);
        assertEquals(0, w.steam.opened);
    }

    @Test
    void withoutABuildNothingIsDownloaded() throws IOException {
        World w = new World(SHORT).pressed();
        w.cant = "A new Build is needed.";
        assertEquals("A new Build is needed.", assertThrows(GameFilesException.class, w::run).getMessage());
        assertEquals(0, w.steam.opened);
    }

    // ---- the space

    @Test
    void withoutRoomForOneNothingIsDownloaded() throws IOException {
        World w = new World(SHORT).pressed();
        w.room = takes(SHORT) + TO_SPARE - 1; // (333 MB)
        String said = assertThrows(GameFilesException.class, w::run).getMessage();
        assertEquals("The next original and what is made of it need 0.4 GB free in the game's place, and there are 0.3 GB. Make some room and try again.", said);
        assertEquals(List.of(), DEPOT.fetched);
        w.room++;
        w.run();
        w.made("with room", SHORT);
    }

    /** z010 comes first in the story and is too large; the others are done, and then it says so. */
    @Test
    void whatFitsIsDoneBeforeItSaysThatTheRestDoesNot() throws IOException {
        World w = new World(SHORT, THREE, ONE).pressed();
        w.room = most(SHORT) + takes(ONE) + TO_SPARE; // (z010 alone is larger than that)
        assertThrows(GameFilesException.class, w::run);
        w.made("what fits", SHORT, ONE);
        assertEquals(State.STAND_IN, w.state(THREE));
        assertEquals(0, w.fetched(THREE));
    }

    /** One that failed keeps its original, which takes the room of the others. */
    @Test
    void anOriginalThatStaysIsCountedInTheRoom() throws IOException {
        World w = new World(THREE, FIVE).pressed();
        w.does.put("z010_us.win32.mp4", List.of(Does.SAYS_WHY, Does.SAYS_WHY));
        w.room = THREE.bytes() + takes(FIVE) + TO_SPARE - 1;
        assertThrows(GameFilesException.class, w::run);
        assertEquals(0, w.fetched(FIVE));
        w.room++;
        w.run();
        assertEquals(List.of("z010_us.win32.mp4"), CutsceneConversion.givenUp(w));
        assertEquals(State.ORIGINAL, w.state(THREE));
        assertEquals(State.SMALLER, w.state(FIVE));
        assertTrue(w.leastFree > 0);
        assertEquals(2, w.fetched(THREE)); // (once)
    }

    // ---- the connection

    @Test
    void aMeteredConnectionIsAskedAboutOnceWithAllThatIsToCome() throws IOException {
        World w = new World(SHORT, THREE, ONE).pressed();
        w.metered = true;
        List<Long> asked = Collections.synchronizedList(new ArrayList<>());
        w.whileDownloadWaits = () -> {
            w.question.open().ifPresent(left -> {
                asked.add(left);
                if (asked.size() < 5) return;
                try {
                    w.question.yes();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        };
        int[] files = {0};
        w.whileMaking = () -> {
            if (Cutscenes.look(w.game).count(Language.ENGLISH).missing() > 0 && files[0]++ == 0) w.stopped = true; // (and closed in the middle)
        };
        assertThrows(StoppedException.class, w::run);
        w.stopped = false;
        w.run();
        w.made("at the end", SHORT, THREE, ONE);
        // (604,546,856 of z010 are 1,049,576 in this Steam, and the other two as they really are: 45,844,572 and 149,432,204)
        assertEquals(Set.of(1_049_592L + 45_844_572 + 149_432_204), Set.copyOf(asked));
        assertEquals(5, asked.size());
        assertTrue(w.said(MeteredQuestion.WAITS));
        assertEquals("done\nfrom steam\n", w.record); // (the yes was for these)
    }

    /** The question comes in the middle, and what is there is made meanwhile. A no keeps what is done, and holds until the Player goes on. */
    @Test
    void aNoInTheMiddlePausesIt() throws IOException {
        World w = new World(SHORT, ONE).pressed();
        w.whileMaking = () -> w.metered = true;
        w.room = most(SHORT) + takes(ONE) + TO_SPARE; // (for one at a time)
        w.whileDownloadWaits = () -> {
            if (!w.question.open().isPresent()) return;
            assertEquals(State.SMALLER, w.state(SHORT));
            w.question.no();
        };
        assertThrows(StoppedException.class, w::run);
        assertTrue(w.question.declined());
        CutsceneConversion.decline(w, w.files);
        assertTrue(CutsceneConversion.paused(w));
        assertFalse(CutsceneConversion.goesOn(w, w.files));
        assertEquals(SMALLER, GameDownload.last(w.files).get().cutscenes());
        CutsceneConversion.pause(w, false);
        w.metered = false;
        w.run();
        w.made("gone on with", SHORT, ONE);
    }

    @Test
    void aNoBeforeAnythingIsDoneTakesTheChoiceBack() throws IOException {
        for (String before : List.of("cutscenes=no\nstate=DONE\n", "")) {
            World w = new World(SHORT);
            w.files.record = before;
            Set<String> there = w.sizes();
            w.pressed();
            w.metered = true;
            w.whileDownloadWaits = () -> w.question.no();
            assertThrows(StoppedException.class, w::run);
            CutsceneConversion.decline(w, w.files);
            assertEquals(before, w.files.record);
            assertEquals("", w.record);
            assertEquals(there, w.sizes());
            assertEquals(List.of(), DEPOT.fetched);
        }
    }

    /** Steam can't be reached for a while: what is there is made, and the download goes on by itself. */
    @Test
    void aLostConnectionIsWaitedForAndWhatIsThereIsMadeMeanwhile() throws IOException {
        World w = new World(SHORT, THREE).pressed();
        AtomicInteger waited = new AtomicInteger();
        DEPOT.fault = (chunk, whole) -> {
            if (DEPOT.in(SHORT.name(), chunk) && !(w.state(THREE) == State.SMALLER)) throw new SteamException(Kind.NO_CONNECTION, "off");
            return whole;
        };
        w.whileDownloadWaits = waited::incrementAndGet;
        w.whileMaking = () -> {
            for (int i = 0; i < 2000 && waited.get() == 0; i++) sleep();
        };
        w.run();
        w.made("at the end", SHORT, THREE);
        assertTrue(waited.get() > 0);
        assertEquals("done\nfrom steam\n", w.record);
    }

    @Test
    void afterALongTimeWithoutAConnectionItSaysSo() throws IOException {
        World w = new World(SHORT, THREE);
        Files.write(THREE.in(w.game), DEPOT.contents.get(THREE.name()));
        w.pressed();
        w.steam.connectFails = Kind.NO_CONNECTION;
        SteamException e = assertThrows(SteamException.class, w::run);
        assertEquals(Kind.NO_CONNECTION, e.kind());
        assertEquals(State.SMALLER, w.state(THREE)); // (what was there was made all the same)
        assertTrue(w.said("Steam can't be reached now."));
        assertTrue(CutsceneConversion.goesOn(w, w.files));
        w.steam.connectFails = null;
        w.run();
        w.made("with a connection", SHORT, THREE);
    }

    @Test
    void whoIsNotSignedInAnyMoreIsToldAndItGoesOnAfterTheSignIn() throws IOException {
        World w = new World(SHORT, THREE);
        Files.write(THREE.in(w.game), DEPOT.contents.get(THREE.name()));
        w.pressed();
        w.steam.logOnFails = Kind.SIGNED_OUT;
        w.whileMaking = () -> {
            for (int i = 0; i < 2000 && w.account.signedIn(); i++) sleep();
        };
        SteamException e = assertThrows(SteamException.class, w::run);
        assertEquals(Kind.SIGNED_OUT, e.kind());
        assertEquals("Steam ended this sign-in. Sign in again.", GameDownload.problem(e));
        assertTrue(w.said("Steam ended this sign-in.")); // (while the other was still being made)
        assertEquals(State.SMALLER, w.state(THREE));
        assertFalse(w.account.signedIn());
        w.steam.logOnFails = null;
        w.accountText = "account=cid\ntoken=another\n";
        assertTrue(CutsceneConversion.goesOn(w, w.files));
        w.run();
        w.made("signed in again", SHORT, THREE);
    }

    // ---- a game, a move, a pause

    /** Play in the middle of a download, with pieces on their way: none of them is written, and nothing is converted. */
    @Test
    void nothingChangesWhileTheGameRuns() throws IOException {
        for (int at = 0; at < 6; at++) {
            World w = new World(SHORT, THREE).pressed();
            int playAt = at;
            AtomicInteger chunks = new AtomicInteger();
            List<Set<String>> sizes = Collections.synchronizedList(new ArrayList<>());
            DEPOT.fault = (chunk, whole) -> {
                if (chunks.getAndIncrement() == playAt) {
                    synchronized (w) { // (Play waits for a change that is being made)
                        w.busy = "the game is running";
                    }
                    sizes.add(w.sizes());
                }
                return whole;
            };
            int[] waited = {0};
            w.whilePaused = () -> {
                if (w.busy == null) return;
                assertFalse(w.alive, "the converter runs beside the game");
                sleep();
                sizes.add(w.sizes());
                if (++waited[0] == 5) w.busy = null;
            };
            w.run();
            if (playAt < 4) assertEquals(5, waited[0]);
            assertTrue(Set.copyOf(sizes).size() <= 1, "something changed under the game: " + sizes);
            w.made("play at piece " + at, SHORT, THREE);
            assertEquals(List.of(), CutsceneConversion.givenUp(w));
        }
    }

    /** Between two pieces the game got another place: nothing goes to the old one, and what is there of the original is used in the new one. */
    @Test
    void aMoveInTheMiddleGoesOnInTheNewPlace() throws IOException {
        World w = new World(SHORT);
        Path[] place = {w.game};
        CutsceneConversion.Device moved = new CutsceneConversionTest.Late(w) {
            @Override
            public Path game() {
                return place[0];
            }
        };
        Path to = w.game.resolveSibling("moved");
        AtomicInteger chunks = new AtomicInteger();
        DEPOT.fault = (chunk, whole) -> {
            if (chunks.getAndIncrement() != 1) return whole;
            for (int i = 0; i < 2000 && w.part(SHORT).length() == 0; i++) sleep(); // (the other piece is there)
            synchronized (w) {
                Path from = w.game;
                try {
                    Folders.delete(to);
                    Files.createDirectory(to);
                    for (Path p : Folders.walk(from)) {
                        if (Files.isDirectory(p)) Files.createDirectories(to.resolve(from.relativize(p).toString()));
                        else Files.copy(p, to.resolve(from.relativize(p).toString()));
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                place[0] = to;
            }
            return whole;
        };
        w.pressed();
        w.question = new MeteredQuestion(() -> false, CutsceneConversion.meteredYes(w));
        Set<String> old = w.sizes();
        CutsceneConversion.Converter converter = new CutsceneConversion.Converter() {
            @Override
            public String whyNot() {
                return "enough was seen"; // (the stand-in for the converter knows the first place alone)
            }

            @Override
            public CutsceneConversion.Session start(Path game, Path original, long place, Path target, SmallerLevel level) {
                throw new AssertionError("not reached");
            }
        };
        int[] looks = {0};
        CutsceneConversion.Converter untilItIsThere = new CutsceneConversion.Converter() {
            @Override
            public String whyNot() {
                looks[0]++;
                return SHORT.in(to).toFile().length() > 4096 ? converter.whyNot() : null;
            }

            @Override
            public CutsceneConversion.Session start(Path game, Path original, long place, Path target, SmallerLevel level) throws IOException {
                return converter.start(game, original, place, target, level);
            }
        };
        assertEquals("enough was seen", assertThrows(GameFilesException.class,
                () -> new CutsceneConversion(moved, untilItIsThere, w.steam, w.account, w.shown::add).run()).getMessage());
        assertArrayEquals(DEPOT.contents.get(SHORT.name()), Files.readAllBytes(SHORT.in(to)));
        assertEquals(4096, Files.size(SHORT.in(w.game)));
        assertTrue(old.size() <= w.sizes().size());
        assertEquals(3, DEPOT.fetched.size()); // (the piece that was on its way once more)
    }

    @Test
    void aPauseKeepsWhatWasDownloaded() throws IOException {
        World w = new World(THREE).pressed();
        DEPOT.fault = (chunk, whole) -> {
            if (chunk.offset() == 0) return whole;
            for (int i = 0; i < 2000 && w.part(THREE).length() == 0; i++) sleep();
            w.stopped = true;
            throw new SteamException(Kind.NO_CONNECTION, "off");
        };
        assertThrows(StoppedException.class, w::run);
        CutsceneConversion.pause(w, true);
        assertTrue(CutsceneConversion.downloads(w));
        DEPOT.fault = (chunk, whole) -> whole;
        w.stopped = false;
        CutsceneConversion.pause(w, false);
        w.run();
        assertEquals(2, w.fetched(THREE));
        w.made("gone on with", THREE);
    }

    // ---- failures

    @Test
    void oneThatCanNotBeMadeKeepsItsOriginalAndTheOthersGoOn() throws IOException {
        World w = new World(SHORT, THREE, ONE).pressed();
        w.does.put("z010_us.win32_118867312.mp4", List.of(Does.MAKES_TOO_FEW, Does.MAKES_TOO_FEW));
        w.run();
        assertEquals(List.of("z010_us.win32_118867312.mp4"), CutsceneConversion.givenUp(w));
        assertArrayEquals(DEPOT.contents.get(THREE.name()), Files.readAllBytes(THREE.in(w.game)));
        w.made("the others", SHORT, ONE);
        assertEquals(6, DEPOT.fetched.size());
        // (tried again it isn't downloaded again)
        CutsceneConversion.again(w);
        w.run();
        w.made("tried again", THREE);
        assertEquals(6, DEPOT.fetched.size());
    }

    @Test
    void anOriginalThatSteamDoesNotHaveIsSaid() throws IOException {
        World w = new World(ONE).pressed();
        w.steam.depot = new FakeDepot();
        assertEquals("Steam's list of the game's files doesn't have z022_us.win32.wmp.", assertThrows(GameFilesException.class, w::run).getMessage());
    }

    /** Over a download that isn't over: that has the choice, and this begins once it is done. */
    @Test
    void overAnUnfinishedDownloadItBeginsAfterIt() throws IOException {
        World w = new World(SHORT);
        w.files.record = "cutscenes=english\nstate=PAUSED\ncutscenes alone=yes\n";
        assertFalse(CutsceneConversion.begin(w, w.files, SMALLER, true));
        assertEquals("", w.record);
        CutsceneConversion.beginAfterDownload(w, true);
        GameDownload.change(w.files, SMALLER, Set.of(), null);
        w.files.run(w.steam, w.account, (stage, done, total) -> {});
        assertEquals(0, w.steam.opened); // (there was nothing left that takes Steam)
        assertTrue(CutsceneConversion.goesOn(w, w.files));
        w.run();
        w.made("after it", SHORT);
        assertNull(w.question.open().isPresent() ? "asks" : null);
    }
}
