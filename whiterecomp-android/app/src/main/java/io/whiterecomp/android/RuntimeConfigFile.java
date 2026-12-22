// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.OptionsTable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.function.BooleanSupplier;

/**
 * The core's view of the Runtime's ff13.cfg, in the App's folder on shared storage. Read and written as ISO-8859-1, so
 * every byte of a line the App doesn't know comes back the same whatever encoding it was in. The game's menu writes the
 * same file, so it also says whether a game runs.
 */
final class RuntimeConfigFile implements OptionsTable.ConfigFile {
    private final File file;
    private final BooleanSupplier gameRuns;

    RuntimeConfigFile(File appFolder, BooleanSupplier gameRuns) {
        this.gameRuns = gameRuns;
        file = new File(appFolder, "ff13.cfg");
    }

    @Override
    public String read() throws IOException {
        return file.exists() ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.ISO_8859_1) : "";
    }

    /** Through a file beside it, renamed over it in one step: a write cut short leaves the old config whole. */
    @Override
    public void write(String text) throws IOException {
        File whole = new File(file.getPath() + ".new");
        Files.write(whole.toPath(), text.getBytes(StandardCharsets.ISO_8859_1));
        Files.move(whole.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE);
    }

    @Override
    public boolean gameRuns() {
        return gameRuns.getAsBoolean();
    }
}
