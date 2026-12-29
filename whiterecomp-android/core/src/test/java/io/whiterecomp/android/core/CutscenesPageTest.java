// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what the Launcher says about the cutscenes and offers to do (CutscenesPage), for what is in the game's folder, the choice in the
// download's record and the voices: on the Cutscenes page, in setup's Download step and at the option for the voices.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.CutscenesPage.Change;
import io.whiterecomp.android.core.CutscenesPage.Question;
import io.whiterecomp.android.core.CutscenesPage.Row;
import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CutscenesPageTest {
    private static final CutsceneChoice ENGLISH = CutsceneChoice.original(Language.ENGLISH), JAPANESE = CutsceneChoice.original(Language.JAPANESE);
    private static final Set<Language> BOTH = Set.of(Language.values());

    @TempDir Path game;

    /** A game with the originals of these languages, and stand-ins for the others. */
    private CutscenesPage page(CutsceneChoice wanted, Language spoken, Language... originals) throws IOException {
        return CutscenesPage.of(there(originals), wanted, spoken, BOTH);
    }

    private Cutscenes there(Language... originals) throws IOException {
        MadeUpCutscenes.standIns(game, Language.values());
        MadeUpCutscenes.originals(game, originals);
        return Cutscenes.look(game);
    }

    private static Change change(CutsceneChoice to, Language... delete) {
        return new Change(to, Set.of(delete), null);
    }

    // ---- the choices

    @Test
    void withNoneThereEachSaysWhatItTakes() throws IOException {
        CutscenesPage page = page(CutsceneChoice.NONE, Language.ENGLISH);
        assertEquals(List.of(
                new Row("Original", "The game's own, in English. To download: 21 GB. Space: 21 GB.", false, change(ENGLISH)),
                new Row("None", "The game goes on where a cutscene would be. Nothing to download, and no space taken.", true, null)), page.choices());
        assertEquals(Optional.empty(), page.second());
    }

    @Test
    void originalIsThatOfTheVoices() throws IOException {
        Row original = page(CutsceneChoice.NONE, Language.JAPANESE).choices().get(0);
        assertEquals("The game's own, in Japanese. To download: 21 GB. Space: 21 GB.", original.note());
        assertEquals(change(JAPANESE), original.change());
    }

    @Test
    void theOtherLanguageCanBeAddedAndTakenAway() throws IOException {
        CutscenesPage english = page(ENGLISH, Language.ENGLISH, Language.ENGLISH);
        assertEquals("The game's own, in English. To download: nothing. Space: 21 GB.", english.choices().get(0).note());
        assertNull(english.choices().get(0).change());
        assertEquals(new Row("Japanese cutscenes too", "For when you switch the voices. To download: 21 GB. Space: 21 GB.", false, change(CutsceneChoice.BOTH)), english.second().get());
        CutscenesPage both = page(CutsceneChoice.BOTH, Language.ENGLISH, Language.values());
        assertEquals("The game's own, in English and Japanese. To download: nothing. Space: 42 GB.", both.choices().get(0).note());
        assertEquals(new Row("Japanese cutscenes too", "For when you switch the voices. To download: nothing. Space: 21 GB.", true, change(ENGLISH, Language.JAPANESE)),
                both.second().get());
    }

    @Test
    void noneGivesAllOfItBack() throws IOException {
        Row none = page(CutsceneChoice.BOTH, Language.ENGLISH, Language.values()).choices().get(1);
        assertEquals("The game goes on where a cutscene would be. Gives 42 GB back.", none.note());
        assertEquals(change(CutsceneChoice.NONE, Language.values()), none.change());
    }

    /** What was cut short, or put there by hand. */
    @Test
    void aPartOfALanguageIsCounted() throws IOException {
        there();
        MadeUpCutscenes.original(game.resolve("white_data/movie/z008_us.win32.wmp"));
        CutscenesPage page = CutscenesPage.of(Cutscenes.look(game), CutsceneChoice.NONE, Language.ENGLISH, BOTH);
        assertEquals("The game's own, in English. To download: 18 GB. Space: 21 GB.", page.choices().get(0).note());
        assertTrue(page.choices().get(1).picked());
        assertEquals("The game goes on where a cutscene would be. Gives 2.9 GB back.", page.choices().get(1).note());
        assertEquals(change(CutsceneChoice.NONE, Language.values()), page.choices().get(1).change());
    }

    // ---- a game of which the App has no record

    @Test
    void aGameThatWasPutThereByHandHasWhatIsThere() throws IOException {
        assertEquals(CutsceneChoice.BOTH, CutscenesPage.wantedBy(Optional.empty(), there(Language.values())));
        assertEquals(JAPANESE, CutscenesPage.wantedBy(Optional.empty(), there(Language.JAPANESE)));
        there();
        MadeUpCutscenes.original(game.resolve("white_data/movie/z000_us.win32.wmp"));
        assertEquals(CutsceneChoice.NONE, CutscenesPage.wantedBy(Optional.empty(), Cutscenes.look(game)));
        assertEquals(ENGLISH, CutscenesPage.wantedBy(Optional.of(new GameDownload(ENGLISH, GameDownload.State.DONE)), Cutscenes.look(game)));
    }

    /** "With cutscenes" of the App before this, and a record of none over originals that were put there by hand. */
    @Test
    void whatIsThereWholeCountsAsChosen() throws IOException {
        assertEquals(ENGLISH, page(CutsceneChoice.NONE, Language.ENGLISH, Language.ENGLISH).chosen());
        assertEquals(CutsceneChoice.BOTH, page(CutsceneChoice.BOTH, Language.ENGLISH).chosen());
    }

    // ---- the edition with Japanese voices alone

    @Test
    void anEditionWithOneLanguageOffersThatOne() throws IOException {
        MadeUpCutscenes.originals(game, Language.JAPANESE);
        Path sys = Files.createDirectories(game.resolve("white_data/sys"));
        Files.write(sys.resolve("filelistc.win32.bin"), new byte[9]);
        assertEquals(Set.of(Language.JAPANESE), Language.of(game));
        assertEquals(Language.JAPANESE, Language.spoken(new FakeConfig("XRC_VOICE=english\n"), game));
        CutscenesPage page = CutscenesPage.of(Cutscenes.look(game), CutsceneChoice.BOTH, Language.JAPANESE, Language.of(game));
        assertEquals("The game's own, in Japanese. To download: nothing. Space: 21 GB.", page.choices().get(0).note());
        assertNull(page.choices().get(0).change());
        assertEquals(Optional.empty(), page.second());
        assertEquals(change(CutsceneChoice.NONE, Language.JAPANESE), page.choices().get(1).change());
        assertEquals(Optional.empty(), page.notInTheVoices());
        Files.write(sys.resolve("filelistu.win32.bin"), new byte[9]);
        assertEquals(BOTH, Language.of(game));
        assertEquals(BOTH, Language.of(null));
    }

    // ---- other voices

    @Test
    void switchedVoicesAreToldOfAndFollowed() throws IOException {
        CutscenesPage page = page(ENGLISH, Language.JAPANESE, Language.ENGLISH);
        assertEquals("The Japanese cutscenes aren't on this device. The game goes on where one of them would be.", page.notInTheVoices().get());
        assertEquals("Get the Japanese cutscenes", page.getThem());
        Row original = page.choices().get(0);
        assertEquals("The game's own, in English and Japanese. To download: 21 GB. Space: 42 GB.", original.note());
        assertEquals(new Change(CutsceneChoice.BOTH, Set.of(), Language.ENGLISH), original.change());
        assertEquals(new Row("English cutscenes too", "For when you switch the voices. To download: nothing. Space: 21 GB.", true, change(CutsceneChoice.NONE, Language.ENGLISH)),
                page.second().get());

        CutscenesPage after = page(CutsceneChoice.BOTH, Language.JAPANESE, Language.values());
        assertEquals(Optional.empty(), after.notInTheVoices());
        assertEquals(Optional.of(change(JAPANESE, Language.ENGLISH)), after.afterwards(Optional.of(Language.ENGLISH)));
        assertEquals(Optional.empty(), after.afterwards(Optional.empty()));
    }

    @Test
    void afterwardsNothingIsAskedOnceItMakesNoSense() throws IOException {
        Optional<Language> english = Optional.of(Language.ENGLISH);
        assertEquals(Optional.empty(), page(CutsceneChoice.BOTH, Language.ENGLISH, Language.values()).afterwards(english)); // (switched back)
        assertEquals(Optional.empty(), page(JAPANESE, Language.JAPANESE, Language.JAPANESE).afterwards(english)); // (gone already)
        assertEquals(Optional.empty(), page(CutsceneChoice.BOTH, Language.JAPANESE, Language.ENGLISH).afterwards(english)); // (never came)
    }

    @Test
    void whoWantsNoneIsNotToldThatNoneAreThere() throws IOException {
        assertEquals(Optional.empty(), page(CutsceneChoice.NONE, Language.JAPANESE).notInTheVoices());
        there();
        MadeUpCutscenes.original(game.resolve("white_data/movie/z000_us.win32.wmp"));
        assertEquals("Some of the English cutscenes aren't on this device. The game goes on where one of them would be.",
                CutscenesPage.of(Cutscenes.look(game), ENGLISH, Language.ENGLISH, BOTH).notInTheVoices().get());
    }

    // ---- the questions

    @Test
    void deletingIsAskedAboutWithTheSpace() throws IOException {
        CutscenesPage both = page(CutsceneChoice.BOTH, Language.ENGLISH, Language.values());
        assertEquals(new Question("Delete the cutscenes?", "This gives 42 GB back. The game goes on where one of them would be. To have them again, they are downloaded again.", "Delete"),
                both.question(both.choices().get(1).change()).get());
        // (those of the voices go on playing)
        assertEquals(new Question("Delete the Japanese cutscenes?", "This gives 21 GB back. They play with Japanese voices alone. To have them again, they are downloaded again.", "Delete"),
                both.question(both.second().get().change()).get());
    }

    @Test
    void downloadingIsAskedAboutWithItsSize() throws IOException {
        CutscenesPage none = page(CutsceneChoice.NONE, Language.ENGLISH);
        Question question = none.question(none.choices().get(0).change()).get();
        assertEquals("Download the English cutscenes?", question.title());
        assertTrue(question.text().startsWith("21 GB to download, into the game's folder."), question.text());
        assertEquals("Download the Japanese cutscenes?", page(ENGLISH, Language.JAPANESE, Language.ENGLISH).question(change(CutsceneChoice.BOTH)).get().title());
        assertEquals(Optional.empty(), none.question(change(CutsceneChoice.NONE)));
    }

    @Test
    void tooLittleSpaceIsSaidByTheSizesOfTheChoice() throws IOException {
        CutscenesPage none = page(CutsceneChoice.NONE, Language.ENGLISH);
        Change original = none.choices().get(0).change();
        assertEquals("They need 21 GB free in the game's place, and there are 20 GB.", none.tooLittle(original, 20_900_000_000L).get());
        assertEquals(Optional.empty(), none.tooLittle(original, 21_608_973_580L));
        assertTrue(none.tooLittle(original, 21_608_973_579L).isPresent()); // (the English ones' 21,352,973,580 bytes and 256 MB to spare)
        assertEquals(Optional.empty(), none.tooLittle(original, -1));
        assertEquals(Optional.empty(), none.tooLittle(change(CutsceneChoice.NONE), 0));
        assertEquals("They need 21 GB free in the game's place, and there are 5.0 GB. Deleting the English ones first would give 21 GB back.",
                page(ENGLISH, Language.JAPANESE, Language.ENGLISH).tooLittle(change(CutsceneChoice.BOTH), 5_000_000_000L).get());
    }

    // ---- setup

    @Test
    void setupPicksTheOriginalsWhereTheyFit() {
        assertEquals(ENGLISH, CutscenesPage.pickedAtFirst(StorageChoice.Room.WITH_CUTSCENES, Language.ENGLISH));
        assertEquals(JAPANESE, CutscenesPage.pickedAtFirst(StorageChoice.Room.UNKNOWN, Language.JAPANESE));
        assertEquals(CutsceneChoice.NONE, CutscenesPage.pickedAtFirst(StorageChoice.Room.WITHOUT_CUTSCENES, Language.ENGLISH));
    }

    @Test
    void setupAsksTheSameAndNamesTheWholeDownload() {
        Cutscenes nothing = Cutscenes.look(game);
        CutscenesPage page = CutscenesPage.inSetup(nothing, ENGLISH, Language.ENGLISH);
        assertEquals("The game's own, in English. To download: 21 GB. Space: 21 GB.", page.choices().get(0).note());
        assertTrue(page.choices().get(0).picked());
        assertEquals(change(CutsceneChoice.BOTH), page.second().get().change());
        assertEquals("With the game's other files that makes 40 GB to download, and as much space.", page.withTheGame());
        assertEquals("With the game's other files that makes 19 GB to download, and as much space.",
                CutscenesPage.inSetup(nothing, CutsceneChoice.NONE, Language.ENGLISH).withTheGame());
        assertEquals(change(ENGLISH), page.goingOn());
    }

    /** The game's folder has cutscenes already, and lacks the rest. */
    @Test
    void setupTellsWhatIsDownloadedFromTheSpaceItTakes() throws IOException {
        assertEquals("With the game's other files that makes 19 GB to download, and 40 GB of space.",
                CutscenesPage.inSetup(there(Language.ENGLISH), ENGLISH, Language.ENGLISH).withTheGame());
    }

    /** Paused after the first language had come, and gone on with without it. */
    @Test
    void setupDeletesWhatCameBeforeTheMindWasChanged() throws IOException {
        CutscenesPage page = CutscenesPage.inSetup(there(Language.ENGLISH), CutsceneChoice.NONE, Language.ENGLISH);
        assertFalse(page.choices().get(0).picked());
        assertEquals(change(CutsceneChoice.NONE, Language.ENGLISH), page.goingOn());
        assertTrue(page.question(page.goingOn()).isPresent());
    }

    // ---- the files

    @Test
    void theGamesFilesAreKnownByName() {
        assertEquals(36, Cutscenes.ALL.size());
        assertEquals("white_data/movie/z000_us.win32.wmp", Cutscenes.ALL.get(0).name());
        assertEquals("white_data/movie/z000.win32.wmp", Cutscenes.ALL.get(1).name());
        assertEquals(21_352_973_580L, Cutscenes.bytes(Language.ENGLISH)); // (summed over the owner's copy by the shell)
        assertEquals(21_367_000_912L, Cutscenes.bytes(Language.JAPANESE));
    }
}
