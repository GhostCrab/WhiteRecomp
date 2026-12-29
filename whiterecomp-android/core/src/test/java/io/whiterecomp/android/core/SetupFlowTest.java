// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: setup's step from what is on the device, for each step, for coming back, and for a step undone later; and when the Build begins by itself.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.SetupFlow.Step;
import org.junit.jupiter.api.Test;

class SetupFlowTest {
    private static final String GAME_FOLDER = FakeStorage.APP + "/FINAL FANTASY XIII";

    private final FakeStorage storage = new FakeStorage();
    private boolean welcomed;
    private boolean signedIn;
    private boolean prepared;
    private boolean library;
    private boolean shadersDue;

    private Step now() {
        return SetupFlow.now(new SetupFlow.Results(welcomed, GameFiles.look(storage), signedIn, prepared, library, shadersDue));
    }

    @Test
    void aNewPlayerGoesThroughEveryStepInOrder() {
        assertEquals(Step.WELCOME, now());
        welcomed = true;
        assertEquals(Step.STORAGE, now());
        storage.folders.add(GAME_FOLDER);
        assertEquals(Step.STEAM, now());
        signedIn = true;
        assertEquals(Step.DOWNLOAD, now());
        storage.gameIn(GAME_FOLDER);
        assertEquals(Step.PREPARE, now());
        prepared = true;
        assertEquals(Step.BUILD, now());
        library = true;
        assertEquals(Step.DONE, now());
    }

    private boolean buildsByItself() {
        return SetupFlow.buildsByItself(new SetupFlow.Results(welcomed, GameFiles.look(storage), signedIn, prepared, library, shadersDue));
    }

    @Test
    void theBuildFollowsPrepareWithoutAPress() {
        storage.folders.add(GAME_FOLDER);
        signedIn = true;
        assertFalse(buildsByItself()); // (the game isn't here yet)
        storage.gameIn(GAME_FOLDER);
        assertTrue(buildsByItself());
        prepared = true;
        assertFalse(buildsByItself()); // (its Build was begun: one that was cancelled or failed waits for the Player)
    }

    /** As after an update of the App that needs another release: the game plays, and Prepare isn't due. */
    @Test
    void withAGameLibraryABuildWaitsForAPress() {
        storage.gameIn(GAME_FOLDER);
        library = true;
        assertFalse(buildsByItself());
    }

    @Test
    void theShadersFollowTheBuildAndAreSkippedOrDone() {
        storage.gameIn(GAME_FOLDER);
        shadersDue = true; // (nothing of them is made, and there is no game library to make them with yet)
        assertEquals(Step.PREPARE, now());
        library = true;
        assertEquals(Step.SHADERS, now());
        shadersDue = false; // (prepared, or skipped)
        assertEquals(Step.DONE, now());
    }

    private boolean cutscenesBegin(boolean shadersRun) {
        return SetupFlow.cutscenesBegin(new SetupFlow.Results(welcomed, GameFiles.look(storage), signedIn, prepared, library, shadersDue), shadersRun);
    }

    /** They are no step: setup is done when they begin. */
    @Test
    void theCutscenesComeAfterTheShadersOrASkipOfThem() {
        storage.folders.add(GAME_FOLDER);
        assertFalse(cutscenesBegin(false)); // (the game is still being downloaded)
        storage.gameIn(GAME_FOLDER);
        shadersDue = true;
        assertFalse(cutscenesBegin(false)); // (the Build comes first)
        library = true;
        assertEquals(Step.SHADERS, now());
        assertFalse(cutscenesBegin(false));
        assertTrue(cutscenesBegin(true)); // (they wait for these to be over)
        shadersDue = false;
        assertEquals(Step.DONE, now());
        assertTrue(cutscenesBegin(false));
    }

    @Test
    void homeSaysPlayWhileSetupIsAtTheShaders() {
        GameLibraryTest.FakeFolder folder = new GameLibraryTest.FakeFolder();
        storage.gameIn(GAME_FOLDER);
        folder.files.put("game/libmain.so", 1L);
        library = true;
        shadersDue = true;
        assertEquals(Step.SHADERS, now());
        assertEquals(Home.Action.PLAY, home(folder).next());
    }

    @Test
    void aDeviceThatHasEverythingIsDoneAtOnce() {
        storage.gameIn(GAME_FOLDER);
        library = true;
        assertEquals(Step.DONE, now());
    }

    @Test
    void withTheGameFilesThereNobodyHasToSignIn() {
        storage.gameIn(GAME_FOLDER);
        assertEquals(Step.PREPARE, now());
    }

    @Test
    void aLibraryNeedsNothingPrepared() {
        storage.folders.add(GAME_FOLDER);
        library = true;
        signedIn = true;
        assertEquals(Step.DOWNLOAD, now());
        storage.gameIn(GAME_FOLDER);
        assertEquals(Step.DONE, now());
    }

    @Test
    void filesDeletedLaterLeadBackToTheirStep() {
        aNewPlayerGoesThroughEveryStepInOrder();
        storage.files.clear();
        assertEquals(Step.DOWNLOAD, now());
        signedIn = false;
        assertEquals(Step.STEAM, now());
        storage.folders.clear();
        assertEquals(Step.STORAGE, now());
    }

    @Test
    void aPlaceThatCannotBeReachedLeadsBackToStorage() {
        aNewPlayerGoesThroughEveryStepInOrder();
        storage.chosenFolder = "/storage/721F-BB8D/FINAL FANTASY XIII";
        assertEquals(Step.STORAGE, now()); // (the access was taken away)
        storage.allFilesAccess = true;
        assertEquals(Step.STORAGE, now()); // (the card is out)
        storage.appFolder = null;
        assertEquals(Step.STORAGE, now());
    }

    @Test
    void homesButtonAndSetupsStepAgree() {
        GameLibraryTest.FakeFolder folder = new GameLibraryTest.FakeFolder();
        assertEquals(Home.Action.SET_UP, home(folder).next());
        welcomed = true;
        assertEquals(Home.Action.SET_UP, home(folder).next());
        storage.folders.add(GAME_FOLDER);
        assertEquals(Home.Action.DOWNLOAD, home(folder).next());
        assertEquals(Step.STEAM, now());
        storage.gameIn(GAME_FOLDER);
        assertEquals(Home.Action.BUILD, home(folder).next());
        assertEquals(Step.PREPARE, now());
        folder.files.put("game/libmain.so", 1L);
        library = true;
        assertEquals(Home.Action.PLAY, home(folder).next());
        assertEquals(Step.DONE, now());
    }

    private Home home(GameLibraryTest.FakeFolder folder) {
        return Home.look(storage, folder, java.util.Optional.empty(), new BuildRecord("v0.0.43", "", null, ""), false, LastGame.NOTHING);
    }
}
