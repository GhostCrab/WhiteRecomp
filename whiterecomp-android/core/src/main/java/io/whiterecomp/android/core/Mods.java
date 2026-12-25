// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.mods.ModFiles;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Every Mod the App knows: what each is, whether it is ready and on (Mod.java), and the lines in the Runtime's
 * {@code ff13.cfg} that they need together. The page "Mods" in Settings (app/ModsPane.java) shows them, and Play has the
 * lines written before the game starts.
 */
public final class Mods {
    /** The Mods' own record of what the Player chose, KEY=value lines, in the App's private folder. */
    public interface Store {
        /** The whole text; empty when there is none yet. */
        String read() throws IOException;

        void write(String text) throws IOException;
    }

    private final List<Mod> mods;

    Mods(List<Mod> mods) {
        this.mods = mods;
    }

    /** The App's Mods, in the page's order. A new Mod adds its line here. */
    public static Mods of(OptionsTable.ConfigFile config, ModFolders folders, Store store, RandomizerMod.Guard guard) {
        return new Mods(Arrays.asList(
                new HardMode(config),
                new RandomizerMod(store, guard),
                new ButtonIcons(folders, store)));
    }

    public List<Mod> all() {
        return mods;
    }

    /** The same without a changed set of the game's data. */
    public boolean writeLines(OptionsTable.ConfigFile file) throws IOException {
        return writeLines(file, Optional.empty());
    }

    /** What was just imported is on from now on. */
    public void added(ModImport.Found found) throws IOException {
        for (Mod mod : mods) {
            if (mod instanceof ImportedMod && ((ImportedMod) mod).folder().equals(found.folder())) ((ImportedMod) mod).setOn(true);
        }
    }

    /**
     * Makes ff13.cfg say what the Mods need now: the lines of those that are on, and none for a key of theirs that no Mod's
     * lines have. The changed set of the game's data belongs to no one Mod ({@code mods/ModFiles}), so its folder is given
     * here. Other lines stay as they are, and a file that says it already isn't written.
     *
     * @param set the folder of the set that the next game reads; empty without one that is current
     * @return false when a game runs whose file this isn't the one to write ({@code ConfigFile.gameRuns}): nothing was written
     */
    public boolean writeLines(OptionsTable.ConfigFile file, Optional<Path> set) throws IOException {
        if (file.gameRuns()) return false;
        Set<String> keys = new LinkedHashSet<>();
        Map<String, String> lines = new LinkedHashMap<>();
        for (Mod mod : mods) {
            keys.addAll(mod.keys());
            lines.putAll(mod.lines());
        }
        keys.add(ModFiles.KEY);
        if (set.isPresent()) lines.put(ModFiles.KEY, set.get().toString());
        String before = file.read();
        RuntimeConfig config = new RuntimeConfig(before);
        for (String key : keys) {
            String value = lines.get(key);
            if (value == null) config.remove(key);
            else config.set(key, value);
        }
        if (!config.text().equals(before)) file.write(config.text());
        return true;
    }
}
