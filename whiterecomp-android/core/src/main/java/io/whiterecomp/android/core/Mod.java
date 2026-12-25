// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One Mod, as the Mods page shows it. Each has a class of its own (HardMode.java) and a line in {@link Mods#of}.
 */
public interface Mod {
    /** What a Mod asks of the Player before it can be used, which is how the page groups them, in this order. */
    enum Group {
        READY("Ready to use"), FILE("From a file you add"), PC("Made on your PC");

        public final String label;

        Group(String label) {
            this.label = label;
        }
    }

    default Group group() {
        return Group.READY;
    }

    String name();

    /** What it does, in a sentence. */
    String summary();

    /** What it still needs from the Player before it can be on; empty when it needs nothing. */
    default Optional<String> needs() throws IOException {
        return Optional.empty();
    }

    /** Whether the next game has it. */
    boolean on() throws IOException;

    /**
     * The keys of ff13.cfg that this Mod's {@link #lines} can name. While no Mod's lines have one of them, its line is taken
     * out of the file, so that a Mod switched off leaves the file as it was.
     */
    default List<String> keys() {
        return Collections.emptyList();
    }

    /**
     * Puts the Mod's files where the choices ask for them, before ff13.cfg is written: only quick work, and a throw leaves no line of
     * its keys in the file.
     */
    default void settle() throws IOException {}

    /** The lines that ff13.cfg is to have for it now: none while it is off. Two Mods that share a key give the same value. */
    default Map<String, String> lines() throws IOException {
        return Collections.emptyMap();
    }
}
