// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;
import io.whiterecomp.android.core.files.Streams;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** A Build's log, to read and to share. It names the App, the device and the game's files, and nothing about the Player. */
final class BuildLog {
    /** A longer one doesn't fit into what Android hands from app to app. Its end is what counts. */
    private static final int MOST = 200_000;

    private BuildLog() {}

    /** The log's end; empty when there is none, or none that can be read. */
    static String end(Path log, int most) {
        if (!Files.exists(log)) return "";
        try (InputStream in = Files.newInputStream(log)) {
            Streams.skipExactly(in, Math.max(0, Files.size(log) - most));
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            Streams.copyAll(in, all);
            return new String(all.toByteArray(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Build's log can't be read", e);
            return "";
        }
    }

    /** Android asks which app takes it. */
    static void share(Activity a, Path log) {
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "WhiteRecomp Build log").putExtra(Intent.EXTRA_TEXT, end(log, MOST));
        a.startActivity(Intent.createChooser(send, "Share the Build's log"));
    }
}
