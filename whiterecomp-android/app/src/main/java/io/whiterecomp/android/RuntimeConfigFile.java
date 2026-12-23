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
 * every byte of a line the App doesn't know comes back the same whatever encoding it was in. One process of the App writes it
 * at a time: the Launcher's while no game runs, and the game's own, for the Dock, while one does. So it also says whether a
 * game runs that this isn't the process of.
 */
final class RuntimeConfigFile implements OptionsTable.ConfigFile {
    private final File file; // (null while the App's folder on shared storage can't be reached: nothing can be read or written then)
    private final BooleanSupplier gameRuns;

    /** @param appFolder may be null, as getExternalFilesDir gives it */
    RuntimeConfigFile(File appFolder, BooleanSupplier gameRuns) {
        this.gameRuns = gameRuns;
        file = appFolder == null ? null : new File(appFolder, "ff13.cfg");
    }

    private void needFolder() throws IOException {
        if (file == null) throw new IOException("the App's folder on shared storage isn't there now");
    }

    @Override
    public String read() throws IOException {
        needFolder();
        return file.exists() ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.ISO_8859_1) : "";
    }

    /** Through a file beside it, renamed over it in one step: a write cut short leaves the old config whole. */
    @Override
    public void write(String text) throws IOException {
        needFolder();
        File whole = new File(file.getPath() + ".new");
        Files.write(whole.toPath(), text.getBytes(StandardCharsets.ISO_8859_1));
        Files.move(whole.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE);
    }

    @Override
    public boolean gameRuns() {
        return gameRuns.getAsBoolean();
    }
}
