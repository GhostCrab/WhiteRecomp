// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): Home's state from a fake device, for each state and for the odd ones.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HomeTest {
    private static final String GAME_FOLDER = "FINAL FANTASY XIII";
    private static final String GAME_EXE = "FINAL FANTASY XIII/white_data/prog/win/bin/ffxiiiimg.exe";

    /** The App's folder on shared storage, in memory. */
    static final class FakeStorage implements GameFiles.Storage {
        boolean available = true;
        final Set<String> folders = new HashSet<>();
        final Map<String, Long> files = new HashMap<>();

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public boolean hasFolder(String relativePath) {
            return available && folders.contains(relativePath);
        }

        @Override
        public long fileSize(String relativePath) {
            return available ? files.getOrDefault(relativePath, -1L) : -1;
        }
    }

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
        return Home.look(storage, privateFolder, Optional.empty(), LastGame.NOTHING);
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
        storage.available = false;
        assertEquals(new Home(Home.Action.SET_UP, "This device's storage can't be reached now."), home());
    }

    @Test
    void aBuildOfThePinnedReleaseIsSimplyReady() {
        gameFilesThere();
        libraryThere();
        BuildRecord current = new BuildRecord(UpstreamRelease.PINNED.tag());
        assertEquals(new Home(Home.Action.PLAY, "Ready to play."), Home.look(storage, privateFolder, Optional.of(current), LastGame.NOTHING));
    }

    @Test
    void anOutOfDateBuildStillPlaysAndSaysSo() {
        gameFilesThere();
        libraryThere();
        assertEquals(new Home(Home.Action.PLAY, "Ready to play. This Build is from an older release (v0.0.42)."),
                Home.look(storage, privateFolder, Optional.of(new BuildRecord("v0.0.42")), LastGame.NOTHING));
    }

    @Test
    void aBuildsRecordWithoutItsLibraryIsNoGame() {
        gameFilesThere();
        BuildRecord current = new BuildRecord(UpstreamRelease.PINNED.tag());
        assertEquals(Home.Action.BUILD, Home.look(storage, privateFolder, Optional.of(current), LastGame.NOTHING).next());
    }

    @Test
    void afterABadEndingItSaysWhatHappenedAndPlaysAsEver() {
        gameFilesThere();
        libraryThere();
        LastGame crashed = new LastGame(LastGame.Ending.CRASHED, List.of("the last line"));
        assertEquals(new Home(Home.Action.PLAY, "The game crashed.", List.of("the last line")),
                Home.look(storage, privateFolder, Optional.empty(), crashed));
        assertEquals("The game crashed. This Build is from an older release (v0.0.42).",
                Home.look(storage, privateFolder, Optional.of(new BuildRecord("v0.0.42")), crashed).line());
    }

    @Test
    void afterAQuitOrWhileTheEndingIsNotKnownItIsSimplyReady() {
        gameFilesThere();
        libraryThere();
        for (LastGame.Ending ending : List.of(LastGame.Ending.QUIT, LastGame.Ending.NOT_KNOWN_YET)) {
            assertEquals(new Home(Home.Action.PLAY, "Ready to play."),
                    Home.look(storage, privateFolder, Optional.empty(), new LastGame(ending, List.of())));
        }
    }

    @Test
    void aGameThatIsNoLongerThereSaysOnlyThat() {
        gameFilesThere();
        LastGame crashed = new LastGame(LastGame.Ending.CRASHED, List.of("the last line"));
        assertEquals(new Home(Home.Action.BUILD, "The game's files are here. Next comes the Build for this device."),
                Home.look(storage, privateFolder, Optional.empty(), crashed));
    }
}
