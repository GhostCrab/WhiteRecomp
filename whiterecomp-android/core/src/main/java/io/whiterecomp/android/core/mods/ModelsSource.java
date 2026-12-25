// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.ModelsMod;
import io.whiterecomp.android.core.archive.GameArchive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** A Mod's finished character models, each in place of the game's file of its path in the archive of the models. */
final class ModelsSource implements ChangeSource {
    private final ModelsMod mod;

    ModelsSource(ModelsMod mod) {
        this.mod = mod;
    }

    @Override
    public String name() {
        return mod.name();
    }

    @Override
    public boolean wanted() throws IOException {
        return mod.on();
    }

    @Override
    public String madeFrom() throws IOException {
        StringBuilder from = new StringBuilder();
        for (Map.Entry<String, Path> file : mod.files().entrySet()) {
            from.append(file.getKey()).append(' ').append(Files.size(file.getValue())).append(' ')
                    .append(Files.getLastModifiedTime(file.getValue()).toMillis()).append(';');
        }
        return from.toString();
    }

    @Override
    public long bytes() throws IOException {
        long bytes = 0;
        for (Path file : mod.files().values()) bytes += Files.size(file);
        return 2 * bytes; // (both voices' archives take them)
    }

    @Override
    public void changes(Archive archive, GameArchive read, Changes changes) throws IOException {
        if (archive.kind() != Archive.Kind.MODELS) return;
        for (Map.Entry<String, Path> file : mod.files().entrySet()) {
            changes.change(file.getKey(), original -> Files.readAllBytes(file.getValue()));
        }
    }
}
