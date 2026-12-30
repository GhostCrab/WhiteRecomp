// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what the bar at the top of the Launcher says of the game's download in each of its states (DownloadBar, DownloadSpeed), and where it is.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.GameDownload.Far;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.SetupFlow.Step;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DownloadBarTest {
    private static final long GB = 1_000_000_000L;
    private static final String GAME = "cutscenes=yes\nstate=RUNNING\nfar=5000000000 62150000000\n";
    private static final String CUTSCENES = "cutscenes=yes\nstate=RUNNING\nonly cutscenes left=yes\nfar=20000000000 62150000000\n";

    private final DownloadDevice device = new DownloadDevice(Path.of("."));
    private final DownloadSpeed speed = new DownloadSpeed();

    private DownloadBar bar(String record, DownloadBar.Run run) {
        device.record = record;
        return DownloadBar.of(device, run, speed).orElseThrow();
    }

    private static DownloadBar.Run running(Stage stage) {
        return new DownloadBar.Run(true, stage, 0, 0, "");
    }

    @Test
    void itShowsTheWholeDownloadAndWhichPartIsUnderWay() {
        speed.at(0, 30 * GB);
        speed.at(10_000, 30 * GB + 200_000_000); // (20 MB in a second)
        DownloadBar.Run now = new DownloadBar.Run(true, Stage.DOWNLOADING, 31 * GB, 62_150_000_000L, "");
        assertEquals(new DownloadBar("Downloading the cutscenes", "31 GB of 62 GB, 49 %, about 26 min left", new Far(31 * GB, 62_150_000_000L)), bar(CUTSCENES, now));
        assertEquals("Downloading the game", bar(GAME, now).what());
        assertEquals("Downloading the cutscenes: finishing", bar(CUTSCENES, new DownloadBar.Run(true, Stage.DOWNLOADING, 62, 62, "")).what());
    }

    /** With what was there when it was last known. */
    @Test
    void itSaysWhyNothingIsFetchedNow() {
        DownloadBar.Run still = new DownloadBar.Run(false, null, 0, 0, "");
        assertEquals(new DownloadBar("The download of the cutscenes is paused", "20 GB of 62 GB, 32 %", new Far(20 * GB, 62_150_000_000L)),
                bar(CUTSCENES.replace("RUNNING", "PAUSED"), still));
        assertEquals("The download of the cutscenes waits: Steam can't be reached now", bar(CUTSCENES, running(Stage.WAITING)).what());
        assertEquals("The download of the cutscenes waits for your answer: this connection is metered", bar(CUTSCENES, running(Stage.METERED)).what());
        assertEquals("The download of the cutscenes waits until the game has ended", bar(CUTSCENES, running(Stage.GAME_RUNS)).what());
        DownloadBar stopped = bar(CUTSCENES, new DownloadBar.Run(false, null, 0, 0, "No room."));
        assertEquals("The download of the cutscenes stopped: No room.", stopped.what());
        assertEquals("20 GB of 62 GB, 32 %", bar(CUTSCENES, running(Stage.METERED)).figures());
        assertEquals("Downloading the game: checking what is here", bar(GAME, running(Stage.CHECKING)).what());
        assertEquals("Downloading the game: connecting to Steam", bar(GAME, running(null)).what());
    }

    @Test
    void beforeSteamHasSaidHowMuchItIsThereAreNoFigures() {
        DownloadBar bar = bar("cutscenes=yes\nstate=RUNNING\n", running(Stage.CONNECTING));
        assertEquals("", bar.figures());
        assertNull(bar.far());
    }

    @Test
    void thereIsNoneOnceItIsDone() {
        device.record = "cutscenes=yes\nstate=DONE\n";
        assertEquals(Optional.empty(), DownloadBar.of(device, running(null), speed));
        device.record = "";
        assertEquals(Optional.empty(), DownloadBar.of(device, running(null), speed));
    }

    @Test
    void itIsOnHomeAndOnEveryStepAfterTheDownload() {
        for (Step step : Step.values()) {
            assertEquals(step == Step.PREPARE || step == Step.BUILD || step == Step.SHADERS || step == Step.DONE, DownloadBar.isOn(LauncherPage.Kind.SETUP, step), step.label);
        }
        assertTrue(DownloadBar.isOn(LauncherPage.Kind.HOME, Step.DOWNLOAD));
        assertFalse(DownloadBar.isOn(LauncherPage.Kind.SETTINGS, Step.DONE));
    }

    @Test
    void aDownloadThatStandsStillSaysNothingOfItsTime() {
        assertEquals("", speed.left(GB));
        speed.at(0, 0);
        speed.at(5000, 5 * 20_000_000);
        assertEquals("20 MB/s", speed.speed());
        assertEquals("about 1 h 24 min left", speed.left(100 * GB));
        speed.at(10_000, 5 * 20_000_000);
        assertEquals("", speed.left(GB));
        speed.forget();
        assertEquals("", speed.speed());
    }
}
