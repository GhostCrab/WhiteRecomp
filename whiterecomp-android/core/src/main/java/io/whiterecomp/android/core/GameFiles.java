// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * Whether the game's files are on the device, in the folder where the Runtime looks for them without asking for any
 * permission: {@code FINAL FANTASY XIII} in the App's folder on shared storage (docs/upstream-touchpoints.md, "Game
 * folder search").
 *
 * <p>The folder itself says that a place for the game has been picked: setup makes it before anything is downloaded.
 * The game's program says that the files are there. It is the file the Runtime itself looks for, so Home (Home.java)
 * never offers Play where the Runtime would show its own "game not found" screen.
 */
public final class GameFiles {
    /** The App's folder on shared storage, as this class needs it; the shell adapts {@code getExternalFilesDir()}. */
    public interface Storage {
        /** Whether the folder can be reached now (Android takes shared storage away when it is unmounted). */
        boolean available();

        /** Whether {@code relativePath} is a folder there. */
        boolean hasFolder(String relativePath);

        /** The size in bytes of the regular file at {@code relativePath}, or -1 when there is none. */
        long fileSize(String relativePath);
    }

    /** What is there, from nothing to all of it. */
    enum State { STORAGE_UNAVAILABLE, NO_PLACE_YET, MISSING, THERE }

    static final String FOLDER = "FINAL FANTASY XIII";
    static final String PROGRAM = FOLDER + "/white_data/prog/win/bin/ffxiiiimg.exe";

    private GameFiles() {}

    static State look(Storage storage) {
        if (!storage.available()) {
            return State.STORAGE_UNAVAILABLE;
        }
        if (!storage.hasFolder(FOLDER)) {
            return State.NO_PLACE_YET;
        }
        // (an empty file is what a cut-off copy leaves)
        return storage.fileSize(PROGRAM) > 0 ? State.THERE : State.MISSING;
    }
}
