// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.Optional;

/**
 * A Mod whose files the Player gives the App (ModImport): it has a switch, can be removed, and has a page of its own on Nexus. The Mods
 * page shows all of them alike (app/ImportedModSection.java).
 */
public interface ImportedMod extends Mod {
    /** Its folder's name among the Mods' (ModFolders.java), which is what {@link ModImport.Found#folder} says. */
    String folder();

    @Override
    default Group group() {
        return Group.FILE;
    }

    /** What it costs while it is on, for its page; empty where nothing measurable was found. */
    default String cost() {
        return "";
    }

    /** Its page on Nexus. */
    String page();

    boolean installed();

    /** What removing it frees. */
    long bytes() throws IOException;

    /** What of it is there already from an import that didn't finish, and goes on with the same file. */
    default long partBytes() throws IOException {
        return 0;
    }

    void setOn(boolean on) throws IOException;

    /** The storage that its files are on and that can't be reached now, such as "the SD card"; empty otherwise. */
    default Optional<String> away() throws IOException {
        return Optional.empty();
    }
}
