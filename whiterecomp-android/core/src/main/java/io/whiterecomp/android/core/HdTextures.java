// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * HD Textures: the archives that Upstream's launcher made on a PC (white_data_hd: sys/, zone/), which the Runtime reads in place of the
 * game's own out of {@code XRC_HD_DIR} (its hle_kernel32_io.c, hd_overlay). The game's own files stay as they are.
 *
 * <p>Where they lie, in {@code Mods} on a storage (ModFolders.java). The Runtime takes every file of that folder that the game asks for, and HD
 * Fonts and GUI lies there too ({@code hd/hd_textures}, HdFonts.java), so what is off must not lie at its name:
 *
 * <pre>
 *   hd/textures/         what the import moved in, whole or not there: its record, and sys/ and zone/ while the Mod is off
 *   hd/sys/, hd/zone/    the two while it is on
 *   hd/hd_textures.aside HD Fonts and GUI while it is off and HD Textures on, which names the folder above for both
 * </pre>
 *
 * {@link #settle} moves them to what is chosen: each move is a rename, and it is made before ff13.cfg names the folder, so one that was cut
 * between two of them is mended before a game can read it.
 */
public final class HdTextures implements ImportedMod {
    static final String FOLDER = "hd/textures";
    public static final String PAGE = "https://www.nexusmods.com/finalfantasy13/mods/17?tab=files";
    /** The folder a Player may put the launcher's folder into, at the top of a storage, to have it offered. */
    public static final String OFFERED = "WhiteRecomp Mods";
    /** Upstream's launcher's own marker, written last by it. */
    static final String MARKER = "whiterecomp_hd.txt";
    /** The App's record of what it took, inside {@link #FOLDER}. */
    static final String INFO = "info.txt";
    private static final String KEY = "XRC_HD_DIR";
    private static final String OFF = "hd_textures.off";
    private static final String[] PARTS = {"sys", "zone"};
    private static final String ASIDE = ".aside";

    private final ModFolders folders;
    private final Mods.Store store;
    private final HdFonts fonts;

    public HdTextures(ModFolders folders, Mods.Store store, HdFonts fonts) {
        this.folders = folders;
        this.store = store;
        this.fonts = fonts;
        fonts.settled = this;
    }

    @Override
    public String name() {
        return "HD Textures";
    }

    @Override
    public Group group() {
        return Group.PC;
    }

    @Override
    public String summary() {
        return "A sharper world. About 12.5 GB.";
    }

    /** (measured on the Retroid Pocket Nova, the two together: tickets 60 and 65) */
    @Override
    public String cost() {
        return "HD Textures and HD Fonts and GUI together take about 400 MB more memory, and a save loads a second or two longer.";
    }

    @Override
    public String folder() {
        return FOLDER;
    }

    @Override
    public String page() {
        return PAGE;
    }

    /** The first storage that has them whole. */
    private Optional<Path> installedIn() {
        return folders.find(FOLDER).filter(f -> Files.isRegularFile(f.resolve(ModImport.MARKER)) && Files.isRegularFile(f.resolve(INFO)));
    }

    @Override
    public boolean installed() {
        return installedIn().isPresent();
    }

    private String info(String key) throws IOException {
        Optional<Path> in = installedIn();
        if (!in.isPresent()) return null;
        String value = new RuntimeConfig(new String(Files.readAllBytes(in.get().resolve(INFO)), StandardCharsets.UTF_8)).get(key);
        return value == null ? null : value.trim();
    }

    @Override
    public long bytes() throws IOException {
        String bytes = info("bytes");
        return bytes == null ? 0 : Long.parseLong(bytes);
    }

    @Override
    public Optional<String> away() throws IOException {
        return installed() ? Optional.empty() : folders.away(store, FOLDER);
    }

    @Override
    public long partBytes() throws IOException {
        return folders.part(FOLDER);
    }

    @Override
    public Optional<String> needs() {
        return installed() ? Optional.empty() : Optional.of("The folder of HD Textures that Upstream's launcher made on a PC.");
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
        settle();
    }

    @Override
    public List<String> keys() {
        return Arrays.asList(KEY);
    }

    /** The folder above {@code textures}: what the Runtime is given. */
    @Override
    public Map<String, String> lines() throws IOException {
        return on() ? Collections.singletonMap(KEY, installedIn().get().getParent().toString()) : Collections.emptyMap();
    }

    /** Where the game is to read {@code rel} (under white_data) while the Mod is on; empty when it has no copy of it. */
    public Optional<Path> copy(String rel) {
        try {
            if (!on() || !(rel.startsWith("sys/") || rel.startsWith("zone/"))) return Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
        Path textures = installedIn().get();
        for (Path at : new Path[] {textures.getParent().resolve(rel), textures.resolve(rel)}) {
            if (Files.isRegularFile(at)) return Optional.of(at);
        }
        return Optional.empty();
    }

    /**
     * Puts every file at the name that the choices ask for, on every storage. Only renames, and the removal of what belongs to nothing.
     */
    @Override
    public void settle() throws IOException {
        Path used = on() ? installedIn().get() : null;
        for (Path place : folders.all()) {
            Path hd = place.resolve("hd"), textures = place.resolve(FOLDER);
            boolean whole = Files.isRegularFile(textures.resolve(ModImport.MARKER));
            if (whole) takeFonts(textures, hd);
            for (String part : PARTS) {
                Path out = hd.resolve(part), in = textures.resolve(part);
                if (textures.equals(used)) {
                    if (Files.isDirectory(in)) replace(in, out);
                } else if (whole) {
                    if (Files.isDirectory(out)) replace(out, in);
                } else if (Files.isDirectory(out)) {
                    Folders.delete(out); // (of no installed Mod: never in use)
                }
            }
            aside(hd, textures.equals(used) && !fonts.chosen());
        }
    }

    private static void replace(Path from, Path to) throws IOException {
        if (Files.isDirectory(to)) Folders.delete(to);
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
    }

    /** HD Fonts and GUI that came in the same folder goes to its own place, over what was there. */
    private static void takeFonts(Path textures, Path hd) throws IOException {
        Path brought = textures.resolve(HdFonts.NAME);
        if (!Files.isDirectory(brought)) return;
        Path there = hd.resolve(HdFonts.NAME);
        replace(brought, there);
    }

    private static void aside(Path hd, boolean aside) throws IOException {
        Path there = hd.resolve(HdFonts.NAME), away = hd.resolve(HdFonts.NAME + ASIDE);
        if (!Files.isDirectory(away)) {
            if (aside && Files.isDirectory(there)) Files.move(there, away, StandardCopyOption.ATOMIC_MOVE);
        } else if (Files.isDirectory(there)) {
            Folders.delete(away); // (the one at the name is newer: it was imported since)
            if (aside) Files.move(there, away, StandardCopyOption.ATOMIC_MOVE);
        } else if (!aside) {
            Files.move(away, there, StandardCopyOption.ATOMIC_MOVE);
        }
    }

    /**
     * Brings sys and zone back into {@code textures} on every storage, so that a removal or an import again takes the folder whole. A cut
     * here leaves what {@link #settle} puts right.
     */
    static void gather(ModFolders folders) throws IOException {
        for (Path place : folders.all()) {
            Path textures = place.resolve(FOLDER);
            if (!Files.isDirectory(textures)) continue;
            for (String part : PARTS) {
                Path out = place.resolve("hd").resolve(part);
                if (Files.isDirectory(out)) replace(out, textures.resolve(part));
            }
        }
    }

    /** Which voices they were made for, "u" (English) or "c" (Japanese); null without an install. */
    public String region() throws IOException {
        return info("region");
    }

    /** Whether the folder that was added last brought HD Fonts and GUI with it. */
    boolean broughtFonts() throws IOException {
        return "1".equals(info("fonts"));
    }

    /** The voices that the game plays with: "c" (Japanese) when it has no English set, or ff13.cfg asks for them. */
    public static String gameVoice(OptionsTable.ConfigFile file, Path game) throws IOException {
        if (game != null && !Files.isRegularFile(game.resolve("white_data/sys/filelistu.win32.bin"))) return "c";
        RuntimeConfig config = new RuntimeConfig(file.read());
        String voice = config.get("XRC_VOICE");
        if (voice != null) {
            voice = voice.trim();
            if (voice.equals("japanese") || voice.equals("jp")) return "c";
            if (voice.equals("english") || voice.equals("en")) return "u";
        }
        return config.argument("-VoiceJPMode") != null ? "c" : "u";
    }

    /** What the page has to warn of; empty when nothing. */
    public Optional<String> warning(OptionsTable.ConfigFile file, Path game) throws IOException {
        String region = region();
        if (region == null) return Optional.empty();
        // (the Runtime has one folder for both: they lie apart after the game moved to another storage between the two imports)
        String fontsAt = fonts.lines().get(KEY);
        if (on() && fontsAt != null && !fontsAt.equals(lines().get(KEY))) {
            return Optional.of("HD Fonts and GUI is on the other storage, where the game doesn't find it beside these. Remove HD Fonts and GUI, "
                    + "and add it again.");
        }
        if (region.equals(gameVoice(file, game))) return Optional.empty();
        return Optional.of(region.equals("u")
                ? "Made for English voices, and the game now has Japanese ones: it shows its own textures. Make them on the PC for Japanese voices, or choose English voices in the Options."
                : "Made for Japanese voices, and the game now has English ones: it shows its own textures. Make them on the PC for English voices, or choose Japanese voices in the Options.");
    }

    /** The launcher's folders that a Player put into {@link #OFFERED} at one of these storages' tops, as far as Android shows them. */
    public static Optional<Path> offered(List<Path> tops) {
        for (Path top : tops) {
            Path dir = top.resolve(OFFERED);
            if (Files.isRegularFile(dir.resolve(MARKER))) return Optional.of(dir);
            List<Path> inside = new ArrayList<>();
            try (DirectoryStream<Path> in = Files.newDirectoryStream(dir, Files::isDirectory)) {
                in.forEach(inside::add);
            } catch (IOException e) {
                continue; // (there is none, or Android doesn't show it)
            }
            Collections.sort(inside);
            for (Path folder : inside) {
                if (Files.isRegularFile(folder.resolve(MARKER))) return Optional.of(folder);
            }
        }
        return Optional.empty();
    }
}
