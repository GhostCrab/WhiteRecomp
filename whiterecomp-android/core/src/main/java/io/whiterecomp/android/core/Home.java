// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * What the Launcher's Home shows: the next action, which its one big button does, and a sentence saying why.
 *
 * <p>Decided afresh from what is on the device each time Home comes forward (app/.../LauncherActivity.java), never
 * from a remembered step, so files deleted or put there by other means are seen. Play comes only when the game files
 * and a game library are both there: with either missing, the game could only fail to start or ask for storage access.
 * After a game that ended badly (LastGame.java) the sentence says what happened; the button is Play as ever.
 *
 * @param next what the button does
 * @param line what is there or missing, or how the last game ended, in a sentence for the Player
 * @param log lines about a bad ending to read, oldest first; empty when there are none
 * @param saves what the saves' sync needs the Player for, in a line of its own
 * @param cutscenes how many of the cutscenes are ready, while some are missing, in a line of its own; empty for none (CutscenesLine)
 */
public record Home(Action next, String line, List<String> log, SyncNeed saves, String cutscenes) {
    /** The button's four states, in the order a new Player meets them. */
    public enum Action {
        SET_UP("Set up"),
        DOWNLOAD("Download"),
        BUILD("Build"),
        PLAY("Play");

        /** The words on the button. */
        public final String label;

        Action(String label) {
            this.label = label;
        }
    }

    Home(Action next, String line) {
        this(next, line, Collections.emptyList());
    }

    Home(Action next, String line, List<String> log) {
        this(next, line, log, SyncNeed.NOTHING, "");
    }

    /** The same with that line about the saves. */
    public Home with(SyncNeed saves) {
        return new Home(next, line, log, saves, cutscenes);
    }

    /** The same with that line about the cutscenes, once the game can be played: before that the way there is what counts. */
    public Home withCutscenes(Optional<CutscenesLine> line) {
        return next == Action.PLAY && line.isPresent() ? new Home(next, this.line, log, saves, line.get().text()) : this;
    }

    /** The same, saying that the Player skipped shaders that are still to be prepared (ShaderTurn), and where to do it. */
    public Home shadersWait() {
        return saying("Some shaders aren't prepared yet: Settings, Shaders.");
    }

    public Home shadersBeingPrepared() {
        return saying("Shaders are being prepared: Play shows how far they are.");
    }

    private Home saying(String more) {
        return next == Action.PLAY ? new Home(next, line + " " + more, log, saves, cutscenes) : this;
    }

    /**
     * Looks at the device.
     *
     * @param lastBuild the last successful Build's record; empty when there is none, as for a library that adb put there
     * @param now what a Build would be made from now
     * @param building whether a Build runs
     */
    public static Home look(GameFiles.Storage storage, GameLibrary.PrivateFolder privateFolder, Optional<BuildRecord> lastBuild, BuildRecord now, boolean building,
            LastGame lastGame) {
        GameFiles files = GameFiles.look(storage);
        switch (files.state()) {
            case STORAGE_UNAVAILABLE:
                return new Home(Action.SET_UP, "This device's storage can't be reached now.");
            case NO_PLACE_YET:
                return new Home(Action.SET_UP, "The game isn't on this device yet.");
            case NO_ACCESS:
                return new Home(Action.SET_UP, "WhiteRecomp no longer has the \u201cAll files\u201d access it needs to reach the game.");
            case PLACE_GONE:
                return new Home(Action.SET_UP, "The game's place can't be reached now: " + files.folder());
            case MISSING:
                return new Home(Action.DOWNLOAD, "The game's files are missing.");
            case THERE:
                break;
        }
        if (!GameLibrary.find(privateFolder).isPresent()) {
            return new Home(Action.BUILD, building ? "The Build is running." : "The game's files are here. Next comes the Build for this device.");
        }
        // (an out-of-date game still plays: a Build takes minutes and may need a download, and the Player may be offline)
        String outOfDate = building ? " A new Build is running." : lastBuild.map(b -> b.outOfDate(now)).filter(why -> !why.isEmpty()).map(why -> " " + why).orElse("");
        if (lastGame.ending().bad()) {
            return new Home(Action.PLAY, lastGame.ending().sentence + outOfDate, lastGame.log());
        }
        return new Home(Action.PLAY, "Ready to play." + outOfDate);
    }
}
