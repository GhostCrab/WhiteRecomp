// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.util.Log;
import io.whiterecomp.android.core.BuildRecord;
import io.whiterecomp.android.core.GameLibrary;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Optional;

/** The core's view of the App's internal private folder ({@code Context.getFilesDir()}), over java.io.File. */
final class AppFolder implements GameLibrary.PrivateFolder {
    private final File root;

    AppFolder(File root) {
        this.root = root;
    }

    @Override
    public String absolutePath(String relativePath) {
        return new File(root, relativePath).getAbsolutePath();
    }

    @Override
    public long fileSize(String relativePath) {
        File f = new File(root, relativePath);
        return f.isFile() ? f.length() : -1;
    }

    /** The last successful Build's record; empty when there is none, or none that can be read. */
    Optional<BuildRecord> lastBuild() {
        File f = new File(root, BuildRecord.PATH);
        if (!f.isFile()) {
            return Optional.empty();
        }
        try {
            return BuildRecord.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the last Build's record can't be read", e);
            return Optional.empty();
        }
    }
}
