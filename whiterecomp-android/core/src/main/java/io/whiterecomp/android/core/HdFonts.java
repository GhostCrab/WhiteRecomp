// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * HD Fonts and GUI: the Runtime swaps the game's textures for sharper ones, by their contents, out of {@code XRC_HD_DIR/hd_textures}
 * (its hle_d3d9.c, hdt_*). The folder above, {@code hd}, is where HD Textures will lie too (ticket 65), so only {@code hd_textures} is
 * this Mod's. Whether it is there, and how large, comes from the small marker that the import leaves in it, never from its two thousand
 * files.
 */
public final class HdFonts implements ImportedMod {
    static final String FOLDER = "hd/hd_textures";
    public static final String PAGE = "https://www.nexusmods.com/finalfantasy13/mods/67?tab=files";

    private static final String KEY = "XRC_HD_DIR";
    private static final String OFF = "hd_fonts.off";

    private final ModFolders folders;
    private final Mods.Store store;

    public HdFonts(ModFolders folders, Mods.Store store) {
        this.folders = folders;
        this.store = store;
    }

    @Override
    public String name() {
        return "HD Fonts and GUI";
    }

    @Override
    public String summary() {
        return "Sharper fonts and menus.";
    }

    @Override
    public String folder() {
        return FOLDER;
    }

    @Override
    public String page() {
        return PAGE;
    }

    /** The textures, when their marker and database are there: the import moves them in as one folder. */
    private Optional<Path> textures() {
        return folders.find(FOLDER).filter(f -> Files.isRegularFile(f.resolve(ModImport.MARKER))
                && Files.isRegularFile(f.resolve("hash_database.txt")));
    }

    @Override
    public boolean installed() {
        return textures().isPresent();
    }

    @Override
    public long bytes() throws IOException {
        Optional<Path> textures = textures();
        if (!textures.isPresent()) return 0;
        String marker = new String(Files.readAllBytes(textures.get().resolve(ModImport.MARKER)), StandardCharsets.UTF_8);
        String value = new RuntimeConfig(marker).get("bytes");
        return value == null ? 0 : Long.parseLong(value.trim());
    }

    @Override
    public long partBytes() throws IOException {
        return folders.part(FOLDER);
    }

    @Override
    public Optional<String> needs() {
        return installed() ? Optional.empty() : Optional.of("The file of \u201cHD Fonts and GUI\u201d from Nexus.");
    }

    @Override
    public boolean on() throws IOException {
        return installed() && !new RuntimeConfig(store.read()).has(OFF);
    }

    @Override
    public void setOn(boolean on) throws IOException {
        RuntimeConfig record = new RuntimeConfig(store.read());
        if (on) record.remove(OFF);
        else record.set(OFF, "1");
        store.write(record.text());
    }

    @Override
    public List<String> keys() {
        return Arrays.asList(KEY);
    }

    @Override
    public Map<String, String> lines() throws IOException {
        Optional<Path> textures = textures();
        if (!textures.isPresent() || !on()) return Collections.emptyMap();
        return Collections.singletonMap(KEY, textures.get().getParent().toString());
    }
}
