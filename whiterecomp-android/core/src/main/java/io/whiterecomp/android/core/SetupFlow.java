// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * The guided setup: its steps in order, and the one the Player is at. That is worked out afresh from what is on the device,
 * never from a remembered step, so setup goes on where it was left after a restart, passes over what is already there, and
 * goes back to a step whose result was deleted. Home's button (Home.java) says the same in one word.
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

    /**
     * What the steps have brought about so far.
     *
     * @param welcomed the Player has read what setup needs and gone on
     * @param signedIn the App can download from the Player's Steam account
     * @param prepared what a Build needs is unpacked on the device
     * @param library the game library is Built
     * @param shadersDue shaders are to be prepared with it (ShaderTurn): something is missing, and the Player hasn't skipped it
     */
    public record Results(boolean welcomed, GameFiles files, boolean signedIn, boolean prepared, boolean library, boolean shadersDue) {}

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
        return now(r) == Step.PREPARE;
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
