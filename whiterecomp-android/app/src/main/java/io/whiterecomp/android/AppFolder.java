// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.GameLibrary;
import java.io.File;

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
}
