// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.GameFiles;
import java.io.File;

/** The core's view of the App's folder on shared storage ({@code Context.getExternalFilesDir(null)}). */
final class SharedFolder implements GameFiles.Storage {
    private final File root;

    /** @param root null when Android can't give the folder now */
    SharedFolder(File root) {
        this.root = root;
    }

    @Override
    public boolean available() {
        return root != null;
    }

    @Override
    public boolean hasFolder(String relativePath) {
        return root != null && new File(root, relativePath).isDirectory();
    }

    @Override
    public long fileSize(String relativePath) {
        if (root == null) {
            return -1;
        }
        File f = new File(root, relativePath);
        return f.isFile() ? f.length() : -1;
    }
}
