// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.util.Optional;

/**
 * What the Launcher's Home shows: the next action, which its one big button does, and a sentence saying why.
 *
 * <p>Decided afresh from what is on the device each time Home comes forward (app/.../LauncherActivity.java), never
 * from a remembered step, so files deleted or put there by other means are seen. Play comes only when the game files
 * and a game library are both there: with either missing, the game could only fail to start or ask for storage access.
 *
 * @param next what the button does
 * @param line what is there or missing, in a sentence for the Player
 */
public record Home(Action next, String line) {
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

    /**
     * Looks at the device.
     *
     * @param lastBuild the last successful Build's record; empty when there is none, as for a library that adb put there
     */
    public static Home look(GameFiles.Storage storage, GameLibrary.PrivateFolder privateFolder, Optional<BuildRecord> lastBuild) {
        switch (GameFiles.look(storage)) {
            case STORAGE_UNAVAILABLE:
                return new Home(Action.SET_UP, "This device's storage can't be reached now.");
            case NO_PLACE_YET:
                return new Home(Action.SET_UP, "The game isn't on this device yet.");
            case MISSING:
                return new Home(Action.DOWNLOAD, "The game's files are missing.");
            case THERE:
                break;
        }
        if (!GameLibrary.find(privateFolder).isPresent()) {
            return new Home(Action.BUILD, "The game's files are here. Next comes the Build for this device.");
        }
        // (an out-of-date game still plays: a Build takes minutes and may need a download, and the Player may be offline)
        String outOfDate = lastBuild.map(BuildRecord::upstreamTag)
                .filter(tag -> !tag.equals(UpstreamRelease.PINNED.tag()))
                .map(tag -> " This Build is from an older release (" + tag + ").")
                .orElse("");
        return new Home(Action.PLAY, "Ready to play." + outOfDate);
    }
}
