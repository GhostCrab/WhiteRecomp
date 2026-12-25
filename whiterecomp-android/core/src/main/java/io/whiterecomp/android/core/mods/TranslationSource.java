// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.Translations;
import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.archive.PackText;
import io.whiterecomp.android.core.archive.Ztr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The chosen translation pack's part of the changed set, as Upstream's launcher makes it (translation_ff13.odin): in the main
 * archive and in every zone's, a file of {@code files/} takes the entry of its path, and the lines of {@code text/<kind>/<name>.txt}
 * go into {@code txtres/<kind>/<name>/txtres_<the base language>.ztr}. What the pack leaves out stays the game's: a line, a file,
 * and a text file of which none of its lines is in the game's or whose layout isn't read (the game has a few such placeholders).
 * The pack's text is read one file at a time, when its turn comes.
 */
public final class TranslationSource implements ChangeSource {
    public static final String NAME = "Translation packs";
    /** What the changes are; a change of them makes the set again. */
    private static final int RULES = 1;

    private final Translations translations;
    /** The pack's text files by "kind/name", and its whole files by their path in the archives; null until looked at. */
    private Map<String, Path> texts, files;

    public TranslationSource(Translations translations) {
        this.translations = translations;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean wanted() throws IOException {
        return translations.chosen().isPresent();
    }

    private Translations.Pack pack() throws IOException {
        Optional<Translations.Pack> pack = translations.chosen();
        if (!pack.isPresent()) throw new IOException("the translation pack is gone");
        return pack.get();
    }

    /** The files under {@code top}, by their paths in it, in a fixed order; none when there is no such folder. */
    private static Map<String, Path> under(Path top) throws IOException {
        Map<String, Path> found = new TreeMap<>();
        if (!Files.isDirectory(top)) return found;
        try (Stream<Path> all = Files.walk(top)) {
            for (Path file : (Iterable<Path>) all.filter(Files::isRegularFile)::iterator) {
                found.put(top.relativize(file).toString().replace('\\', '/'), file);
            }
        }
        return found;
    }

    /** Which pack, and each of its files with its size and date. */
    @Override
    public String madeFrom() throws IOException {
        texts = files = null; // (a making begins here)
        Translations.Pack pack = pack();
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
        for (Map.Entry<String, Path> file : under(pack.dir()).entrySet()) {
            String line = file.getKey() + " " + Files.size(file.getValue()) + " " + Files.getLastModifiedTime(file.getValue()).toMillis() + "\n";
            digest.update(line.getBytes(StandardCharsets.UTF_8));
        }
        StringBuilder sum = new StringBuilder();
        for (byte b : digest.digest()) sum.append(String.format("%02x", b));
        return "rules=" + RULES + " " + pack.folder() + " " + pack.base() + " " + sum;
    }

    @Override
    public long bytes() throws IOException {
        long all = 32L << 20; // (the game's text files with the pack's lines, and the lists)
        for (Path file : under(pack().dir()).values()) all += 2 * Files.size(file);
        return all;
    }

    @Override
    public boolean changesZone(String zone) {
        return true;
    }

    @Override
    public void changes(Archive archive, GameArchive read, Changes changes) throws IOException {
        if (archive.kind() == Archive.Kind.MODELS) return;
        Translations.Pack pack = pack();
        if (texts == null) {
            Map<String, Path> found = new HashMap<>();
            under(pack.dir().resolve("text")).forEach((path, file) -> {
                if (path.toLowerCase(Locale.ROOT).endsWith(".txt")) found.put(path.substring(0, path.length() - 4), file);
            });
            texts = found;
            files = under(pack.dir().resolve("files"));
        }
        String tail = "/txtres_" + pack.suffix() + ".ztr";
        for (GameArchive.Entry entry : read.entries()) {
            String path = entry.path();
            Path whole = files.get(path);
            if (whole != null) {
                changes.change(path, original -> Files.readAllBytes(whole));
                continue;
            }
            if (!path.startsWith("txtres/") || !path.endsWith(tail) || path.length() <= 7 + tail.length()) continue;
            Path lines = texts.get(path.substring(7, path.length() - tail.length()));
            if (lines != null) changes.change(path, original -> translated(original, lines));
        }
    }

    /** The game's text file with the pack's lines; null where it stays as it is. */
    private static byte[] translated(Original original, Path file) throws IOException {
        Map<String, byte[]> lines = PackText.read(Files.readAllBytes(file)).lines();
        if (lines.isEmpty()) return null;
        byte[] game = original.read();
        try {
            Ztr changed = Ztr.decode(game).with(lines);
            return changed == null ? null : changed.encode();
        } catch (IOException e) { // (a layout that isn't read, or more text than such a file holds: the game's own stays)
            return null;
        }
    }
}
