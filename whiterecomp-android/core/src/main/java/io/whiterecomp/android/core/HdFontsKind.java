// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * "HD Fonts and GUI" (Nexus, FINAL FANTASY XIII, mod 67): a RAR archive, or what was unpacked of it, told by the database of the
 * textures it replaces, {@code hd_textures/hash_database.txt}. Only what lies in that {@code hd_textures} is taken: the archive also
 * holds a Windows library and its readme. A folder that Upstream's launcher made HD Textures in is told by its own marker
 * and belongs to another Mod.
 */
final class HdFontsKind implements ModKind {
    private static final String DATABASE = "hash_database.txt";

    @Override
    public ModImport.Found look(ModSource source) throws IOException {
        if (source.items().stream().anyMatch(i -> i.named("whiterecomp_hd.txt"))) return null;
        Map<ModSource.Item, String> wanted = wanted(source);
        if (wanted.isEmpty()) return null;
        long bytes = 0;
        // (the handheld's storage takes two names that differ in case for one, and can't have a file where a folder is)
        Set<String> names = new HashSet<>(), folders = new HashSet<>();
        for (Map.Entry<ModSource.Item, String> file : wanted.entrySet()) {
            String low = file.getValue().toLowerCase(java.util.Locale.ROOT);
            if (!ModSource.safe(file.getValue()) || file.getKey().bytes() < 0 || !names.add(low)) throw unsafe();
            for (int at = low.indexOf('/'); at >= 0; at = low.indexOf('/', at + 1)) folders.add(low.substring(0, at));
            bytes += file.getKey().bytes();
            if (bytes < 0) throw unsafe();
        }
        for (String folder : folders) {
            if (names.contains(folder)) throw unsafe();
        }
        return new ModImport.Found("HD Fonts and GUI", HdFonts.FOLDER, bytes, this, ModStaging.version(wanted), 0);
    }

    private static ModRefused unsafe() {
        return new ModRefused("That mod has names that can't be kept apart on this device. It was left alone.");
    }

    /** Each file under the textures' folder, with its name from there. */
    static Map<ModSource.Item, String> wanted(ModSource source) throws IOException {
        // (the shallowest database: a folder above may hold other things)
        Optional<ModSource.Item> database = source.items().stream()
                .filter(i -> i.named(DATABASE) && (i.path().length() == DATABASE.length() || i.lower().endsWith("hd_textures/" + DATABASE)))
                .min(java.util.Comparator.comparingInt(i -> i.path().length()));
        Map<ModSource.Item, String> wanted = new LinkedHashMap<>();
        if (!database.isPresent()) return wanted;
        String top = database.get().path().substring(0, database.get().path().length() - DATABASE.length());
        for (ModSource.Item item : source.items()) {
            // (in any case: the storage, like the PC the mod was made on, takes two spellings of a folder for one)
            if (item.path().regionMatches(true, 0, top, 0, top.length())) wanted.put(item, item.path().substring(top.length()));
        }
        return wanted;
    }

    @Override
    public void unpack(ModSource source, ModStaging into) throws IOException {
        into.copy(source, wanted(source));
    }
}
