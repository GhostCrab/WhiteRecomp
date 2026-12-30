// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.EnumSet;
import java.util.Set;

/**
 * The guided setup: its steps in order, and the one the Player is at. That is worked out afresh from what is on the device,
 * never from a remembered step, so setup goes on where it was left after a restart, passes over what is already there, and
 * goes back to a step whose result was deleted. Home's button (Home.java) says the same in one word.
 *
 * <p>On the way to the first game library, Prepare and the Build run while the game downloads, since neither needs its files. The
 * Player is at the Download step then ({@link #now}), and setup shows the Build ({@link #card}) below the download's bar (DownloadBar).
 */
public final class SetupFlow {
    public enum Step {
        WELCOME("Welcome"),
        STORAGE("Storage"),
        STEAM("Steam sign-in"),
        DOWNLOAD("Download"),
        PREPARE("Prepare"),
        BUILD("Build"),
        SHADERS("Shaders"),
        DONE("Done");

        /** The step's name for the Player. */
        public final String label;

        Step(String label) {
            this.label = label;
        }
    }

    /** The game's download, as far as the steps beside it go by it. */
    public enum Download {
        /** None, or it is over. */
        NONE,
        /** It runs and fetches nothing yet: the Player may still be asked about the connection. */
        BEGINS,
        RUNS,
        /** It isn't over and doesn't run: paused, or ended by a problem. */
        STOPPED;

        /** @param stage null until there is something to say */
        public static Download of(GameDownload.Records records, boolean running, GameDownload.Stage stage) {
            if (!GameDownload.unfinished(records).isPresent()) return NONE;
            if (!running) return STOPPED;
            if (stage == GameDownload.Stage.WAITING) return GameDownload.far(records).isPresent() ? RUNS : BEGINS; // (gone on with, it has fetched before)
            return stage == GameDownload.Stage.DOWNLOADING || stage == GameDownload.Stage.GAME_RUNS ? RUNS : BEGINS;
        }
    }

    /**
     * What the steps have brought about so far.
     *
     * @param welcomed the Player has read what setup needs and gone on
     * @param signedIn the App can download from the Player's Steam account
     * @param prepared what a Build needs is unpacked on the device
     * @param library the game library is Built
     * @param shadersDue shaders are to be prepared with it (ShaderTurn): something is missing, and the Player hasn't skipped it
     * @param building Prepare or the Build is asked for and isn't over: it runs, goes on by itself, or says why Prepare can't
     */
    public record Results(boolean welcomed, GameFiles files, boolean signedIn, boolean prepared, boolean library, boolean shadersDue,
            Download download, boolean building) {}

    private SetupFlow() {}

    /** The first step that is still to do. A later result makes the steps that lead to it unnecessary. */
    public static Step now(Results r) {
        boolean placed = r.files().state().placed();
        boolean gameThere = r.files().state() == GameFiles.State.THERE;
        if (!placed) {
            // (a place that can't be reached was chosen once: whoever did that has been welcomed)
            boolean fresh = r.files().state() == GameFiles.State.NO_PLACE_YET || r.files().state() == GameFiles.State.STORAGE_UNAVAILABLE;
            return fresh && !r.welcomed() ? Step.WELCOME : Step.STORAGE;
        }
        if (!gameThere) return r.signedIn() ? Step.DOWNLOAD : Step.STEAM;
        if (!r.library()) return r.prepared() ? Step.BUILD : Step.PREPARE;
        return r.shadersDue() ? Step.SHADERS : Step.DONE;
    }

    /**
     * Whether the Build is asked for along with the Prepare step, as if the Player had pressed the button, and so follows it by
     * itself. Only on the way to the first game library: with one there, a Build waits for a press.
     */
    public static boolean buildsByItself(Results r) {
        return now(r) == Step.PREPARE || besideTheDownload(r) && !r.prepared() && r.download() == Download.RUNS;
    }

    /** Whether Prepare holds back for now: the game's question about a metered connection comes first, and is for both. */
    public static boolean prepareWaits(Results r) {
        return besideTheDownload(r) && r.download() == Download.BEGINS;
    }

    private static boolean besideTheDownload(Results r) {
        return now(r) == Step.DOWNLOAD && !r.library();
    }

    // ---- what setup shows

    /**
     * The step whose content is shown. While the game downloads that is the Build's, as long as it is at work, and one that failed or was cancelled
     * as long as the download needs nobody. Once the game is Built it is the Download step's again, which says what comes next.
     */
    public static Step card(Results r) {
        boolean build = besideTheDownload(r) && r.download() != Download.NONE && (r.building() || r.prepared() && r.download() == Download.RUNS);
        return !build ? now(r) : r.prepared() ? Step.BUILD : Step.PREPARE;
    }

    /** The steps that are under way, or due: two of them beside a download. */
    public static Set<Step> marked(Results r) {
        return EnumSet.of(now(r), card(r));
    }

    /** Whether the step is behind the Player. */
    public static boolean done(Results r, Step step) {
        if (now(r) == Step.DOWNLOAD && step == Step.PREPARE) return r.prepared() || r.library();
        if (now(r) == Step.DOWNLOAD && step == Step.BUILD) return r.library();
        return step.compareTo(now(r)) < 0;
    }

    /**
     * Whether the cutscenes that setup is to go on into may begin (CutsceneConversion.beginInSetup): once the shaders are prepared or skipped, when
     * setup is done and the game can be played. While they are being prepared too, since that is when the App is still in front, from where alone
     * Android lets such work start: it waits for their end then.
     */
    public static boolean cutscenesBegin(Results r, boolean shadersRun) {
        Step now = now(r);
        return now == Step.DONE || now == Step.SHADERS && shadersRun;
    }
}
