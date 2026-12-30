// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the places a Player can choose for the game, what is said about each, and what a picked folder means.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.StorageChoice.Kind;
import io.whiterecomp.android.core.StorageChoice.Place;
import io.whiterecomp.android.core.StorageChoice.Room;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StorageChoiceTest {
    private static final long GB = 1_000_000_000L;
    private static final String PICKER = "com.android.externalstorage.documents";

    private static final Cutscenes NOTHING = Cutscenes.look(null);

    private final FakeStorage device = new FakeStorage();

    StorageChoiceTest() {
        device.free.put("/storage/emulated/0", 113 * GB);
        device.free.put(FakeStorage.CARD, 102 * GB);
    }

    private void cardIn() {
        device.cards.add(new StorageChoice.Card("721F-BB8D", "SD card", FakeStorage.CARD));
    }

    private Place place(Kind kind) {
        return StorageChoice.places(device).stream().filter(p -> p.kind() == kind).findFirst().orElseThrow();
    }

    // ---- the list

    @Test
    void appStorageComesFirstAndNeedsNoAccess() {
        cardIn();
        List<Place> places = StorageChoice.places(device);
        assertEquals(List.of(Kind.APP, Kind.CARD), places.stream().map(Place::kind).collect(Collectors.toList()));
        assertEquals(new Place(Kind.APP, "App storage", FakeStorage.APP + "/FINAL FANTASY XIII", 113 * GB, Room.WITH_CUTSCENES, false, false), places.get(0));
        assertEquals(new Place(Kind.CARD, "SD card", "/storage/721F-BB8D/FINAL FANTASY XIII", 102 * GB, Room.WITH_CUTSCENES, true, false), places.get(1));
    }

    @Test
    void withTheAccessGivenACardNeedsNothingMore() {
        cardIn();
        device.allFilesAccess = true;
        assertFalse(place(Kind.CARD).needsAccess());
    }

    @Test
    void androidTenHasAppStorageAlone() {
        cardIn();
        device.canGiveAccess = false;
        assertEquals(1, StorageChoice.places(device).size());
    }

    @Test
    void withSharedStorageAwayThereIsNoPlace() {
        device.appFolder = null;
        assertEquals(List.of(), StorageChoice.places(device));
    }

    // ---- room: 19.5 GB for the game, 21.4 GB for its cutscenes in one language, 1.2 GB for the Build, 256 MB to spare

    @Test
    void theBuildsRoomCountsWhereItSharesTheStorage() {
        cardIn();
        device.free.put("/storage/emulated/0", 20 * GB);
        device.free.put(FakeStorage.CARD, 20 * GB);
        assertEquals(Room.TOO_LITTLE, place(Kind.APP).room());
        assertEquals(Room.WITHOUT_CUTSCENES, place(Kind.CARD).room());
        device.free.put("/storage/emulated/0", 21 * GB);
        assertEquals(Room.WITHOUT_CUTSCENES, place(Kind.APP).room());
        device.free.put("/storage/emulated/0", 29 * GB);
        assertEquals(Room.WITHOUT_CUTSCENES, place(Kind.APP).room());
        device.free.put("/storage/emulated/0", 42 * GB); // (smaller ones, with the largest original beside them while they are made)
        assertEquals(Room.WITH_SMALLER, place(Kind.APP).room());
        device.free.put("/storage/emulated/0", 43 * GB);
        assertEquals(Room.WITH_CUTSCENES, place(Kind.APP).room());
    }

    @Test
    void aChoiceOfCutscenesThatDoesNotFitIsSaid() {
        String app = place(Kind.APP).folder();
        CutsceneChoice english = CutsceneChoice.original(Cutscenes.Language.ENGLISH);
        device.free.put("/storage/emulated/0", 42 * GB);
        assertEquals("The game takes 43 GB more in its place with this choice, what the Build needs there included. There are 42 GB free.",
                StorageChoice.tooLittle(device, app, english, 0, NOTHING).get());
        assertEquals(Optional.empty(), StorageChoice.tooLittle(device, app, CutsceneChoice.NONE, 0, NOTHING));
        assertEquals(Optional.empty(), StorageChoice.tooLittle(device, app, english, GB, NOTHING)); // (a part of it is there)
        device.free.put("/storage/emulated/0", 43 * GB);
        assertEquals(Optional.empty(), StorageChoice.tooLittle(device, app, english, 0, NOTHING));
        assertTrue(StorageChoice.tooLittle(device, app, CutsceneChoice.BOTH, 0, NOTHING).isPresent());
        device.free.clear();
        assertEquals(Optional.empty(), StorageChoice.tooLittle(device, app, english, 0, NOTHING));
    }

    /** Whatever is there of them already: what is asked for is enough, with the game's 19.5 GB and what the download leaves free. */
    @Test
    void smallerCutscenesAreCountedWithTheLargestOriginalBesideThem(@TempDir Path game) throws IOException {
        String card = FakeStorage.CARD + "/FINAL FANTASY XIII";
        CutsceneChoice smaller = CutsceneChoice.NONE.made(Cutscenes.Language.ENGLISH, SmallerLevel.GOOD);
        long needed = 19_500_000_000L + CutsceneConversion.neededWithDownload(NOTHING, smaller);
        device.free.put(FakeStorage.CARD, needed);
        assertEquals(Optional.empty(), StorageChoice.tooLittle(device, card, smaller, 0, NOTHING));
        device.free.put(FakeStorage.CARD, needed - 1);
        assertTrue(StorageChoice.tooLittle(device, card, smaller, 0, NOTHING).isPresent());
        // (over a game of 19.5 GB that has all originals, only the first file's smaller ones need room)
        MadeUpCutscenes.originals(game, Cutscenes.Language.ENGLISH);
        Cutscenes originals = Cutscenes.look(game);
        device.free.put(FakeStorage.CARD, CutsceneConversion.needed(originals, smaller));
        assertEquals(Optional.empty(), StorageChoice.tooLittle(device, card, smaller, 19_500_000_000L + Cutscenes.bytes(Cutscenes.Language.ENGLISH), originals));
    }

    @Test
    void theBuildNeedsRoomOnTheDeviceItselfWhereverTheGameGoes() {
        assertTrue(StorageChoice.roomForBuild(device));
        device.free.put("/storage/emulated/0", GB);
        assertFalse(StorageChoice.roomForBuild(device));
        device.preparedBytes = 848_000_000L; // (these are there already, and don't have to fit again)
        assertTrue(StorageChoice.roomForBuild(device));
        assertEquals("0.4 GB", StorageChoice.sizeRoundedUp(StorageChoice.buildBytes(device)));
        assertEquals(352_000_000L, StorageChoice.buildBytesIn(device, place(Kind.APP).folder()));
        assertEquals(0, StorageChoice.buildBytesIn(device, FakeStorage.CARD + "/FINAL FANTASY XIII"));
    }

    // ---- what is said

    @Test
    void eachPlaceSaysWhatItMeans() {
        cardIn();
        assertEquals("Recommended: needs no permission. Uninstalling WhiteRecomp deletes the game with it.", place(Kind.APP).note());
        assertEquals("Stays when WhiteRecomp is uninstalled. Needs \u201cAll files\u201d access.", place(Kind.CARD).note());
        assertEquals("113 GB free", place(Kind.APP).free());
        device.allFilesAccess = true;
        assertEquals("Stays when WhiteRecomp is uninstalled.", place(Kind.CARD).note());
        device.free.put(FakeStorage.CARD, 28 * GB);
        assertEquals("Stays when WhiteRecomp is uninstalled. Room for the game, but not for its cutscenes.", place(Kind.CARD).note());
        device.free.put(FakeStorage.CARD, 40 * GB);
        assertEquals("Stays when WhiteRecomp is uninstalled. Room for the game with smaller cutscenes, but not with the original ones.", place(Kind.CARD).note());
        device.free.put(FakeStorage.CARD, 9_460_000_000L);
        assertEquals("Stays when WhiteRecomp is uninstalled. Too little room for the game.", place(Kind.CARD).note());
        assertEquals("9.4 GB free", place(Kind.CARD).free()); // (rounded down: never more than there is)
        device.free.clear();
        assertEquals("", place(Kind.CARD).free());
        assertEquals("Stays when WhiteRecomp is uninstalled.", place(Kind.CARD).note()); // (nothing is known of its room)
    }

    @Test
    void aPlaceThatHasTheGameSaysSoInsteadOfItsRoom() {
        cardIn();
        device.allFilesAccess = true;
        device.gameIn("/storage/721F-BB8D/FINAL FANTASY XIII");
        device.free.put(FakeStorage.CARD, GB);
        assertTrue(place(Kind.CARD).gameThere());
        assertEquals("The game is already here. Stays when WhiteRecomp is uninstalled.", place(Kind.CARD).note());
    }

    // ---- a picked folder

    @Test
    void theGameGetsAFolderOfItsOwnInThePickedOne() {
        device.allFilesAccess = true;
        Place games = StorageChoice.folder(device, "/storage/emulated/0/Games");
        assertEquals(new Place(Kind.FOLDER, "Games", "/storage/emulated/0/Games/FINAL FANTASY XIII", 113 * GB, Room.WITH_CUTSCENES, false, false), games);
    }

    @Test
    void theGamesOwnFolderIsTakenAsItIs() {
        device.allFilesAccess = true;
        assertEquals("/storage/721F-BB8D/PC/Final Fantasy XIII", StorageChoice.folder(device, "/storage/721F-BB8D/PC/Final Fantasy XIII").folder());
        device.gameIn("/storage/721F-BB8D/PC/ff13");
        Place there = StorageChoice.folder(device, "/storage/721F-BB8D/PC/ff13");
        assertEquals("/storage/721F-BB8D/PC/ff13", there.folder());
        assertTrue(there.gameThere());
    }

    @Test
    void aPickedFolderNeedsTheAccess() {
        assertTrue(StorageChoice.folder(device, "/storage/emulated/0/Games").needsAccess());
    }

    @Test
    void androidsPickerNamesAFolderByItsVolume() {
        cardIn();
        assertEquals(Optional.of("/storage/emulated/0/Games/PC"), StorageChoice.pickedPath(device, PICKER, "primary:Games/PC"));
        assertEquals(Optional.of("/storage/emulated/0"), StorageChoice.pickedPath(device, PICKER, "primary:"));
        assertEquals(Optional.of("/storage/emulated/0/Documents/PC"), StorageChoice.pickedPath(device, PICKER, "home:PC"));
        assertEquals(Optional.of("/storage/721F-BB8D/Games"), StorageChoice.pickedPath(device, PICKER, "721F-BB8D:Games"));
    }

    @Test
    void aFolderThatIsNoneOfTheDevicesIsRefused() {
        assertEquals(Optional.empty(), StorageChoice.pickedPath(device, PICKER, "721F-BB8D:Games")); // (no such card)
        assertEquals(Optional.empty(), StorageChoice.pickedPath(device, "com.google.android.apps.docs.storage", "acc=1;doc=2"));
        assertEquals(Optional.empty(), StorageChoice.pickedPath(device, PICKER, "Games"));
        // (game_dir.txt holds one line, so the Runtime could never find it)
        assertEquals(Optional.empty(), StorageChoice.pickedPath(device, PICKER, "primary:two\nlines"));
    }

    // ---- changing the place

    @Test
    void onlyFilesThatAreThereAreAskedAbout() {
        cardIn();
        device.allFilesAccess = true;
        assertEquals(StorageChoice.Question.NONE, StorageChoice.question(GameFiles.look(device), 0, place(Kind.CARD))); // (nothing chosen yet)
        device.gameIn(FakeStorage.APP + "/FINAL FANTASY XIII");
        assertEquals(StorageChoice.Question.MOVE, StorageChoice.question(GameFiles.look(device), 19 * GB, place(Kind.CARD)));
        assertEquals(StorageChoice.Question.NONE, StorageChoice.question(GameFiles.look(device), 19 * GB, place(Kind.APP))); // (where it is)
        device.gameIn(FakeStorage.CARD + "/FINAL FANTASY XIII");
        assertEquals(StorageChoice.Question.USE_THE_GAME_THERE, StorageChoice.question(GameFiles.look(device), 19 * GB, place(Kind.CARD)));
        device.chosenFolder = "/storage/OUT/FINAL FANTASY XIII";
        assertEquals(StorageChoice.Question.NONE, StorageChoice.question(GameFiles.look(device), 0, place(Kind.CARD))); // (its files can't be reached)
    }

    // ---- game_dir.txt

    @Test
    void theChosenPlaceIsWrittenAsTheRuntimeReadsIt() {
        cardIn();
        assertEquals("", StorageChoice.gameDirText(device, place(Kind.APP).folder())); // (none: the Runtime looks there by itself)
        assertEquals("/storage/721F-BB8D/FINAL FANTASY XIII\n", StorageChoice.gameDirText(device, place(Kind.CARD).folder()));
    }
}
