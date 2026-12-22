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
 * The last game's marks (the core's GameRun) as a file in the App's private folder: the game's process writes
 * it, the Launcher notes there what the Player has seen and deletes it on Play. A failure is logged and never stops the game.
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

    /** The last game is forgotten, and the next may start (deleting works on a full disk too). */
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
