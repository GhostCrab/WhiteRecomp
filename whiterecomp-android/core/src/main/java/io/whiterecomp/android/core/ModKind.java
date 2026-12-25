// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Tells one Mod by what is in the file or folder that the Player picked, never by its name, and unpacks it. Each has a class of its own
 * (ButtonIconsKind.java) and a line in {@link ModImport#KINDS}.
 */
interface ModKind {
    /**
     * @return null when this isn't this Mod
     * @throws ModRefused when it is, and can't be taken
     */
    ModImport.Found look(ModSource source) throws IOException;

    /** What a found one has to hold against the game's own files before it is unpacked. */
    default void check(ModSource source, ModImport.Device device) throws IOException {}

    /** Called before a Mod of this kind takes the place of the one that is there. */
    default void gather(ModFolders folders) throws IOException {}

    /**
     * The folder that may be renamed into the Mod's place as it is, in place of a copy: it holds nothing but what the Mod is made of.
     * Null when there is none.
     */
    default Path movable(ModSource source) throws IOException {
        return null;
    }

    /** Writes the App's records into that folder before it is renamed, as {@link #unpack} would beside its copies. */
    default void record(ModSource source, Path folder) throws IOException {}

    /** Folders of other Mods that what was picked takes the place of, on every storage but the one it goes to. */
    default java.util.List<String> replaces(ModSource source) throws IOException {
        return java.util.Collections.emptyList();
    }

    /** What {@link #record} writes, by name, to be taken out again where the folder can't be moved after all. */
    default java.util.List<String> records() {
        return java.util.Collections.emptyList();
    }

    /** Writes what the Mod is to have into its new folder. */
    void unpack(ModSource source, ModStaging into) throws IOException;
}
