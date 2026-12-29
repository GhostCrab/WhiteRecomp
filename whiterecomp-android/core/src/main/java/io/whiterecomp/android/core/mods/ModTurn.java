// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import java.util.Set;

/**
 * What the Mods' files must not be made beside, in one place: a game (it reads them), a Build and a preparing of shaders (both
 * fill the device's memory and processor), an update of the App (it ends the process), and a repair or move of the game's files
 * (they change what the set is made from), an import or removing of a Mod (likewise). What begins while they are made ends the making between two entries, which leaves
 * nothing half done.
 *
 * <p>And what shuts out, and is shut out by, the adding or removing of a Mod that the Player picked (the core's ModImport): the
 * same things and the making of the set. It goes both ways: nothing of them starts while a Mod is added, and a Mod isn't added
 * beside any of them.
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
        if (busy.importing()) return "a mod is being added";
        return null;
    }

    /**
     * Why the smaller cutscenes can't be taken from a PC now, in a sentence for the Player; null when they can. While they come, a game may be
     * started, which only makes them wait. Nothing else of the Player's starts, as beside an import, but for the making of the Mods' set: a game
     * needs that before it starts, and it reads and writes nothing that a cutscene touches. They share the storage's room alone, which is looked at
     * before each cutscene, and one that finds none left is refused with what is there kept.
     */
    public static String whyNotReceive(Set<Work> running) {
        String why = whyNot(new Busy(running.contains(Work.GAME), running.contains(Work.BUILD), running.contains(Work.SHADERS), running.contains(Work.UPDATE),
                running.contains(Work.GAME_FILES), running.contains(Work.MAKING_THE_SET) || running.contains(Work.IMPORT)));
        return why == null ? null : "The handheld can\u2019t take cutscenes now: " + why + ". Try again after that.";
    }

    /** What can't run beside an import. */
    public enum Work { GAME, BUILD, SHADERS, UPDATE, GAME_FILES, MAKING_THE_SET, IMPORT }

    /** Whether {@code starting} has to wait for one that runs: the import for any of them, and each of them for the import. */
    public static boolean waits(Work starting, Set<Work> running) {
        return starting == Work.IMPORT ? !running.isEmpty() : running.contains(Work.IMPORT);
    }

    /** Why a Mod can't be added or removed now, in a sentence for the Player; null when it can. */
    public static String whyNotImport(Set<Work> running) {
        if (running.contains(Work.GAME)) return "The game is running. Quit it first, then add or remove mods.";
        if (running.contains(Work.BUILD)) return "A Build is running. Add or remove mods after it.";
        if (running.contains(Work.SHADERS)) return "Shaders are being prepared. Add or remove mods after that.";
        if (running.contains(Work.UPDATE)) return "An update of WhiteRecomp is being installed. Add or remove mods after it.";
        if (running.contains(Work.GAME_FILES)) return "The game's files are being moved or downloaded. Add or remove mods after that.";
        if (running.contains(Work.MAKING_THE_SET)) return "Your mods are being made ready. Add or remove mods after that.";
        if (running.contains(Work.IMPORT)) return "A mod is being added or removed. Wait for it to finish.";
        return null;
    }
}
