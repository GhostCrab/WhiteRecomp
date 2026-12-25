// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import io.whiterecomp.android.core.files.Folders;

/**
 * HD Models+ or Body Sculpting: finished character models made on a PC (CharacterModels.java). They reach the game through the changed
 * set of its data ({@code mods/ModelsSource}), so the Mod has no line of its own in ff13.cfg.
 */
public final class ModelsMod implements ImportedMod {
    /** The App's record inside the Mod's folder. */
    static final String INFO = "info.txt";
    /** Where the folder of HD Models+ holds Body Sculpting's that came with it, until {@link #settle} moves it to its own place. */
    static final String BROUGHT = "sculpt.brought";

    public static final String HD_MODELS_PAGE = "https://www.nexusmods.com/finalfantasy13/mods/11?tab=files";
    public static final String SCULPT_PAGE = "https://www.nexusmods.com/finalfantasy13/mods/19?tab=files";

    private final CharacterModels.Kind kind;
    private final ModFolders folders;
    private final Mods.Store store;

    public ModelsMod(CharacterModels.Kind kind, ModFolders folders, Mods.Store store) {
        this.kind = kind;
        this.folders = folders;
        this.store = store;
    }

    public CharacterModels.Kind kind() {
        return kind;
    }

    @Override
    public String name() {
        return kind.label;
    }

    @Override
    public Group group() {
        return Group.PC;
    }

    @Override
    public String summary() {
        return kind == CharacterModels.Kind.HD_MODELS ? "Finer or other characters." : "Other body shapes.";
    }

    @Override
    public String folder() {
        return kind.folder;
    }

    @Override
    public String page() {
        return kind == CharacterModels.Kind.HD_MODELS ? HD_MODELS_PAGE : SCULPT_PAGE;
    }

    private Optional<Path> installedIn() {
        return folders.find(kind.folder).filter(f -> Files.isRegularFile(f.resolve(ModImport.MARKER)) && Files.isRegularFile(f.resolve(INFO)));
    }

    @Override
    public boolean installed() {
        return installedIn().isPresent();
    }

    private List<String> info() throws IOException {
        Optional<Path> in = installedIn();
        return in.isPresent() ? Files.readAllLines(in.get().resolve(INFO), StandardCharsets.UTF_8) : Collections.emptyList();
    }

    private String value(String key) throws IOException {
        for (String line : info()) if (line.startsWith(key + "=")) return line.substring(key.length() + 1);
        return null;
    }

    /** The characters it has models of, as "Lightning, Hope"; empty without an install. */
    public String characters() throws IOException {
        String characters = value("characters");
        return characters == null ? "" : characters;
    }

    @Override
    public long bytes() throws IOException {
        String bytes = value("bytes");
        return bytes == null ? 0 : Long.parseLong(bytes);
    }

    @Override
    public long partBytes() throws IOException {
        return folders.part(kind.folder);
    }

    @Override
    public Optional<String> needs() {
        return installed() ? Optional.empty() : Optional.of("The finished models that Upstream's launcher made on a PC.");
    }

    private String off() {
        return kind.folder + ".off";
    }

    @Override
    public boolean on() throws IOException {
        return installed() && !new RuntimeConfig(store.read()).has(off());
    }

    @Override
    public void setOn(boolean on) throws IOException {
        RuntimeConfig record = new RuntimeConfig(store.read());
        if (on) record.remove(off());
        else record.set(off(), "1");
        store.write(record.text());
    }

    /** The finished files, by their paths in the game's archive of the models; empty without an install. */
    public Map<String, Path> files() throws IOException {
        Optional<Path> in = installedIn();
        if (!in.isPresent()) return Collections.emptyMap();
        Map<String, Path> files = new LinkedHashMap<>();
        for (String line : info()) {
            if (!line.startsWith("trb ")) continue;
            String path = line.substring(line.indexOf(' ', 4) + 1);
            for (String file : new String[] {path, path.substring(0, path.length() - "trb".length()) + "imgb"}) {
                if (CharacterModels.isModel(file)) files.put(file, in.get().resolve(file));
            }
        }
        return files;
    }

    /** Its models as the shaders see them: each .trb with the sum of its content, told when it was added. */
    public List<GameCombinations.Model> models() throws IOException {
        Optional<Path> in = installedIn();
        if (!in.isPresent()) return Collections.emptyList();
        List<GameCombinations.Model> models = new ArrayList<>();
        for (String line : info()) {
            String[] parts = line.split(" ", 3);
            if (parts.length == 3 && parts[0].equals("trb")) models.add(new GameCombinations.Model(parts[1], in.get().resolve(parts[2])));
        }
        return models;
    }

    /** Body Sculpting that came in one folder with HD Models+ goes to its own place, over what was there. */
    @Override
    public void settle() throws IOException {
        if (kind != CharacterModels.Kind.HD_MODELS) return;
        for (Path place : folders.all()) {
            Path brought = place.resolve(kind.folder).resolve(BROUGHT);
            if (!Files.isRegularFile(brought.resolve(INFO))) continue;
            Path there = place.resolve(CharacterModels.Kind.SCULPT.folder);
            if (Files.exists(there)) Folders.delete(there);
            Files.move(brought, there, StandardCopyOption.ATOMIC_MOVE);
        }
    }

    /** Whether the folder that is added now brought Body Sculpting, before {@link #settle} moved it. */
    boolean broughtSculpt() {
        return installedIn().filter(f -> Files.isRegularFile(f.resolve(BROUGHT).resolve(INFO))).isPresent();
    }
}
