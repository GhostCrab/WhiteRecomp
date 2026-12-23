// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/**
 * Where the game's files are, and whether they are there. The Player chooses the place in setup's Storage step or in
 * Settings (StorageChoice.java): the folder named in {@code game_dir.txt} in the App's folder on shared storage or,
 * without that file, {@code FINAL FANTASY XIII} beside it, which needs no permission. The Runtime looks in the same two
 * places in the same order (docs/upstream-touchpoints.md, "Game folder search").
 *
 * <p>The folder itself says that a place has been chosen: setup makes it before anything is downloaded. The game's program
 * says that the files are there. It is the file the Runtime itself looks for, so Home (Home.java) never offers Play where
 * the Runtime would show its own "game not found" screen. The Runtime goes on to its other places when the chosen one
 * can't be read; the App doesn't, so that a card that is out never starts another copy of the game unnoticed.
 *
 * @param folder the game's folder, there or not; empty while none can be named
 */
public record GameFiles(State state, String folder) {
    /** The device's storage as this class needs it, by absolute paths. */
    public interface Storage {
        /** The App's folder on shared storage; null while it can't be reached (Android takes it away when it is unmounted). */
        String appFolder();

        /** What {@code game_dir.txt} in that folder says; empty when there is none. */
        String chosenFolder();

        /** Whether the App has Android's "All files" access, without which files outside the App's folder stay hidden. */
        boolean allFilesAccess();

        boolean hasFolder(String path);

        /** The size in bytes of the regular file at {@code path}, or -1 when there is none to be seen. */
        long fileSize(String path);
    }

    public enum State {
        /** Android can't give the App its folder now. */
        STORAGE_UNAVAILABLE,
        /** The Player has chosen nothing yet. */
        NO_PLACE_YET,
        /** The place was chosen, and the App no longer has the access it needs there. */
        NO_ACCESS,
        /** The place was chosen, and it isn't there now: a card that is out, or a folder that was deleted. */
        PLACE_GONE,
        /** The place is there, without the game. */
        MISSING,
        THERE;

        /** Whether the game has a place that can be used now. */
        public boolean placed() {
            return this == MISSING || this == THERE;
        }
    }

    static final String FOLDER = "FINAL FANTASY XIII";
    /** The game's program, inside its folder. */
    static final String PROGRAM = "white_data/prog/win/bin/ffxiiiimg.exe";

    public static GameFiles look(Storage storage) {
        String app = storage.appFolder();
        if (app == null) {
            return new GameFiles(State.STORAGE_UNAVAILABLE, "");
        }
        String chosen = firstLine(storage.chosenFolder());
        String folder = chosen.isEmpty() ? app + "/" + FOLDER : chosen;
        if (needsAccess(storage, folder)) {
            return new GameFiles(State.NO_ACCESS, folder);
        }
        if (!storage.hasFolder(folder)) {
            return new GameFiles(chosen.isEmpty() ? State.NO_PLACE_YET : State.PLACE_GONE, folder);
        }
        return new GameFiles(gameIn(storage, folder) ? State.THERE : State.MISSING, folder);
    }

    /** Whether {@code folder} can't be used before the Player gives the App "All files" access. */
    static boolean needsAccess(Storage storage, String folder) {
        return !storage.allFilesAccess() && !folder.startsWith(storage.appFolder() + "/");
    }

    /** (an empty file is what a cut-off copy leaves) */
    static boolean gameIn(Storage storage, String folder) {
        return storage.fileSize(folder + "/" + PROGRAM) > 0;
    }

    /** The folder {@code game_dir.txt} names, as the Runtime reads it: the first line, less line ends, spaces and slashes at its end. */
    private static String firstLine(String text) {
        int end = text.indexOf('\n');
        if (end < 0) end = text.length();
        while (end > 0 && "\r /".indexOf(text.charAt(end - 1)) >= 0) end--;
        return text.substring(0, end);
    }
}
