// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;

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

    /** Writes what the Mod is to have into its new folder. */
    void unpack(ModSource source, ModStaging into) throws IOException;
}
