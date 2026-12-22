// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;

/**
 * The launch options the App decides, as lines of the Runtime's {@code ff13.cfg} (KEY=value). For now that is one: the
 * graphics driver, Mesa's Turnip unless the file already names one (ADR 0004). {@code XRC_VK_DRIVER=system} in the
 * file is the way back to the phone's own driver, and stays.
 *
 * <p>The Launcher (app/.../LauncherActivity.java) calls this when the Player presses Play, before it starts the game. The Runtime reads the file as
 * it starts, and its in-game menu may write it, so every line already there is kept as it is.
 */
public final class OptionsTable {
    /** The Runtime's {@code ff13.cfg}, as this class needs it; the shell adapts the file in the App's folder. */
    public interface ConfigFile {
        /** The whole file; empty when there is none yet. */
        String read() throws IOException;

        /** Replaces the whole file. */
        void write(String text) throws IOException;
    }

    private static final String DRIVER_KEY = "XRC_VK_DRIVER";
    private static final String DEFAULT_DRIVER = "turnip";

    private OptionsTable() {}

    /** Adds a line for each option {@code config} has no value for; a file with them all isn't written. */
    public static void writeMissingDefaults(ConfigFile config) throws IOException {
        String text = config.read();
        if (hasKey(text, DRIVER_KEY)) {
            return;
        }
        String lineEnd = text.isEmpty() || text.endsWith("\n") ? "" : "\n";
        config.write(text + lineEnd + DRIVER_KEY + "=" + DEFAULT_DRIVER + "\n");
    }

    /** Whether the Runtime would take {@code key} from {@code text}: a line that starts with KEY= (cfg_apply). */
    private static boolean hasKey(String text, String key) {
        for (String line : text.split("\n")) {
            if (line.startsWith(key + "=")) {
                return true;
            }
        }
        return false;
    }
}
