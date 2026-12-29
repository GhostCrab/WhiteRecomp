// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): Home's state from a fake device, for each state and for the odd ones.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HomeTest {
    @Test
    void shadersThatWaitAreSaidUnderPlayAlone() {
        Home play = new Home(Home.Action.PLAY, "Ready to play.");
        assertEquals("Ready to play. Some shaders aren't prepared yet: Settings, Shaders.", play.shadersWait().line());
        assertEquals("Ready to play. Shaders are being prepared: Play shows how far they are.", play.shadersBeingPrepared().line());
        assertEquals(Home.Action.PLAY, play.shadersWait().next());
        Home build = new Home(Home.Action.BUILD, "The Build is running.");
        assertEquals(build, build.shadersWait());
        assertEquals(build, build.shadersBeingPrepared());
    }

    @Test
    void theLineAboutTheCutscenesStandsBesidePlayAlone() {
        Optional<CutscenesLine> line = Optional.of(new CutscenesLine("3 of 106 are ready."));
        Home play = new Home(Home.Action.PLAY, "Ready to play.").withCutscenes(line);
        assertEquals("3 of 106 are ready.", play.cutscenes());
        assertEquals("Ready to play.", play.line());
        assertEquals("3 of 106 are ready.", play.shadersBeingPrepared().with(SyncNeed.DECISION).cutscenes());
        assertEquals("", new Home(Home.Action.PLAY, "Ready to play.").withCutscenes(Optional.empty()).cutscenes());
        assertEquals("", new Home(Home.Action.BUILD, "The Build is running.").withCutscenes(line).cutscenes());
    }

    private static final BuildRecord NOW = new BuildRecord("v0.0.43", "toolchain-kit-v0", new BuildOptions(2, false), "a1");
    private static final BuildRecord OLDER = new BuildRecord("v0.0.42", "toolchain-kit-v0", new BuildOptions(2, false), "a1");

    private static final String GAME_FOLDER = FakeStorage.APP + "/FINAL FANTASY XIII";
    private static final String GAME_EXE = GAME_FOLDER + "/white_data/prog/win/bin/ffxiiiimg.exe";

    private final FakeStorage storage = new FakeStorage();
    private final GameLibraryTest.FakeFolder privateFolder = new GameLibraryTest.FakeFolder();

    private void gameFilesThere() {
        storage.folders.add(GAME_FOLDER);
        storage.files.put(GAME_EXE, 37_270_016L);
    }

    private void libraryThere() {
        privateFolder.files.put("game/libmain.so", 69_525_304L);
    }

    private Home home() {
        return Home.look(storage, privateFolder, Optional.empty(), NOW, false, LastGame.NOTHING);
    }

    @Test
    void withTheGameFilesAndALibraryItPlays() {
        gameFilesThere();
        libraryThere();
        assertEquals(new Home(Home.Action.PLAY, "Ready to play."), home());
    }

    @Test
    void onAFreshInstallItSetsUp() {
        assertEquals(new Home(Home.Action.SET_UP, "The game isn't on this device yet."), home());
    }

    @Test
    void withAPlaceForTheGameButNoFilesInItItDownloads() {
        storage.folders.add(GAME_FOLDER);
        assertEquals(new Home(Home.Action.DOWNLOAD, "The game's files are missing."), home());
    }

    @Test
    void withTheGameFilesButNoLibraryItBuilds() {
        gameFilesThere();
        assertEquals(new Home(Home.Action.BUILD, "The game's files are here. Next comes the Build for this device."), home());
    }

    @Test
    void aLibraryWithoutGameFilesDoesNotPlay() {
        libraryThere();
        assertEquals(Home.Action.SET_UP, home().next());
        storage.folders.add(GAME_FOLDER);
        assertEquals(Home.Action.DOWNLOAD, home().next());
    }

    @Test
    void anEmptyGameProgramLeftByACutOffDownloadIsMissing() {
        gameFilesThere();
        libraryThere();
        storage.files.put(GAME_EXE, 0L);
        assertEquals(Home.Action.DOWNLOAD, home().next());
    }

    @Test
    void anEmptyLibraryIsBuiltAgain() {
        gameFilesThere();
        privateFolder.files.put("game/libmain.so", 0L);
        assertEquals(Home.Action.BUILD, home().next());
    }

    @Test
    void withSharedStorageAwayItSaysSoInsteadOfPlaying() {
        gameFilesThere();
        libraryThere();
        storage.appFolder = null;
        assertEquals(new Home(Home.Action.SET_UP, "This device's storage can't be reached now."), home());
    }

    @Test
    void aBuildOfThePinnedReleaseIsSimplyReady() {
        gameFilesThere();
        libraryThere();
        assertEquals(new Home(Home.Action.PLAY, "Ready to play."), Home.look(storage, privateFolder, Optional.of(NOW), NOW, false, LastGame.NOTHING));
    }

    @Test
    void anOutOfDateBuildStillPlaysAndSaysSo() {
        gameFilesThere();
        libraryThere();
        assertEquals(new Home(Home.Action.PLAY, "Ready to play. This Build is from an older release (v0.0.42)."),
                Home.look(storage, privateFolder, Optional.of(OLDER), NOW, false, LastGame.NOTHING));
    }

    @Test
    void aBuildWithOtherOptionsStillPlaysAndSaysSo() {
        gameFilesThere();
        libraryThere();
        BuildRecord fast = new BuildRecord("v0.0.43", "toolchain-kit-v0", new BuildOptions(1, false), "a1");
        assertEquals(new Home(Home.Action.PLAY, "Ready to play. The Build options were changed since this Build."),
                Home.look(storage, privateFolder, Optional.of(fast), NOW, false, LastGame.NOTHING));
    }

    @Test
    void whileABuildRunsItSaysThatInstead() {
        gameFilesThere();
        assertEquals(new Home(Home.Action.BUILD, "The Build is running."), Home.look(storage, privateFolder, Optional.empty(), NOW, true, LastGame.NOTHING));
        libraryThere();
        assertEquals(new Home(Home.Action.PLAY, "Ready to play. A new Build is running."),
                Home.look(storage, privateFolder, Optional.of(OLDER), NOW, true, LastGame.NOTHING));
    }

    @Test
    void aBuildsRecordWithoutItsLibraryIsNoGame() {
        gameFilesThere();
        assertEquals(Home.Action.BUILD, Home.look(storage, privateFolder, Optional.of(NOW), NOW, false, LastGame.NOTHING).next());
    }

    @Test
    void afterABadEndingItSaysWhatHappenedAndPlaysAsEver() {
        gameFilesThere();
        libraryThere();
        LastGame crashed = new LastGame(LastGame.Ending.CRASHED, List.of("the last line"));
        assertEquals(new Home(Home.Action.PLAY, "The game crashed.", List.of("the last line")),
                Home.look(storage, privateFolder, Optional.empty(), NOW, false, crashed));
        assertEquals("The game crashed. This Build is from an older release (v0.0.42).",
                Home.look(storage, privateFolder, Optional.of(OLDER), NOW, false, crashed).line());
    }

    @Test
    void afterAQuitOrWhileTheEndingIsNotKnownItIsSimplyReady() {
        gameFilesThere();
        libraryThere();
        for (LastGame.Ending ending : List.of(LastGame.Ending.QUIT, LastGame.Ending.NOT_KNOWN_YET)) {
            assertEquals(new Home(Home.Action.PLAY, "Ready to play."),
                    Home.look(storage, privateFolder, Optional.empty(), NOW, false, new LastGame(ending, List.of())));
        }
    }

    @Test
    void aGameThatIsNoLongerThereSaysOnlyThat() {
        gameFilesThere();
        LastGame crashed = new LastGame(LastGame.Ending.CRASHED, List.of("the last line"));
        assertEquals(new Home(Home.Action.BUILD, "The game's files are here. Next comes the Build for this device."),
                Home.look(storage, privateFolder, Optional.empty(), NOW, false, crashed));
    }

    @Test
    void withTheGameOnACardThatIsOutItSetsUpAndSaysWhere() {
        libraryThere();
        storage.chosenFolder = "/storage/721F-BB8D/FINAL FANTASY XIII";
        storage.allFilesAccess = true;
        assertEquals(new Home(Home.Action.SET_UP, "The game's place can't be reached now: /storage/721F-BB8D/FINAL FANTASY XIII"), home());
    }

    @Test
    void withTheAccessTakenAwayItSaysSoInsteadOfDownloadingAgain() {
        libraryThere();
        storage.chosenFolder = "/storage/721F-BB8D/FINAL FANTASY XIII";
        storage.folders.add(storage.chosenFolder);
        assertEquals(new Home(Home.Action.SET_UP, "WhiteRecomp no longer has the \u201cAll files\u201d access it needs to reach the game."), home());
    }

    /** Beside the next action, which stays as it is. */
    @Test
    void whatTheSavesSyncNeedsIsALineOfItsOwn() {
        for (SyncNeed need : SyncNeed.values()) {
            Home with = home().with(need);
            assertEquals(home().next(), with.next());
            assertEquals(home().line(), with.line());
            assertEquals(need, with.saves());
            assertEquals(need == SyncNeed.NOTHING, with.equals(home())); // (or Home isn't drawn anew)
            assertEquals(need == SyncNeed.NOTHING, need.line.isEmpty());
            assertEquals(need == SyncNeed.NOTHING, need.page == null);
        }
    }
}
