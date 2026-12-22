// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import io.whiterecomp.android.core.GameRun;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * The last game's marks (the core's GameRun) as a file in the App's private folder: the Launcher deletes it on
 * Play, the game's process adds to it. A failure is logged and never stops the game.
 */
final class GameRunFile {
    private final File file;

    GameRunFile(File privateFolder) {
        file = new File(privateFolder, GameRun.PATH);
    }

    /** The marks; empty when there are none, or none that can be read. */
    String read() {
        try {
            return file.exists() ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the last game's marks can't be read", e);
            return "";
        }
    }

    /** Play: the last game's marks go, so that the next may start (deleting works on a full disk too). */
    void delete() {
        if (file.exists() && !file.delete()) Log.w(LauncherActivity.TAG, "the last game's marks can't be deleted");
    }

    void add(String mark) {
        try (FileOutputStream out = new FileOutputStream(file, true)) {
            out.write(mark.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's mark can't be written: " + mark.trim(), e);
        }
    }
}
