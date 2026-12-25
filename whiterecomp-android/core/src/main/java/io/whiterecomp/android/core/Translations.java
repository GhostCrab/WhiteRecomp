// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The translation packs: several can be there, in {@code Mods/translations/<folder>}, and one or none is on. Their import is
 * TranslationKind.java, their text in the game mods/TranslationSource.java, their rows app/TranslationSection.java.
 *
 * <p>The game runs in the language that the chosen pack is based on ({@link #language}): ff13.cfg's XRC_LANGUAGE says it, and the
 * Player's own choice is kept beside it in a line of the App's own, which the Runtime passes over. Both are one write of one file,
 * so there is no moment with the pack's language and no record of the Player's. While that line is there the text option is
 * the pack's (OptionsTable.textSetByTranslation).
 */
public final class Translations implements Mod {
    static final String FOLDER = "translations";
    static final String LANGUAGE = OptionsTable.LANGUAGE_KEY;
    /** "=value" for the line the Player had, "-" for none. */
    static final String BEFORE = "WHITERECOMP_TEXT_BEFORE";
    private static final String CHOICE = "translation"; // (in the Mods' own record)

    /** The languages a pack can be based on, with the game's mark of each in its files' names. */
    private static final Map<String, String> SUFFIXES = new HashMap<>();

    static {
        String[][] all = {{"english", "us"}, {"japanese", "jp"}, {"french", "fr"}, {"german", "gr"}, {"italian", "it"}, {"spanish", "sp"},
                {"koreana", "kr"}, {"tchinese", "ch"}};
        for (String[] one : all) SUFFIXES.put(one[0], one[1]);
    }

    static String suffix(String base) {
        return SUFFIXES.get(base);
    }

    /** What a pack's translation.txt says. */
    record Manifest(String name, String base, String game, String author, String version) {
        static Manifest read(byte[] file) {
            String text = new String(file, StandardCharsets.UTF_8);
            if (text.startsWith("\ufeff")) text = text.substring(1);
            Map<String, String> said = new LinkedHashMap<>();
            for (String line : text.split("\n")) {
                String trimmed = line.trim();
                int equals = trimmed.indexOf('=');
                if (trimmed.startsWith("#") || equals < 0) continue;
                said.put(trimmed.substring(0, equals).trim().toLowerCase(Locale.ROOT), trimmed.substring(equals + 1).trim());
            }
            return new Manifest(said.getOrDefault("name", ""), said.getOrDefault("base", "").toLowerCase(Locale.ROOT),
                    said.getOrDefault("game", ""), said.getOrDefault("author", ""), said.getOrDefault("version", ""));
        }
    }

    /**
     * @param folder its folder among the Mods', "translations/name"
     * @param base the language whose text it replaces, as ff13.cfg names it
     */
    public record Pack(String folder, String name, String author, String version, String base, Path dir) {
        /** The game's mark of that language in its files' names. */
        public String suffix() {
            return Translations.suffix(base);
        }
    }

    private final ModFolders folders;
    private final Mods.Store store;

    public Translations(ModFolders folders, Mods.Store store) {
        this.folders = folders;
        this.store = store;
    }

    @Override
    public String name() {
        return "Translation packs";
    }

    @Override
    public Group group() {
        return Group.FILE;
    }

    @Override
    public String summary() {
        return "Players' translations of the game.";
    }

    @Override
    public Optional<String> needs() throws IOException {
        return packs().isEmpty() ? Optional.of("A translation pack.") : Optional.empty();
    }

    @Override
    public boolean on() throws IOException {
        return chosen().isPresent();
    }

    /** Every pack that is there whole, by name. One that an import left unfinished has a name no pack has. */
    public List<Pack> packs() throws IOException {
        Map<String, Pack> packs = new LinkedHashMap<>();
        for (Path place : folders.all()) {
            Path all = place.resolve(FOLDER);
            if (!Files.isDirectory(all)) continue;
            try (DirectoryStream<Path> in = Files.newDirectoryStream(all)) {
                for (Path dir : in) {
                    String folder = FOLDER + "/" + dir.getFileName();
                    if (!packs.containsKey(folder)) read(folder, dir).ifPresent(pack -> packs.put(folder, pack));
                }
            }
        }
        List<Pack> sorted = new ArrayList<>(packs.values());
        sorted.sort(Comparator.comparing((Pack pack) -> pack.name().toLowerCase(Locale.ROOT)).thenComparing(Pack::folder));
        return sorted;
    }

    private static Optional<Pack> read(String folder, Path dir) throws IOException {
        Path file = dir.resolve(TranslationKind.MANIFEST);
        if (!folder.matches(FOLDER + "/[a-z0-9_-]+") || !Files.isRegularFile(file) || Files.size(file) > 64 << 10) return Optional.empty();
        Manifest said = Manifest.read(Files.readAllBytes(file));
        if (suffix(said.base()) == null) return Optional.empty();
        String name = said.name().isEmpty() ? dir.getFileName().toString() : said.name();
        return Optional.of(new Pack(folder, name, said.author(), said.version(), said.base(), dir));
    }

    /** The one that is on, when it is there. */
    public Optional<Pack> chosen() throws IOException {
        String folder = new RuntimeConfig(store.read()).get(CHOICE);
        if (folder == null) return Optional.empty();
        Optional<Path> dir = folders.find(folder);
        return dir.isPresent() ? read(folder, dir.get()) : Optional.empty();
    }

    /** The storage that the chosen pack is on and that can't be reached now, such as "the SD card"; empty otherwise. */
    public Optional<String> away() throws IOException {
        String folder = new RuntimeConfig(store.read()).get(CHOICE);
        return folder == null || chosen().isPresent() ? Optional.empty() : folders.away(store, folder);
    }

    /** @param folder a pack's ({@link Pack#folder}), or empty for none */
    public void choose(String folder) throws IOException {
        Mods.change(store, record -> {
            if (folder.isEmpty()) record.remove(CHOICE);
            else record.set(CHOICE, folder);
        });
    }

    private List<String> note(Pack pack) throws IOException {
        Path note = pack.dir().resolve(TranslationKind.NOTE);
        return Files.isRegularFile(note) ? Files.readAllLines(note, StandardCharsets.UTF_8) : new ArrayList<>();
    }

    private static long number(List<String> note, String key) {
        for (String line : note) {
            if (line.startsWith(key + "=")) return Long.parseLong(line.substring(key.length() + 1));
        }
        return 0;
    }

    /** What removing it frees. */
    public long bytes(Pack pack) throws IOException {
        return number(note(pack), "bytes");
    }

    /** How many of its lines the game can't show. */
    public long unshown(Pack pack) throws IOException {
        return number(note(pack), "unshown");
    }

    /** Those lines, the first of them. */
    public List<String> problems(Pack pack) throws IOException {
        List<String> note = note(pack);
        return note.size() <= 2 ? new ArrayList<>() : new ArrayList<>(note.subList(2, note.size()));
    }

    /** The chosen pack's language goes into ff13.cfg's text, and with no pack the Player's own line comes back as it was. */
    void language(RuntimeConfig config, boolean played) throws IOException {
        Optional<Pack> pack = played ? chosen() : Optional.empty();
        String before = config.get(BEFORE);
        if (pack.isPresent()) {
            if (before == null) config.set(BEFORE, config.has(LANGUAGE) ? "=" + config.get(LANGUAGE) : "-");
            config.set(LANGUAGE, pack.get().base());
        } else if (before != null) {
            if (before.startsWith("=")) config.set(LANGUAGE, before.substring(1));
            else config.remove(LANGUAGE);
            config.remove(BEFORE);
        }
    }

    /**
     * Puts the Player's language back where a pack's is left without a pack: the App was cut off between the switch and the file, or
     * the pack's storage is gone.
     *
     * @return false when a game runs, whose file this isn't the one to write
     */
    public boolean heal(OptionsTable.ConfigFile file) throws IOException {
        if (file.gameRuns()) return false;
        String text = file.read();
        RuntimeConfig config = new RuntimeConfig(text);
        if (config.has(BEFORE)) language(config, true);
        if (!config.text().equals(text)) file.write(config.text());
        return true;
    }
}
