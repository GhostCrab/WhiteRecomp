// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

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

    private static final Object RECORD = new Object();

    /** The record in that file. One that is there and can't be read throws: it isn't the same as one with nothing in it. */
    public static Store fileStore(Path file) {
        return new Store() {
            @Override
            public String read() throws IOException {
                try {
                    return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                } catch (NoSuchFileException e) {
                    return "";
                }
            }

            /** Through a file beside it, renamed over it in one step; no text deletes it. */
            @Override
            public void write(String text) throws IOException {
                if (text.isEmpty()) {
                    Files.deleteIfExists(file);
                    return;
                }
                Path whole = file.resolveSibling(file.getFileName() + ".new");
                Files.write(whole, text.getBytes(StandardCharsets.UTF_8));
                Files.move(whole, file, StandardCopyOption.ATOMIC_MOVE);
            }
        };
    }

    /**
     * Every change of the record: read, changed and written under one lock, so that of two made at once, on whatever threads, both
     * stay.
     */
    static void change(Store store, Consumer<RuntimeConfig> change) throws IOException {
        synchronized (RECORD) {
            RuntimeConfig record = new RuntimeConfig(store.read());
            change.accept(record);
            store.write(record.text());
        }
    }

    private final List<Mod> mods;
    private final Store store; // (null in a test that imports nothing)

    Mods(List<Mod> mods) {
        this(mods, null);
    }

    private Mods(List<Mod> mods, Store store) {
        this.mods = mods;
        this.store = store;
    }

    /** A Mod was removed: where it was isn't kept. */
    public void removed(String folder) throws IOException {
        keepPlace(folder, null);
    }

    private void keepPlace(String folder, Path at) throws IOException {
        change(store, record -> {
            if (at == null) record.remove(ModFolders.atKey(folder));
            else record.set(ModFolders.atKey(folder), at.toString());
        });
    }

    /** The App's Mods, in the page's order. A new Mod adds its line here. */
    public static Mods of(OptionsTable.ConfigFile config, ModFolders folders, Store store, RandomizerMod.Guard guard) {
        HdFonts fonts = new HdFonts(folders, store);
        return new Mods(Arrays.asList(
                new HardMode(config),
                new RandomizerMod(store, guard),
                new ButtonIcons(folders, store),
                fonts,
                new Translations(folders, store),
                new HdTextures(folders, store, fonts),
                new ModelsMod(CharacterModels.Kind.HD_MODELS, folders, store),
                new ModelsMod(CharacterModels.Kind.SCULPT, folders, store)), store);
    }

    public List<Mod> all() {
        return mods;
    }

    /** Those of one group, in the page's order. */
    public List<Mod> in(Mod.Group group) {
        return mods.stream().filter(mod -> mod.group() == group).collect(Collectors.toList());
    }

    /** The same without a changed set of the game's data. */
    public boolean writeLines(OptionsTable.ConfigFile file) throws IOException {
        return writeLines(file, Optional.empty());
    }

    /** The same for one whose files the Player has in a folder on this device. */
    public String added(ModImport.Found found) throws IOException {
        return added(found, false);
    }

    /**
     * What was just imported is on from now on.
     *
     * @param received a PC sent it: there is no folder of the Player's to say something of
     * @return what there is to say about it beyond that; empty for nothing
     */
    public String added(ModImport.Found found, boolean received) throws IOException {
        if (found.at() != null) keepPlace(found.folder(), found.at());
        for (Mod mod : mods) {
            if (mod instanceof ImportedMod && ((ImportedMod) mod).folder().equals(found.folder())) ((ImportedMod) mod).setOn(true);
            if (mod instanceof ModelsMod && ((ModelsMod) mod).folder().equals(found.folder())) {
                ModelsMod models = (ModelsMod) mod;
                if (models.broughtSculpt()) {
                    models.settle();
                    for (Mod other : mods) {
                        if (other instanceof ModelsMod && ((ModelsMod) other).kind() == CharacterModels.Kind.SCULPT) ((ModelsMod) other).setOn(true);
                    }
                }
                return found.about();
            }
            if (mod instanceof HdTextures && found.folder().equals(HdTextures.FOLDER)) {
                String came = "";
                if (((HdTextures) mod).broughtFonts()) {
                    for (Mod other : mods) if (other instanceof HdFonts) ((HdFonts) other).setOn(true);
                    came = "HD Fonts and GUI came with them and is on too.";
                }
                if (received) return came;
                return (came + (found.moves() ? " Your folder was moved into WhiteRecomp: nothing is left to delete."
                        : " The folder you added them from stays, and takes its space until you delete it.")).trim();
            }
            if (mod instanceof Translations && found.folder().startsWith(Translations.FOLDER + "/")) {
                Translations translations = (Translations) mod;
                translations.choose(found.folder());
                Optional<Translations.Pack> pack = translations.chosen();
                long unshown = pack.isPresent() ? translations.unshown(pack.get()) : 0;
                if (unshown > 0) {
                    return (unshown == 1 ? "1 line of it can't be shown by the game and stays as the game has it."
                            : unshown + " lines of it can't be shown by the game and stay as the game has them.") + " The pack's page names them.";
                }
            }
        }
        return "";
    }

    /**
     * The lines for a game that is about to start. A failure to write them lets it start as before, except with the Randomizer on,
     * or when that can't be told: a game without it would write into the run's Saves.
     *
     * @param failed told what went wrong, for the log
     * @return false when the game mustn't start unasked: the Randomizer isn't left out, and ff13.cfg doesn't name the set
     */
    public boolean writeLinesForPlay(OptionsTable.ConfigFile file, Optional<Path> set, Set<String> without, Consumer<IOException> failed) {
        try {
            writeLines(file, set, without);
            return true;
        } catch (IOException e) {
            failed.accept(e);
        }
        if (!RandomizerMod.isOn(store)) return true;
        boolean left = without.contains(Randomizer.NAME);
        try {
            RuntimeConfig config = new RuntimeConfig(file.read());
            String named = set.map(Path::toString).orElse(null);
            if (!left) return named != null && named.equals(config.get(ModFiles.KEY));
            // (left out: the set of an earlier start mustn't stay named)
            if (named == null) config.remove(ModFiles.KEY);
            else config.set(ModFiles.KEY, named);
            if (!config.text().equals(file.read())) file.write(config.text());
        } catch (IOException e) {
            failed.accept(e);
            return left; // (the Player chose to play without it)
        }
        return true;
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
        return writeLines(file, set, Collections.emptySet());
    }

    /**
     * The same for a game that plays without some Mods that change the game's data: without the translation pack, its language
     * is left out too.
     *
     * @param without their names ({@code mods/ChangeSource.name})
     */
    public boolean writeLines(OptionsTable.ConfigFile file, Optional<Path> set, Set<String> without) throws IOException {
        if (file.gameRuns()) return false;
        Set<String> keys = new LinkedHashSet<>();
        Map<String, String> lines = new LinkedHashMap<>();
        // (a Mod whose files can't be put where they belong gives no line: the game then reads nothing half there)
        IOException unsettled = null;
        Set<String> withheld = new LinkedHashSet<>();
        for (Mod mod : mods) {
            try {
                mod.settle();
            } catch (IOException e) {
                unsettled = e;
                withheld.addAll(mod.keys());
            }
        }
        for (Mod mod : mods) {
            keys.addAll(mod.keys());
            lines.putAll(mod.lines());
        }
        lines.keySet().removeAll(withheld);
        keys.add(ModFiles.KEY);
        if (set.isPresent()) lines.put(ModFiles.KEY, set.get().toString());
        String before = file.read();
        RuntimeConfig config = new RuntimeConfig(before);
        for (String key : keys) {
            String value = lines.get(key);
            if (value == null) config.remove(key);
            else config.set(key, value);
        }
        // (the text's language isn't a line of a Mod's own: off, the Player's line comes back)
        for (Mod mod : mods) {
            if (mod instanceof Translations) ((Translations) mod).language(config, !without.contains(mod.name()));
        }
        if (!config.text().equals(before)) file.write(config.text());
        if (unsettled != null) throw unsettled;
        return true;
    }
}
