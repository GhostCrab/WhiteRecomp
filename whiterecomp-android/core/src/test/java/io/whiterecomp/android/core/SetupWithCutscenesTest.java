// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: setup with each choice of cutscenes, from the Download step's press to the last cutscene (GameDownload, SetupFlow, CutsceneConversion),
// over real files and a Steam of the test's own. ("the game is downloaded with stand-ins and Built first", "one question about a metered connection,
// with the whole amount", "nothing half begun is taken for done", "never more originals than allowed")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.SetupFlow.Step;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@ParameterizedClass(name = "{0}")
@EnumSource(Language.class)
@Timeout(120)
class SetupWithCutscenesTest extends InEachLanguage {
    private final CutsceneChoice ORIGINAL = CutsceneChoice.original(language), SMALLER = CutsceneChoice.NONE.made(language, SmallerLevel.GOOD);
    private final FakeDepot DEPOT = FakeDepot.withAll(language);
    private final long ORIGINALS = DEPOT.files().stream().filter(Cutscenes::is).filter(f -> Cutscenes.language(f) == language).mapToLong(f -> f.size()).sum();

    @TempDir Path temp;

    SetupWithCutscenesTest(Language language) {
        super(language);
    }

    @BeforeEach
    void aSteamThatNothingWasFetchedFrom() {
        DEPOT.fetched.clear();
    }

    @AfterEach
    void unhook() {
        Folders.before = () -> {};
    }

    /** A new Player's device: the game's folder is chosen and empty, and they are signed in. */
    private final class World extends CutsceneConversionTest.World {
        boolean library;
        boolean shadersDue = true;

        World() throws IOException {
            super(temp, SetupWithCutscenesTest.this.language);
            Folders.delete(game);
            Files.createDirectory(game);
            steam.depot = DEPOT;
            files.record = "";
            files.conversion = this;
        }

        /** The press in setup's Download step, as DownloadPane does it. */
        World press(CutsceneChoice choice) throws IOException {
            CutscenesPage.Change change = CutscenesPage.inSetup(Cutscenes.look(game), choice, language).goingOn();
            CutsceneConversion.beginInSetup(this, choice, true);
            if (change.delete().isEmpty() && !GameDownload.unfinished(files).isPresent()) GameDownload.begin(files, choice);
            else GameDownload.change(files, choice, change.delete(), null);
            CutsceneConversion.forgetUnwanted(this, files);
            return this;
        }

        void download() throws IOException {
            files.run(steam, account, (stage, done, total) -> {});
        }

        SetupFlow.Results results() {
            return new SetupFlow.Results(true, GameFiles.look(files.storage()), true, library, library, shadersDue, SetupFlow.Download.NONE, false);
        }

        /** Whether the App goes on into the cutscenes by itself now (ConversionService.continueUnfinished). */
        boolean goesOnIntoThem() {
            return CutsceneConversion.goesOn(this, files) && SetupFlow.cutscenesBegin(results(), false);
        }

        Cutscenes.Count count() {
            return Cutscenes.look(game).count(language);
        }

        String line() {
            CutscenesLine.Work nothing = new CutscenesLine.Work(false, null, "");
            return CutscenesLine.of(Cutscenes.look(game), files, this, nothing, nothing, language).map(CutscenesLine::text).orElse("");
        }
    }

    private int fetchedOfCutscenes() {
        return (int) DEPOT.files().stream().filter(Cutscenes::is).flatMap(f -> f.chunks().stream().skip(1)).filter(c -> DEPOT.fetched.contains(c.sha1())).count();
    }

    // ---- each choice

    @Test
    void withSmallerTheGameIsWholeAndPlayableBeforeTheFirstCutsceneComes() throws IOException {
        World w = new World().press(SMALLER);
        assertEquals(Step.DOWNLOAD, SetupFlow.now(w.results()));
        assertFalse(w.goesOnIntoThem());
        w.download();
        assertEquals(0, fetchedOfCutscenes()); // (a stand-in is a file's first piece)
        for (Cutscenes.Original file : Cutscenes.ALL) {
            if (file.language() == language.other() && !file.number().equals("000")) continue; // (this Steam has one of those)
            assertEquals(4096, Files.size(file.in(w.game)), file.name());
            assertTrue(Files.exists(w.game.resolve(file.name() + ".heads")), "no index of " + file.name());
        }
        assertEquals(Step.PREPARE, SetupFlow.now(w.results()));
        assertFalse(w.goesOnIntoThem());
        w.library = true;
        assertEquals(Step.SHADERS, SetupFlow.now(w.results()));
        assertFalse(w.goesOnIntoThem());
        assertEquals("0 of 106 are ready. The others come once the shaders are prepared.", w.line());
        w.shadersDue = false; // (prepared, or skipped)
        assertEquals(Step.DONE, SetupFlow.now(w.results())); // (Home says Play)
        assertTrue(w.goesOnIntoThem());
        w.run();
        assertEquals(new Cutscenes.Count(106, 0, 0), w.count());
        assertEquals(in("done\nfrom steam\n"), w.record);
        assertEquals("", w.line());
        assertFalse(w.goesOnIntoThem());
    }

    /** Once they have begun, a driver whose shaders aren't prepared doesn't hold them up. */
    @Test
    void onceBegunNoShadersHoldThemUp() throws IOException {
        World w = new World().press(SMALLER);
        w.download();
        w.library = true;
        w.shadersDue = false;
        w.whileMaking = () -> w.stopped = true;
        assertThrows(StoppedException.class, w::run);
        w.stopped = false;
        w.shadersDue = true;
        assertFalse(CutsceneConversion.afterShaders(w));
        assertTrue(CutsceneConversion.goesOn(w, w.files));
    }

    @Test
    void withNoneOrOriginalsSetupEndsWithTheShaders() throws IOException {
        for (CutsceneChoice choice : List.of(CutsceneChoice.NONE, ORIGINAL)) {
            World w = new World().press(choice);
            w.download();
            w.library = true;
            w.shadersDue = false;
            assertEquals(Step.DONE, SetupFlow.now(w.results()));
            assertFalse(w.goesOnIntoThem());
            assertEquals("", w.record);
            assertEquals(choice.none() ? new Cutscenes.Count(0, 0, 106) : new Cutscenes.Count(0, 106, 0), w.count());
            assertEquals("", w.line());
        }
    }

    /** Setup goes on, and Home says Play, while the originals still come; what stops them holds up neither. */
    @Test
    void withOriginalsTheGameIsSetUpAndPlayableWhileTheyCome() throws IOException {
        World w = new World().press(ORIGINAL);
        List<Step> steps = new ArrayList<>();
        DEPOT.fault = (chunk, bytes) -> {
            if (chunk.offset() > 0 && GameFiles.look(w.files.storage()).state() == GameFiles.State.THERE) w.files.stopped = true;
            return bytes;
        };
        try {
            assertThrows(StoppedException.class, w::download);
        } finally {
            DEPOT.fault = (chunk, bytes) -> bytes;
            w.files.stopped = false;
        }
        GameDownload.pause(w.files, true);
        assertTrue(GameDownload.onlyCutscenesLeft(w.files));
        assertTrue(w.count().missing() > 0);
        steps.add(SetupFlow.now(w.results()));
        w.library = true;
        steps.add(SetupFlow.now(w.results()));
        w.shadersDue = false;
        steps.add(SetupFlow.now(w.results()));
        assertEquals(List.of(Step.PREPARE, Step.SHADERS, Step.DONE), steps);
        GameLibrary.PrivateFolder library = new GameLibrary.PrivateFolder() {
            @Override
            public String absolutePath(String relativePath) {
                return relativePath;
            }

            @Override
            public long fileSize(String relativePath) {
                return 1;
            }
        };
        Home home = Home.look(w.files.storage(), library, Optional.empty(), null, false, LastGame.NOTHING);
        assertEquals(Home.Action.PLAY, home.next());
        assertTrue(w.line().endsWith("The download of the others is paused."), w.line());
        GameDownload.pause(w.files, false);
        w.download();
        assertEquals(0, w.count().missing());
    }

    // ---- another choice before the download is over

    @Test
    void theMindCanBeChangedWhileTheDownloadIsPaused() throws IOException {
        World w = new World().press(SMALLER);
        w.press(CutsceneChoice.NONE);
        assertEquals("", w.record);
        w.download();
        w.library = true;
        w.shadersDue = false;
        assertFalse(w.goesOnIntoThem());
        World to = new World().press(ORIGINAL);
        to.press(SMALLER);
        to.download();
        assertEquals(new Cutscenes.Count(0, 0, 106), to.count());
        assertTrue(CutsceneConversion.downloads(to));
    }

    // ---- cut short

    /** The process ended between any two writes of the press: it is as if it hadn't been, or the whole of it goes on. */
    @Test
    void aPressThatIsCutShortIsNotTakenForDone() throws IOException {
        class Killed extends Error {
            private static final long serialVersionUID = 1L;
        }
        CutsceneChoice[] all = {null, CutsceneChoice.NONE, ORIGINAL, CutsceneChoice.NONE.made(language, SmallerLevel.SMALLEST)};
        for (CutsceneChoice before : language == Language.ENGLISH ? all : new CutsceneChoice[] {ORIGINAL}) { // (each takes a second)
            int cuts = 0;
            for (int at = 0; ; at++, cuts++) {
                World w = new World();
                if (before != null) w.press(before);
                Optional<GameDownload> was = GameDownload.last(w.files);
                int[] left = {at};
                Runnable kill = () -> {
                    if (left[0]-- == 0) throw new Killed();
                };
                w.before = kill;
                w.files.before = kill;
                boolean cut = false;
                try {
                    w.press(SMALLER);
                } catch (Killed e) {
                    cut = true;
                }
                w.before = () -> {};
                w.files.before = () -> {};
                Optional<GameDownload> now = GameDownload.last(w.files);
                assertTrue(now.equals(was) || now.get().cutscenes().equals(SMALLER), "cut off at " + at + ": " + w.files.record);
                boolean smaller = now.isPresent() && now.get().cutscenes().makesSmaller();
                if (smaller) assertTrue(CutsceneConversion.downloads(w) && CutsceneConversion.goesOn(w, w.files), "cut off at " + at + ": they would never come");
                if (!cut) break;
            }
            assertTrue(cuts >= 2, cuts + " cuts");
        }
    }

    // ---- a metered connection

    @Test
    void aMeteredConnectionIsAskedAboutOnceForTheGameAndItsCutscenes() throws IOException {
        World w = new World().press(SMALLER);
        w.files.metered = true;
        w.metered = true;
        List<Long> asked = new ArrayList<>();
        w.files.whileWaiting = () -> w.files.question.open().ifPresent(left -> {
            asked.add(left);
            try {
                w.files.question.yes();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        w.whileDownloadWaits = () -> assertFalse(w.question.open().isPresent(), "asked again");
        w.download();
        long game = DEPOT.files().stream().filter(f -> !Cutscenes.is(f)).mapToLong(f -> f.size()).sum() + 19 * 4096; // (and a stand-in for each cutscene of this Steam)
        // (the core knows how large the originals really are, and this Steam's are small)
        assertEquals(List.of(game + Cutscenes.bytes(language)), asked);
        assertTrue(ORIGINALS < Cutscenes.bytes(language));
        w.run();
        assertEquals(106, w.count().smaller());
    }

    /** The yes was to a game without cutscenes. */
    @Test
    void aYesToLessIsAskedAboutAgain() throws IOException {
        World w = new World().press(CutsceneChoice.NONE);
        CutsceneConversion.meteredYes(w, w.files).keepYes();
        assertEquals("", w.record);
        w.press(SMALLER);
        assertFalse(CutsceneConversion.meteredYes(w, w.files).yes());
        CutsceneConversion.meteredYes(w, w.files).keepYes();
        w.press(CutsceneChoice.NONE.made(language, SmallerLevel.SMALLEST)); // (as much to download)
        assertTrue(CutsceneConversion.meteredYes(w, w.files).yes());
        assertTrue(CutsceneConversion.meteredYes(w).yes());
    }

    @Test
    void aNoToItTakesAllOfItBack() throws IOException {
        World w = new World().press(SMALLER);
        w.files.metered = true;
        w.files.whileWaiting = () -> w.files.question.no();
        assertThrows(StoppedException.class, w::download);
        GameDownload.decline(w.files);
        CutsceneConversion.forgetUnwanted(w, w.files);
        assertEquals("", w.files.record);
        assertEquals("", w.record);
        assertEquals(Set.of(), Set.copyOf(DEPOT.fetched));
    }

    /** Nothing is counted for cutscenes that nobody asked Steam for: a repair over smaller ones that are done, or that a PC sends. */
    @Test
    void onlyWhatIsToComeIsCounted() throws IOException {
        World w = new World().press(SMALLER);
        assertEquals(Cutscenes.bytes(language), CutsceneConversion.toCome(w, w.files, w.game));
        w.record = "";
        assertEquals(0, CutsceneConversion.toCome(w, w.files, w.game));
        w.record = in("done\nfrom steam\n");
        assertEquals(0, CutsceneConversion.toCome(w, w.files, w.game));
        w.press(ORIGINAL);
        assertEquals(0, CutsceneConversion.toCome(w, w.files, w.game));
    }
}
