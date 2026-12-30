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

    private static Row row(CutscenesPage page, String label) {
        return page.choices().stream().filter(row -> row.label().equals(label)).findFirst().orElseThrow();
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
                new Row("Smaller: Good", "Made anew on this device, one file after the other. To download: 21 GB. Space: about 8.3 GB.", false, change(SMALLER)),
                new Row("Smaller: Smallest", "Made anew on this device, one file after the other. To download: 21 GB. Space: about 5.1 GB.", false,
                        change(ENGLISH.made(SmallerLevel.SMALLEST))),
                new Row(CutscenesPage.FROM_PC, "Made smaller by WhiteRecomp for Windows. Nothing to download. Space: about 10 GB.", false, change(FROM_PC)),
                new Row("None", "The game goes on where a cutscene would be. Nothing to download, and no space taken.", true, null)), page.choices());
        assertEquals(Optional.empty(), page.second());
    }

    @Test
    void originalIsThatOfTheVoices() throws IOException {
        Row original = page(CutsceneChoice.NONE, Language.JAPANESE).choices().get(0);
        assertEquals("The game's own, in Japanese. To download: 21 GB. Space: 21 GB.", original.note());
        assertEquals(change(JAPANESE), original.change());
        assertEquals(2, page(CutsceneChoice.NONE, Language.JAPANESE).choices().size()); // (smaller ones would be in the wrong language)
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
        Row none = page(CutsceneChoice.BOTH, Language.ENGLISH, Language.values()).choices().get(2);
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
        assertEquals("Made anew on this device, one file after the other. To download: 18 GB. Space: about 8.3 GB.", page.choices().get(1).note());
        assertEquals(List.of(), page.makeSmaller()); // (one way to Smaller, not two)
        assertTrue(page.choices().get(4).picked());
        assertEquals("The game goes on where a cutscene would be. Gives 2.9 GB back.", page.choices().get(4).note());
        assertEquals(change(CutsceneChoice.NONE, Language.values()), page.choices().get(4).change());
    }

    // ---- those that a PC sends

    private static final CutsceneChoice FROM_PC = CutsceneChoice.NONE.sent();

    @Test
    void awaitedOnesNeedNothingAndCanBeTakenBack() throws IOException {
        CutscenesPage page = page(CutsceneChoice.NONE, Language.ENGLISH);
        Change sent = row(page, CutscenesPage.FROM_PC).change();
        assertTrue(page.awaits(sent));
        assertEquals(Optional.empty(), page.question(sent));
        assertEquals(Optional.empty(), page.tooLittle(sent, 0));
        assertEquals(0, page.missing(sent.choice()));

        CutscenesPage waiting = page(FROM_PC, Language.ENGLISH);
        assertEquals(List.of(CutscenesPage.FROM_PC), waiting.choices().stream().filter(Row::picked).map(Row::label).collect(java.util.stream.Collectors.toList()));
        assertEquals("0 of 106 are smaller. 106 aren't there and are skipped. Space: 0 MB.", row(waiting, CutscenesPage.FROM_PC).note());
        assertNull(row(waiting, CutscenesPage.FROM_PC).change());
        assertEquals(change(ENGLISH), row(waiting, "Original").change());
        assertEquals(change(SMALLER), row(waiting, "Smaller: Good").change());
        Change none = row(waiting, "None").change();
        assertEquals(CutsceneChoice.NONE, none.choice());
        assertEquals(Optional.empty(), waiting.question(none));
        assertEquals(Optional.empty(), waiting.notInTheVoices());
        assertEquals(Optional.of("0 of 106 have come from your PC."), CutscenesPage.awaited(Cutscenes.look(game), FROM_PC));
        assertEquals(Optional.empty(), CutscenesPage.awaited(Cutscenes.look(game), CutsceneChoice.NONE));
        assertEquals("Cutscenes: from your PC, in English.", CutscenesPage.line(FROM_PC));
        assertTrue(CutscenesPage.inSetup(Cutscenes.look(game), FROM_PC, Language.ENGLISH).withTheGame().endsWith("as much space. The cutscenes from your PC take about 10 GB more."));
    }

    @Test
    void overOriginalsItIsAskedAboutAndNoneOfThemGoesYet() throws IOException {
        CutscenesPage page = page(ENGLISH, Language.ENGLISH, Language.ENGLISH);
        Change sent = row(page, CutscenesPage.FROM_PC).change();
        assertEquals(change(FROM_PC), sent);
        assertEquals("Each English original on this device, 21 GB together, is deleted once all of its smaller ones have come from your PC and are checked. Until then it plays. "
                + "To have the originals again, they are downloaded again.", page.question(sent).get().text());
        assertEquals(change(FROM_PC), CutscenesPage.inSetup(Cutscenes.look(game), FROM_PC, Language.ENGLISH).goingOn());
    }

    @Test
    void whoHearsJapaneseIsNotOfferedThem() throws IOException {
        assertEquals(2, page(CutsceneChoice.NONE, Language.JAPANESE).choices().size());
    }

    @Test
    void theRecordKeepsThatTheyAreAwaited() {
        assertEquals("from-pc", FROM_PC.text());
        assertEquals("japanese from-pc", CutsceneChoice.BOTH.sent().text());
        for (CutsceneChoice choice : List.of(FROM_PC, CutsceneChoice.BOTH.sent(), CutsceneChoice.NONE, CutsceneChoice.BOTH, SMALLER)) assertEquals(choice, CutsceneChoice.parse(choice.text()));
        assertEquals(CutsceneChoice.BOTH, CutsceneChoice.BOTH.sent().with(Language.ENGLISH));
        assertEquals(SMALLER, FROM_PC.made(SmallerLevel.GOOD));
        assertEquals(FROM_PC, SMALLER.sent());
    }

    // ---- smaller ones

    private static final CutsceneChoice SMALLER = ENGLISH.made(SmallerLevel.GOOD);

    /** 3.7 hours of them, by the index. */
    @Test
    void theOriginalsThatAreThereCanBeMadeSmaller() throws IOException {
        CutscenesPage page = page(ENGLISH, Language.ENGLISH, Language.ENGLISH);
        List<Row> rows = page.makeSmaller();
        assertEquals(SmallerLevel.values().length, rows.size());
        Row good = rows.get(0);
        assertEquals(new Row("Make smaller: Good", "Made anew on this device: about 8.3 GB in place of 21 GB.", false, change(SMALLER)), good);
        assertTrue(page.makesSmaller(good.change()));
        assertFalse(page.makesSmaller(row(page, "None").change()));
        assertEquals(new Question("Make the English cutscenes smaller?", "This gives about 13 GB back and takes about 2 hours. Each original is deleted once its smaller one is "
                + "made and checked. To have the originals again, they are downloaded again. You can play at any time: it waits then.", "Make smaller"),
                page.question(good.change()).get());
        assertEquals(Optional.empty(), page.englishOnly());
        assertTrue(page.needsBuild().isPresent());
        assertEquals(List.of(), page(CutsceneChoice.NONE, Language.ENGLISH).makeSmaller());
        assertEquals(Optional.empty(), page(CutsceneChoice.NONE, Language.ENGLISH).needsBuild());
    }

    @Test
    void forJapaneseItSaysThatThereAreNone() throws IOException {
        CutscenesPage japanese = page(JAPANESE, Language.JAPANESE, Language.JAPANESE);
        assertEquals(List.of(), japanese.makeSmaller());
        assertEquals("Smaller cutscenes are there for the English voices only.", japanese.englishOnly().get());
        CutscenesPage both = page(CutsceneChoice.BOTH, Language.ENGLISH, Language.values());
        assertTrue(both.englishOnly().isPresent());
        assertEquals(JAPANESE.made(SmallerLevel.GOOD), both.makeSmaller().get(0).change().choice()); // (the Japanese originals stay)
    }

    @Test
    void onceAskedForItSaysHowManyThereAre() throws IOException {
        CutscenesPage page = page(SMALLER, Language.ENGLISH, Language.ENGLISH);
        assertEquals(new Row("Smaller: Good", "0 of 106 are smaller. 106 play from their originals. Space: 21 GB.", true, null), row(page, "Smaller: Good"));
        assertEquals(List.of(), page.makeSmaller());
        assertTrue(page.leftToMake());
        assertEquals(Optional.empty(), page.question(page.theRest()).filter(q -> q.yes().equals("Download")));
        assertEquals(Optional.empty(), page.notInTheVoices());
        assertEquals(change(CutsceneChoice.BOTH.made(SmallerLevel.GOOD)), page.second().get().change());
        assertEquals("Cutscenes: smaller, in English.", CutscenesPage.line(SMALLER));
        assertEquals("Cutscenes: smaller, in English; original, in Japanese.", CutscenesPage.line(JAPANESE.made(SmallerLevel.GOOD)));
    }

    /** Smaller ones without a record of this App's, or a part of them: the rest takes a press, which says what it downloads. */
    @Test
    void theRestIsDownloadedAfterAQuestion() throws IOException {
        CutscenesPage page = page(SMALLER, Language.ENGLISH);
        assertTrue(page.leftToMake());
        assertTrue(page.makesSmaller(page.theRest()));
        assertEquals(21_352_973_580L, page.toDownload(page.theRest()));
        assertEquals("Get the English cutscenes smaller?", page.question(page.theRest()).get().title());
    }

    @Test
    void withNothingThereBothSizesAreSaidBeforeTheDownload() throws IOException {
        CutscenesPage page = page(CutsceneChoice.NONE, Language.ENGLISH);
        Change smaller = page.choices().get(1).change();
        assertTrue(page.makesSmaller(smaller));
        assertEquals(21_352_973_580L, page.toDownload(smaller));
        assertEquals(new Question("Get the English cutscenes smaller?", "21 GB to download, one file after the other, and about 8.3 GB in the game's place in the end. Making them "
                + "smaller takes about 2 hours on top of the download. Each original is deleted once its smaller one is made and checked. You can play at any time: it waits then, "
                + "and a cutscene that isn't there yet is skipped.", "Download"), page.question(smaller).get());
    }

    /** 13,365 s of film at 620,000 bytes; for z019's 1,971 s of it 480,000 more, its original (2,954,278,920) and 256 MB: 12.4 GB. Not each of the 106 at its largest. */
    @Test
    void theSpaceForTheDownloadIsLookedAtBefore() throws IOException {
        CutscenesPage page = page(CutsceneChoice.NONE, Language.ENGLISH);
        Change smaller = page.choices().get(1).change();
        assertEquals("They need up to 13 GB free in the game's place while they are made, and there are 9.0 GB. About 8.3 GB stay taken in the end.",
                page.tooLittle(smaller, 9_000_000_000L).get());
        assertEquals(Optional.empty(), page.tooLittle(smaller, 12_500_000_000L));
        assertEquals(Optional.empty(), page.tooLittle(smaller, -1));
        // (what is there already gives room first)
        MadeUpCutscenes.original(game.resolve("white_data/movie/z019_us.win32.wmp"));
        MadeUpCutscenes.original(game.resolve("white_data/movie/z008_us.win32.wmp"));
        CutscenesPage half = CutscenesPage.of(Cutscenes.look(game), CutsceneChoice.NONE, Language.ENGLISH, BOTH);
        assertEquals(Optional.empty(), half.tooLittle(half.choices().get(1).change(), 12_000_000_000L));
    }

    // ---- from smaller ones to another choice

    /** All of them in the good quality, a megabyte each. */
    private void allSmaller() throws IOException {
        there();
        StringBuilder noted = new StringBuilder();
        for (Cutscenes.Original file : Cutscenes.ALL) {
            if (file.language() != Language.ENGLISH) continue;
            for (SmallerCutscenes.Cutscene cutscene : SmallerCutscenes.of(file)) {
                Files.write(game.resolve("white_data/movie/" + cutscene.name()), new byte[1_000_000]);
                noted.append(cutscene.name()).append(" 1000000 ").append("0".repeat(64)).append(" good\n");
            }
        }
        Files.writeString(game.resolve("white_data/movie/smaller-cutscenes.txt"), noted);
    }

    private CutscenesPage ofWhatIsThere(CutsceneChoice wanted, Language spoken) {
        return CutscenesPage.of(Cutscenes.look(game), wanted, spoken, BOTH);
    }

    @Test
    void fromSmallerOnesEachOtherChoiceSaysWhatItTakes() throws IOException {
        allSmaller();
        CutscenesPage page = ofWhatIsThere(SMALLER, Language.ENGLISH);
        assertEquals(List.of(
                new Row("Original", "The game's own, in English. To download: 21 GB. Space: 21 GB.", false, change(ENGLISH)),
                new Row("Smaller: Good", "106 of 106 are smaller. Space: 0.2 GB.", true, null),
                new Row("Smaller: Smallest", "Made anew on this device, one file after the other. To download: 21 GB. Space: about 5.1 GB.", false,
                        change(ENGLISH.made(SmallerLevel.SMALLEST))),
                new Row("None", "The game goes on where a cutscene would be. Gives 0.1 GB back.", false, change(CutsceneChoice.NONE, Language.values()))), page.choices());
        assertFalse(page.leftToMake());
        assertEquals(List.of(), page.makeSmaller());
        for (Row row : page.choices()) if (row.change() != null) assertTrue(page.takesAway(row.change()), row.label());
    }

    @Test
    void eachWayFromThemIsAskedAbout() throws IOException {
        allSmaller();
        CutscenesPage page = ofWhatIsThere(SMALLER, Language.ENGLISH);
        assertEquals(new Question("Get the original English cutscenes?", "21 GB to download, into the game's folder, and 21 GB taken there in the end. The smaller ones of a file play until its "
                + "original is here, and are deleted then: that gives 0.1 GB back in all. You can play at any time: the download waits then.", "Download"),
                page.question(row(page, "Original").change()).get());
        assertEquals("They need 22 GB free in the game's place, and there are 5.0 GB.", page.tooLittle(row(page, "Original").change(), 5_000_000_000L).get());
        assertEquals(new Question("Make them anew in the other quality?", "They are made from the originals again: 21 GB to download, one file after the other. About 5.1 GB are taken in the "
                + "game's place in the end. Making them takes about 2 hours on top of the download. The ones that are here play until each is replaced. You can play at any time: it waits then.",
                "Download"), page.question(row(page, "Smaller: Smallest").change()).get());
        assertEquals(21_352_973_580L, page.toDownload(row(page, "Smaller: Smallest").change()));
        assertTrue(page.tooLittle(row(page, "Smaller: Smallest").change(), 5_000_000_000L).get().startsWith("They need up to 8.9 GB free"), page.tooLittle(row(page, "Smaller: Smallest").change(), 5_000_000_000L).get());
        assertEquals(new Question("Delete the cutscenes?", "This gives 0.1 GB back. The game goes on where one of them would be. To have them again, they are downloaded and made smaller again.",
                "Delete"), page.question(row(page, "None").change()).get());
    }

    /** Before the first file is over: nothing has to come from Steam for any of it. */
    @Test
    void withTheOriginalsStillThereNoneOfItIsDownloaded() throws IOException {
        allSmaller();
        MadeUpCutscenes.originals(game, Language.ENGLISH);
        CutscenesPage page = ofWhatIsThere(SMALLER, Language.ENGLISH);
        Change back = row(page, "Original").change(), other = row(page, "Smaller: Smallest").change();
        assertEquals(0, page.toDownload(back));
        assertEquals(new Question("Keep the original English cutscenes?", "They are all still here. What was made smaller of them already is deleted, which gives 0.1 GB back.", "Keep the originals"),
                page.question(back).get());
        assertEquals(0, page.toDownload(other));
        assertTrue(page.question(other).get().text().startsWith("The originals for that are still here. About 5.1 GB are taken"), page.question(other).get().text());
    }

    /** On the way to the other quality. */
    @Test
    void thoseThatWaitForTheirNewQualityAreCounted() throws IOException {
        allSmaller();
        CutscenesPage page = ofWhatIsThere(CutsceneChoice.NONE.made(SmallerLevel.SMALLEST), Language.ENGLISH);
        assertEquals("106 of 106 are smaller. 106 are in the other quality until they are made anew. Space: 0.2 GB.", row(page, "Smaller: Smallest").note());
        assertTrue(page.leftToMake());
        assertEquals(change(SMALLER), row(page, "Smaller: Good").change()); // (back again: nothing to do)
        assertEquals(0, page.toDownload(change(SMALLER)));
    }

    /** A PC can do the rest while any are missing. */
    @Test
    void thePcIsOfferedWhileSomeAreMissing() throws IOException {
        assertTrue(page(SMALLER, Language.ENGLISH).choices().stream().anyMatch(row -> row.label().equals(CutscenesPage.FROM_PC)));
    }

    @Test
    void afterTheVoicesWereChangedTheSmallerOnesAreAskedAbout() throws IOException {
        allSmaller();
        assertEquals("The Japanese cutscenes aren't on this device. The game goes on where one of them would be.", ofWhatIsThere(SMALLER, Language.JAPANESE).notInTheVoices().get());
        assertEquals(new Change(JAPANESE.made(SmallerLevel.GOOD), Set.of(), Language.ENGLISH), ofWhatIsThere(SMALLER, Language.JAPANESE).gettingThem());
        MadeUpCutscenes.originals(game, Language.JAPANESE);
        CutscenesPage after = ofWhatIsThere(JAPANESE.made(SmallerLevel.GOOD), Language.JAPANESE);
        Change go = after.afterwards(Optional.of(Language.ENGLISH)).get();
        assertEquals(change(JAPANESE, Language.ENGLISH), go);
        assertEquals("This gives 0.1 GB back. They play with English voices alone. To have them again, they are downloaded and made smaller again.", after.question(go).get().text());
        // (and with the English voices nothing asks about the Japanese ones that somebody wanted beside them)
        assertNull(row(ofWhatIsThere(JAPANESE.made(SmallerLevel.GOOD), Language.ENGLISH), "Original").change().thenAsk());
    }

    /** The voices were switched since: the Japanese originals can be had, and the English ones stay smaller. */
    @Test
    void withSmallerOnesTheOtherVoicesGetTheirOriginals() throws IOException {
        CutscenesPage page = page(SMALLER, Language.JAPANESE);
        assertTrue(page.notInTheVoices().isPresent());
        assertEquals(change(JAPANESE.made(SmallerLevel.GOOD)), page.gettingThem());
        assertEquals("Download the Japanese cutscenes?", page.question(page.gettingThem()).get().title());
        assertEquals(Language.ENGLISH, page(SMALLER, Language.JAPANESE, Language.ENGLISH).gettingThem().thenAsk());
        assertEquals(new Row("English cutscenes too", "For when you switch the voices. 0 of 106 are smaller. 106 aren't there and are skipped. Space: 0 MB.", true,
                change(CutsceneChoice.NONE, Language.ENGLISH)), page.second().get());
        assertEquals(List.of("Original", "None"), page.choices().stream().map(Row::label).collect(java.util.stream.Collectors.toList()));
        assertEquals("The game's own, in Japanese. To download: 21 GB. Space: 21 GB.", page.choices().get(0).note());
        assertEquals(List.of(), page.choices().stream().filter(Row::picked).collect(java.util.stream.Collectors.toList()));
        assertTrue(page(JAPANESE.made(SmallerLevel.GOOD), Language.JAPANESE, Language.JAPANESE).choices().get(0).picked());
    }

    /** A setup over originals that are still to be made smaller. */
    @Test
    void goingOnDeletesNoOriginalThatIsStillNeeded() throws IOException {
        assertEquals(change(SMALLER), CutscenesPage.inSetup(there(Language.ENGLISH), SMALLER, Language.ENGLISH).goingOn());
    }

    @Test
    void tooLittleSpaceForTheSmallestFileIsSaid() throws IOException {
        CutscenesPage page = page(ENGLISH, Language.ENGLISH, Language.ENGLISH);
        Change smaller = page.makeSmaller().get(0).change();
        assertEquals("Making the next cutscenes smaller needs 0.3 GB free in the game's place, and there are 0.1 GB.", page.tooLittle(smaller, 100_000_000L).get());
        assertEquals(Optional.empty(), page.tooLittle(smaller, 300_000_000L));
        assertEquals(Optional.empty(), page.tooLittle(smaller, -1));
    }

    @Test
    void thoseThatFailedAreNamed() {
        assertEquals(Optional.empty(), CutscenesPage.givenUp(List.of()));
        assertEquals("Couldn't be made smaller: z020_us. Its original file stays and plays.", CutscenesPage.givenUp(List.of("z020_us.win32.mp4")).get());
        assertEquals("Couldn't be made smaller: z016_us, cutscene 2 of 8; z020_us. Their original files stay and play.",
                CutscenesPage.givenUp(List.of("z020_us.win32.mp4", "z016_us.win32_183886044.mp4")).get());
    }

    @Test
    void theRecordKeepsTheQuality() {
        for (SmallerLevel level : SmallerLevel.values()) {
            for (CutsceneChoice choice : List.of(ENGLISH.made(level), CutsceneChoice.BOTH.made(level), CutsceneChoice.NONE.made(level))) {
                assertEquals(choice, CutsceneChoice.parse(choice.text()));
            }
        }
        assertEquals("smaller:good", SMALLER.text());
        assertEquals("japanese smaller:good", CutsceneChoice.BOTH.made(SmallerLevel.GOOD).text());
        assertEquals(ENGLISH, SMALLER.with(Language.ENGLISH));
        assertFalse(SMALLER.none());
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
                both.question(both.choices().get(2).change()).get());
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
        assertEquals("They need 22 GB free in the game's place, and there are 21 GB.", none.tooLittle(original, 21_600_000_000L).get());
        assertEquals(Optional.empty(), none.tooLittle(original, 21_608_973_580L));
        assertTrue(none.tooLittle(original, 21_608_973_579L).isPresent()); // (the English ones' 21,352,973,580 bytes and 256 MB to spare)
        assertEquals(Optional.empty(), none.tooLittle(original, -1));
        assertEquals(Optional.empty(), none.tooLittle(change(CutsceneChoice.NONE), 0));
        assertEquals("They need 22 GB free in the game's place, and there are 5.0 GB. Deleting the English ones first would give 21 GB back.",
                page(ENGLISH, Language.JAPANESE, Language.ENGLISH).tooLittle(change(CutsceneChoice.BOTH), 5_000_000_000L).get());
    }

    // ---- setup

    /** A new Player's first pick, with so much free in the game's place. */
    private CutsceneChoice picked(long free, Language spoken, Optional<GameDownload> last) {
        FakeStorage device = new FakeStorage();
        if (free >= 0) device.free.put(FakeStorage.CARD, free);
        return CutscenesPage.pickedAtFirst(last, device, FakeStorage.CARD + "/FINAL FANTASY XIII", 0, Cutscenes.look(game), spoken);
    }

    @Test
    void setupPicksSmallerOnesWhereTheyFitElseNone() {
        CutsceneChoice good = CutsceneChoice.NONE.made(SmallerLevel.GOOD), smallest = CutsceneChoice.NONE.made(SmallerLevel.SMALLEST);
        assertEquals(good, picked(100_000_000_000L, Language.ENGLISH, Optional.empty())); // (the originals would fit too)
        assertEquals(good, picked(-1, Language.ENGLISH, Optional.empty()));
        assertEquals(smallest, picked(30_000_000_000L, Language.ENGLISH, Optional.empty())); // (19.5 GB of the game, the result, and the largest original beside it)
        assertEquals(CutsceneChoice.NONE, picked(25_000_000_000L, Language.ENGLISH, Optional.empty()));
        assertEquals(CutsceneChoice.NONE, picked(1_000_000_000L, Language.ENGLISH, Optional.empty()));
    }

    /** There are no smaller ones for these voices (the owner, 2026-12-28). */
    @Test
    void withJapaneseVoicesSetupPicksTheOriginalsWhereTheyFitElseNone() {
        assertEquals(JAPANESE, picked(100_000_000_000L, Language.JAPANESE, Optional.empty()));
        assertEquals(JAPANESE, picked(-1, Language.JAPANESE, Optional.empty()));
        long needed = 19_500_000_000L + 21_367_000_912L + 256_000_000L; // (the game, those originals, and some to spare, on a card)
        assertEquals(JAPANESE, picked(needed, Language.JAPANESE, Optional.empty()));
        assertEquals(CutsceneChoice.NONE, picked(needed - 1, Language.JAPANESE, Optional.empty()));
        CutscenesPage page = CutscenesPage.inSetup(Cutscenes.look(game), JAPANESE, Language.JAPANESE);
        assertEquals("With the game's other files that makes 40 GB to download, and as much space.", page.withTheGame());
        assertTrue(page.choices().get(0).picked());
    }

    /** What is picked by itself follows the voices, and so does a press: another one was meant with others. */
    @Test
    void voicesThatChangeBeforeTheDownloadChangeThePick() {
        FakeStorage device = new FakeStorage();
        device.free.put(FakeStorage.CARD, 100_000_000_000L);
        Cutscenes nothing = Cutscenes.look(game);
        CutscenesPage.Pick smallest = new CutscenesPage.Pick(CutsceneChoice.NONE.made(SmallerLevel.SMALLEST), Language.ENGLISH);
        String folder = FakeStorage.CARD + "/FINAL FANTASY XIII";
        assertEquals(smallest.choice(), CutscenesPage.pickedInSetup(smallest, Optional.empty(), device, folder, 0, nothing, Language.ENGLISH));
        assertEquals(JAPANESE, CutscenesPage.pickedInSetup(smallest, Optional.empty(), device, folder, 0, nothing, Language.JAPANESE));
        assertEquals(JAPANESE, CutscenesPage.pickedInSetup(null, Optional.empty(), device, folder, 0, nothing, Language.JAPANESE));
        CutscenesPage.Pick original = new CutscenesPage.Pick(JAPANESE, Language.JAPANESE);
        assertEquals(CutsceneChoice.NONE.made(SmallerLevel.GOOD), CutscenesPage.pickedInSetup(original, Optional.empty(), device, folder, 0, nothing, Language.ENGLISH));
    }

    /** A download that was begun with English voices goes on as it was begun, and the step shows with what. */
    @Test
    void aDownloadThatWasBegunKeepsItsChoiceThroughOtherVoices() {
        CutsceneChoice before = picked(100_000_000_000L, Language.JAPANESE, Optional.of(new GameDownload(CutsceneChoice.NONE.made(SmallerLevel.GOOD), GameDownload.State.PAUSED)));
        assertEquals(CutsceneChoice.NONE.made(SmallerLevel.GOOD), before);
        List<Row> rows = CutscenesPage.inSetup(Cutscenes.look(game), before, Language.JAPANESE).choices();
        assertEquals(List.of("Smaller: Good"), rows.stream().filter(Row::picked).map(Row::label).collect(java.util.stream.Collectors.toList()));
    }

    /** Whoever has the App already: a download that isn't over, or a game that is gone, begun by an App before this. */
    @Test
    void setupKeepsWhatWasChosenOnce() {
        for (CutsceneChoice before : List.of(CutsceneChoice.NONE, ENGLISH, CutsceneChoice.BOTH)) {
            for (GameDownload.State state : GameDownload.State.values()) {
                for (Language spoken : Language.values()) assertEquals(before, picked(100_000_000_000L, spoken, Optional.of(new GameDownload(before, state))));
            }
        }
    }

    @Test
    void setupHasAllThreeChoicesWhateverIsPicked() {
        Cutscenes nothing = Cutscenes.look(game);
        for (CutsceneChoice picked : List.of(ENGLISH, SMALLER, ENGLISH.made(SmallerLevel.SMALLEST), CutsceneChoice.NONE)) {
            List<Row> rows = CutscenesPage.inSetup(nothing, picked, Language.ENGLISH).choices();
            assertEquals(List.of("Original", "Smaller: Good", "Smaller: Smallest", CutscenesPage.FROM_PC, "None"), rows.stream().map(Row::label).collect(java.util.stream.Collectors.toList()));
            assertEquals(List.of(picked), rows.stream().filter(Row::picked).map(row -> row.change() == null ? CutsceneChoice.NONE : row.change().choice())
                    .collect(java.util.stream.Collectors.toList()));
        }
        assertEquals(new Row("Smaller: Good", "Made anew on this device, one file after the other. To download: 21 GB. Space: about 8.3 GB.", true, change(SMALLER)),
                CutscenesPage.inSetup(nothing, SMALLER, Language.ENGLISH).choices().get(1));
        CutscenesPage sent = CutscenesPage.inSetup(nothing, FROM_PC, Language.ENGLISH);
        assertEquals(List.of(CutscenesPage.FROM_PC), sent.choices().stream().filter(Row::picked).map(Row::label).collect(java.util.stream.Collectors.toList()));
        assertEquals(change(FROM_PC), sent.goingOn());
    }

    @Test
    void setupSaysThatSmallerOnesAreThereForEnglishOnly() {
        CutscenesPage page = CutscenesPage.inSetup(Cutscenes.look(game), CutsceneChoice.NONE, Language.JAPANESE);
        assertEquals(List.of("Original", "None"), page.choices().stream().map(Row::label).collect(java.util.stream.Collectors.toList()));
        assertEquals("Smaller cutscenes are there for the English voices only.", page.englishOnly().get());
        assertEquals(Optional.empty(), CutscenesPage.inSetup(Cutscenes.look(game), SMALLER, Language.ENGLISH).englishOnly());
    }

    @Test
    void setupAsksTheSameAndNamesTheWholeDownload() {
        Cutscenes nothing = Cutscenes.look(game);
        CutscenesPage page = CutscenesPage.inSetup(nothing, ENGLISH, Language.ENGLISH);
        assertEquals("The game's own, in English. To download: 21 GB. Space: 21 GB.", page.choices().get(0).note());
        assertEquals(change(CutsceneChoice.BOTH), page.second().get().change());
        assertEquals("With the game's other files that makes 40 GB to download, and as much space.", page.withTheGame());
        assertEquals("With the game's other files that makes 19 GB to download, and as much space.",
                CutscenesPage.inSetup(nothing, CutsceneChoice.NONE, Language.ENGLISH).withTheGame());
        assertEquals("With the game's other files that makes 40 GB to download, and about 27 GB of space in the end. The cutscenes come last, once the game is Built and its shaders are "
                + "prepared: making them smaller takes about 2 hours on top of their download. You can play by then: it waits meanwhile, and a cutscene that isn't there yet is skipped.",
                CutscenesPage.inSetup(nothing, SMALLER, Language.ENGLISH).withTheGame());
        assertEquals(change(ENGLISH), page.goingOn());
    }

    /** Before anything is chosen. */
    @Test
    void setupBeginsWithTheSpaceAndTheTimeOfEach() {
        assertEquals("About 19 GB for the game. Its cutscenes take about 8.3 GB more made smaller, or 21 GB as they are, in one language. The Build needs 1.2 GB of the device's own storage as well.",
                CutscenesPage.spaceAtFirst());
        assertEquals("About 19 GB for the game. Its cutscenes take about 8.3 GB more made smaller, or 21 GB as they are, in one language.", CutscenesPage.spaceOfTheGame());
        assertTrue(CutscenesPage.timeAtFirst().endsWith("Then you can play. Smaller cutscenes come after that: half an hour to download, and about 2 hours to make."), CutscenesPage.timeAtFirst());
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
