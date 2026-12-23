// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Sha1;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

/**
 * The fork's own C files that every Build compiles into the game (whiterecomp-android/game-hooks/), which the App brings along.
 * A newer App may bring others, and a game Built with the old ones is out of date then.
 */
public final class GameHooks {
    private final Map<String, byte[]> files;

    /** @param files each file's content by its name */
    public GameHooks(Map<String, byte[]> files) {
        this.files = new TreeMap<>(files);
    }

    /** Names them all by their content. */
    public String id() {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        files.forEach((name, content) -> {
            byte[] line = (name + " " + Sha1.of(content) + "\n").getBytes(StandardCharsets.UTF_8);
            all.write(line, 0, line.length);
        });
        return Sha1.of(all.toByteArray());
    }

    /** The folder has these files and no others. One that is there already isn't written again, or it would count as changed. */
    void writeInto(Path folder) throws IOException {
        Files.createDirectories(folder);
        for (Path there : Folders.list(folder, "")) {
            if (!files.containsKey(there.getFileName().toString())) Files.delete(there);
        }
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            Path there = folder.resolve(file.getKey());
            if (!Files.exists(there) || !Arrays.equals(Files.readAllBytes(there), file.getValue())) Files.write(there, file.getValue());
        }
    }
}
