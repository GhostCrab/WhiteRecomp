// SPDX-License-Identifier: GPL-3.0-or-later
// What CutsceneWayBackTest and CutsceneRepairTest share, two classes so that they run side by side: a device on which every English cutscene is
// smaller, over real files, a Steam of the test's own and a stand-in for the converter.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.CutscenesPage.Change;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(240)
abstract class CutsceneWayBackRig {
    static final CutsceneChoice ENGLISH = CutsceneChoice.original(Language.ENGLISH), JAPANESE = CutsceneChoice.original(Language.JAPANESE);
    static final CutsceneChoice GOOD = CutsceneChoice.NONE.made(Language.ENGLISH, SmallerLevel.GOOD), SMALLEST = CutsceneChoice.NONE.made(Language.ENGLISH, SmallerLevel.SMALLEST);
    /** One cutscene, and three. They and z000 are all the English originals that this Steam has. */
    static final Original FIRST = english("000"), SHORT = english("020"), THREE = english("010");
    static final List<Original> FILES = List.of(FIRST, SHORT, THREE);
    static final FakeDepot DEPOT = new FakeDepot().with(SHORT, THREE).withJapanese();

    @TempDir Path temp;

    static Original english(String number) {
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
    class World extends CutsceneConversionTest.World {
        World() throws IOException {
            super(temp, Language.ENGLISH);
            steam.depot = DEPOT;
            files.conversion = this;
            files.record = "cutscenes=smaller:good\nstate=DONE\n";
            record = "done\nfrom steam\n";
            Path nine = Files.write(game.resolve("nine"), new byte[9]);
            String sum = "3e7077fd2f66d689e0cee6a7cf5b37bf2dca7c979af356d0a31cbc5c85605c7d"; // (sha256sum of nine zeros)
            StringBuilder noted = new StringBuilder();
            MadeUpCutscenes.indexes(game);
            for (Original file : Cutscenes.ALL) {
                if (file.language() != Language.ENGLISH) continue;
                for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                    if (FILES.contains(file)) {
                        Path mp4 = Files.write(cutscene.made(game, SmallerLevel.GOOD), mp4(cutscene.scene().frames(), SmallerLevel.GOOD));
                        SmallerCutscenes.put(game, cutscene, mp4, SmallerCutscenes.check(cutscene, mp4, "good", n -> {}));
                    } else {
                        Files.createLink(cutscene.in(game), nine); // (quicker than a copy, and nothing writes into them)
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
                CutsceneConversion.beginAfterDownload(this, files, change.choice(), page.fromSteam(change));
                GameDownload.change(files, change.choice(), change.delete(), change.thenAsk());
            } else {
                assertTrue(CutsceneConversion.begin(this, files, change.choice(), page.fromSteam(change), change.thenAsk()));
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

    interface Act {
        void on(World w) throws IOException;
    }

    /** What has to be true. */
    interface Check {
        void of(World w, String when) throws IOException;
    }

    /**
     * The act ended at each of these moments (Cuts); the App is opened again after each.
     *
     * @param meanwhile at the moment it was ended
     * @param end at last
     */
    void cuts(List<String> moments, Act prepared, Act act, Check meanwhile, Check end) throws Exception {
        for (String moment : moments) {
            String when = "ended before " + moment;
            World w = new World();
            prepared.on(w);
            CutsceneChoice before = w.choice();
            DEPOT.fetched.clear();
            w.started.clear();
            Cuts.before(moment, DEPOT, hook -> w.before = w.files.before = hook, () -> {
                act.on(w);
                w.goOn();
            });
            w.alive = false;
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

    static final Act NOTHING = w -> {};

    // ---- how it has to be at the end

    static void originalsAlone(World w, String when) throws IOException {
        for (Original file : FILES) {
            assertArrayEquals(DEPOT.contents.get(file.name()), Files.readAllBytes(file.in(w.game)), when + ": " + file.name());
            for (Cutscene cutscene : SmallerCutscenes.of(file)) assertFalse(Files.exists(cutscene.in(w.game)), when + ": " + cutscene.label() + " is there still");
        }
        assertEquals(106 - 5, w.mp4s(), when); // (those whose originals this Steam hasn't stay with their stand-ins)
        assertEquals(106 - 5, w.count().smaller(), when);
        assertEquals(new GameDownload(ENGLISH, GameDownload.State.DONE), GameDownload.last(w.files).get(), when);
        assertFalse(CutsceneConversion.goesOn(w, w.files), when);
    }

    static void allInTheOther(World w, String when) throws IOException {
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
}
