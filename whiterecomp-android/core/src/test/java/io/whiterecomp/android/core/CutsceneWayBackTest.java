// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: from smaller cutscenes to any other choice (GameDownload, CutsceneConversion, SmallerCutscenes) over real files, a
// Steam of the test's own and a stand-in for the converter. Each story runs whole, and again ended at the moments that can cost
// something (Cuts). ("each smaller one goes when its file's original is whole, and plays until then", "nothing half
// made is taken for whole", "nothing is deleted while the game runs")
package io.whiterecomp.android.core;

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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class CutsceneWayBackTest extends CutsceneWayBackRig {
    // ---- to the originals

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
    void theWayToTheOriginalsCutShort() throws Exception {
        // (the original whole and not in its place; there beside its smaller one; and halfway through those of one file)
        cuts(List.of("1 Folders.move.*DepotDownloader.fetch", "1 SmallerCutscenes.deleteIfThere", "4 SmallerCutscenes.deleteIfThere"), NOTHING, w -> w.press("Original"), World::eachPlays, CutsceneWayBackRig::originalsAlone);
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
    void theWayToNoneCutShort() throws Exception {
        // (before it is kept; amid a file; and with a file's gone and still noted)
        cuts(List.of("1 GameDownload.keep < GameDownload.begin", "3 SmallerCutscenes.deleteIfThere", "2 SmallerCutscenes.write < SmallerCutscenes.forget"), NOTHING, w -> w.press("None"), (w, when) -> {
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
    void theOtherQualityCutShort() throws Exception {
        // (noted and not in its place; and all of a file there beside its original. What was made and not noted has a test of its own, below)
        cuts(List.of("2 Folders.move < SmallerCutscenes.put", "1 Folders.move < Cutscenes.putStandIn"), NOTHING, w -> w.press("Smaller: Smallest"), World::eachPlays, CutsceneWayBackRig::allInTheOther);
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
}
