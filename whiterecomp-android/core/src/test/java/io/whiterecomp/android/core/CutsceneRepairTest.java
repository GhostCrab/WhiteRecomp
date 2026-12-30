// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: another choice while smaller cutscenes are made, other voices, and a repair of smaller cutscenes (GameDownload, CutsceneConversion,
// SmallerCutscenes), each story whole and ended at the moments that can cost something. ("Repair fetches no original of a good smaller cutscene",
// "nothing is deleted while the game runs")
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class CutsceneRepairTest extends CutsceneWayBackRig {
    // ---- another choice while the work goes on

    /** Smaller ones are being made from Steam, or made anew, and the Player picks something else in the middle. */
    @Test
    void anotherChoiceInTheMiddleBeginsFromWhatIsThere() throws IOException {
        for (String first : List.of("Smaller: Good", "Smaller: Smallest")) {
            for (String then : first.equals("Smaller: Good") ? List.of("Original", "Smaller: Smallest") : List.of("None", "Smaller: Good")) {
                String when = first + ", then " + then;
                World w = new World();
                if (first.equals("Smaller: Good")) { // (from none)
                    for (Original file : FILES) SmallerCutscenes.delete(w.game, file);
                    w.files.record = "cutscenes=no\nstate=DONE\n";
                    w.record = "";
                }
                w.press(first);
                w.whileMaking = () -> w.stopped = w.started.size() == 3; // (amid the second file; ConversionService.instead)
                assertThrows(StoppedException.class, w::run);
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
        w.press(page, page.choices().get(0).change());
        w.goOn();
        assertEquals(JAPANESE.made(Language.ENGLISH, SmallerLevel.GOOD), w.choice());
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

    /** All Japanese ones are smaller too but for z000, which has a cutscene and comes from Steam. */
    private static void japaneseButOne(World w) throws IOException {
        StringBuilder noted = new StringBuilder(Files.readString(w.game.resolve(SmallerCutscenes.RECORD)));
        for (Original file : Cutscenes.ALL) {
            if (file.language() == Language.ENGLISH || file.number().equals("000")) continue;
            for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                Files.write(cutscene.in(w.game), new byte[9]);
                noted.append(cutscene.name()).append(" 9 ").append("0".repeat(64)).append(" found\n");
            }
        }
        Files.writeString(w.game.resolve(SmallerCutscenes.RECORD), noted);
    }

    /** The new voices' come smaller as the old ones' did; those stay and play, and are asked about at the end. */
    @Test
    void theOtherVoicesComeSmallerToo() throws IOException {
        World w = new World();
        japaneseButOne(w);
        CutscenesPage page = w.page(Language.JAPANESE);
        w.press(page, page.gettingThem());
        w.goOn();
        CutsceneChoice both = GOOD.made(Language.JAPANESE, SmallerLevel.GOOD);
        Cutscenes.Count all = new Cutscenes.Count(106, 0, 0);
        assertEquals(both, w.choice());
        assertEquals(all, w.count());
        assertEquals(all, Cutscenes.look(w.game).count(Language.JAPANESE));
        assertEquals(List.of("z000.win32.mp4"), w.started);
        CutscenesPage after = w.page(Language.JAPANESE);
        Change go = after.afterwards(GameDownload.asksAbout(w.files)).orElseThrow();
        assertEquals(Set.of(Language.ENGLISH), go.delete());
        w.press(after, go);
        w.goOn();
        assertEquals(both.without(Language.ENGLISH), w.choice());
        assertEquals(new Cutscenes.Count(0, 0, 106), w.count());
        assertEquals(all, Cutscenes.look(w.game).count(Language.JAPANESE));
    }

    /** A repair has only the language made again that has a damaged one. */
    @Test
    void aRepairAsksSteamForTheDamagedLanguageAlone() throws IOException {
        World w = new World();
        w.files.record = "cutscenes=" + GOOD.made(Language.JAPANESE, SmallerLevel.GOOD).text() + "\nstate=DONE\n";
        w.record = "done\n";
        CutsceneConversion.repair(w, w.files, Language.JAPANESE);
        assertEquals("from steam-japanese\n", w.record);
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
    void aRepairCutShort() throws Exception {
        // (the damaged one gone and still noted; the repair over and not kept; and made again, not in its place)
        cuts(List.of("1 SmallerCutscenes.write < SmallerCutscenes.forget", "1 GameDownload.keep < GameDownload.run", "1 Folders.move < SmallerCutscenes.put"), w -> {
            damageOne(w);
            w.files.checkedCounts = false;
        }, CutsceneRepairTest::repair, (w, when) -> {}, CutsceneRepairTest::repaired);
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
        assertEquals("104 of 106 have come from your PC.", CutscenesPage.awaited(Cutscenes.look(sent.game), Language.ENGLISH).get());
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
