// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

/**
 * What the Mods' files must not be made beside, in one place: a game (it reads them), a Build and a preparing of shaders (both
 * fill the device's memory and processor), an update of the App (it ends the process), and a repair or move of the game's files
 * (they change what the set is made from), an import or removing of a Mod (likewise). What begins while they are made ends the making between two entries, which leaves
 * nothing half done.
 */
public final class ModTurn {
    public record Busy(boolean game, boolean build, boolean shaders, boolean update, boolean gameFiles, boolean importing) {}

    private ModTurn() {}

    /** Why they can't be made now, in words for the Player; null when they can. */
    public static String whyNot(Busy busy) {
        if (busy.game()) return "the game is running";
        if (busy.build()) return "a Build is running";
        if (busy.shaders()) return "shaders are being prepared";
        if (busy.update()) return "the App is being updated";
        if (busy.gameFiles()) return "the game's files are being moved or downloaded";
        if (busy.importing()) return "a Mod is being added or removed";
        return null;
    }
}
