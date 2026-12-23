// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: where the game is, with game_dir.txt read as the Runtime reads it (xrc_android.c, find_game).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GameFilesTest {
    private static final String ON_CARD = "/storage/721F-BB8D/FINAL FANTASY XIII";

    private final FakeStorage storage = new FakeStorage();

    private GameFiles look() {
        return GameFiles.look(storage);
    }

    @Test
    void withoutAChosenFolderTheGameIsInTheAppsOwn() {
        storage.gameIn(FakeStorage.APP + "/FINAL FANTASY XIII");
        assertEquals(new GameFiles(GameFiles.State.THERE, FakeStorage.APP + "/FINAL FANTASY XIII"), look());
    }

    @Test
    void aChosenFolderGoesBeforeTheAppsOwn() {
        storage.gameIn(FakeStorage.APP + "/FINAL FANTASY XIII");
        storage.allFilesAccess = true;
        storage.chosenFolder = ON_CARD;
        storage.folders.add(ON_CARD);
        assertEquals(new GameFiles(GameFiles.State.MISSING, ON_CARD), look());
        storage.gameIn(ON_CARD);
        assertEquals(new GameFiles(GameFiles.State.THERE, ON_CARD), look());
    }

    @Test
    void theChosenFolderIsTheFirstLineWithoutWhatTheRuntimeCutsOffItsEnd() {
        storage.allFilesAccess = true;
        storage.gameIn(ON_CARD);
        storage.chosenFolder = ON_CARD + "/ \r\nsomething else\n";
        assertEquals(new GameFiles(GameFiles.State.THERE, ON_CARD), look());
        storage.chosenFolder = "\n" + ON_CARD; // (an empty first line names nothing, to the Runtime too)
        assertEquals(GameFiles.State.NO_PLACE_YET, look().state());
    }

    @Test
    void aChosenFolderNeedsTheAccessUnlessItIsTheAppsOwn() {
        storage.chosenFolder = ON_CARD;
        storage.gameIn(ON_CARD);
        assertEquals(new GameFiles(GameFiles.State.NO_ACCESS, ON_CARD), look());
        storage.chosenFolder = FakeStorage.APP + "/FINAL FANTASY XIII";
        storage.gameIn(storage.chosenFolder);
        assertEquals(GameFiles.State.THERE, look().state());
    }

    @Test
    void aChosenFolderThatIsGoneIsNoFreshStart() {
        storage.allFilesAccess = true;
        storage.chosenFolder = ON_CARD;
        assertEquals(new GameFiles(GameFiles.State.PLACE_GONE, ON_CARD), look());
    }
}
