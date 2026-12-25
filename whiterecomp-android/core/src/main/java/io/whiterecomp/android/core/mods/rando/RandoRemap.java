// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * A step that points entries of the region's archive at other entries' data: the game reads another file's bytes under the
 * first one's name, and nothing is copied. Music and Encounters. They yield to every change of a table or file.
 */
interface RandoRemap {
    /** The region's archive: its paths, and the entries as the game has them. */
    interface Entries {
        Set<String> paths();

        /** The table at {@code path}, or null when there is none it reads. */
        Wpd table(String path) throws IOException;
    }

    boolean wanted(RandoChoices choices);

    /**
     * @param points gets, for each path to be changed, the path whose data it gets instead
     * @param moved the list of what moved where
     */
    void remap(Entries entries, RandoChoices choices, Map<String, String> points, StringBuilder moved) throws IOException;
}
