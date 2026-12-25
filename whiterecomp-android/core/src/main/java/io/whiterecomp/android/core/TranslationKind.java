// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.archive.PackText;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A translation pack in Upstream's format (translation.odin, whose header describes it), told by its {@code translation.txt} at
 * the top of what was picked or one folder down. Beside that file it has {@code text/<kind>/<name>.txt} and, if it likes,
 * {@code files/<path>}; nothing else is taken. Every text file is read through here as it is unpacked, and the lines that the
 * game couldn't show are kept in a note in the pack's folder ({@link Translations#problems}).
 */
final class TranslationKind implements ModKind {
    static final String MANIFEST = "translation.txt";
    /** The App's own note in a pack's folder: what it takes in space, and what of its text can't be shown. */
    static final String NOTE = "whiterecomp-pack.txt";
    /** The room kept for that note. */
    private static final long NOTE_BYTES = 64 << 10;
    private static final int MANIFEST_BYTES = 64 << 10, TEXT_BYTES = 16 << 20;
    /** The most lines the note names. */
    private static final int NAMED = 50;

    private static final String BROKEN = "That translation pack can't be read. Get it again.";

    /** Where the pack's top is in what was picked: "" or "folder/"; null when this is no pack. */
    private static String root(List<ModSource.Item> items) {
        String below = null;
        for (ModSource.Item item : items) {
            String path = item.lower();
            if (path.equals(MANIFEST)) return "";
            if (below == null && path.endsWith("/" + MANIFEST) && path.indexOf('/') == path.lastIndexOf('/')) {
                below = item.path().substring(0, path.indexOf('/') + 1);
            }
        }
        return below;
    }

    /** The pack's path of an item, the folder's name of its first step in lower case; null when the item isn't the pack's. */
    private static String inPack(ModSource.Item item, String root) {
        if (!item.path().startsWith(root)) return null;
        String path = item.path().substring(root.length());
        String low = path.toLowerCase(Locale.ROOT);
        if (low.equals(MANIFEST)) return MANIFEST;
        if (low.startsWith("text/")) return "text/" + path.substring(5);
        if (low.startsWith("files/")) return "files/" + path.substring(6);
        return null;
    }

    @Override
    public ModImport.Found look(ModSource source) throws IOException {
        List<ModSource.Item> items = source.items();
        String root = root(items);
        if (root == null) return null;
        Translations.Manifest manifest = null;
        long bytes = NOTE_BYTES;
        boolean something = false;
        for (ModSource.Item item : items) {
            String path = inPack(item, root);
            if (path == null) continue;
            if (path.equals(MANIFEST)) manifest = Translations.Manifest.read(bytes(source, item, MANIFEST_BYTES));
            else something |= !path.startsWith("text/") || item.lower().endsWith(".txt");
            if (item.bytes() < 0) throw new ModRefused(BROKEN);
            bytes += item.bytes();
        }
        if (manifest == null) throw new ModRefused(BROKEN);
        if (!manifest.game().isEmpty() && !manifest.game().equalsIgnoreCase("FF13")) {
            throw new ModRefused("That translation pack was made for another game (" + manifest.game() + "), not for FINAL FANTASY XIII.");
        }
        if (Translations.suffix(manifest.base()) == null) {
            throw new ModRefused("That translation pack doesn't say which language it replaces. Its translation.txt needs a line such as \u201cbase = english\u201d.");
        }
        if (!something) throw new ModRefused("That translation pack has no text and no files in it.");
        String name = manifest.name().isEmpty() ? root.isEmpty() ? "Translation" : root.substring(0, root.length() - 1) : manifest.name();
        return new ModImport.Found("Translation \u201c" + name + "\u201d", Translations.FOLDER + "/" + folderName(name), bytes, this);
    }

    /**
     * The folder's name for a pack of that name: letters, digits, "-" and "_" alone, in lower case, since the device's shared storage
     * takes no notice of case. A name that loses something by that gets a number made of the whole of it, so that two don't become one.
     */
    static String folderName(String name) {
        String low = name.toLowerCase(Locale.ROOT).replace(' ', '_');
        StringBuilder safe = new StringBuilder();
        for (int i = 0; i < low.length() && safe.length() < 40; i++) {
            char c = low.charAt(i);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '-' || c == '_') safe.append(c);
        }
        if (safe.length() == low.length() && safe.length() > 0) return safe.toString();
        return (safe.length() == 0 ? "pack" : safe.toString()) + "-" + Integer.toHexString(low.hashCode());
    }

    private static byte[] bytes(ModSource source, ModSource.Item item, int most) throws IOException {
        if (item.bytes() > most) throw new ModRefused(BROKEN);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = source.open(item)) {
            byte[] piece = new byte[1 << 16];
            for (int n; (n = in.read(piece)) >= 0; ) {
                out.write(piece, 0, n);
                if (out.size() > most) throw new ModRefused(BROKEN);
            }
        }
        return out.toByteArray();
    }

    @Override
    public void unpack(ModSource source, ModStaging into) throws IOException {
        List<ModSource.Item> items = source.items();
        String root = root(items);
        long all = 0, unshown = 0;
        List<String> named = new ArrayList<>();
        for (ModSource.Item item : items) {
            String path = inPack(item, root);
            if (path == null) continue;
            all += item.bytes();
            if (!path.startsWith("text/") || !item.lower().endsWith(".txt")) {
                try (InputStream in = source.open(item)) {
                    into.write(path, in, item.bytes());
                }
                continue;
            }
            byte[] text = bytes(source, item, TEXT_BYTES);
            into.write(path, text);
            String file = path.substring(5, path.length() - 4);
            for (PackText.Problem problem : PackText.read(text).problems()) {
                unshown++;
                if (named.size() < NAMED) named.add(words(file, problem));
            }
        }
        StringBuilder note = new StringBuilder("bytes=" + all + "\nunshown=" + unshown + "\n");
        for (String line : named) note.append(line).append('\n');
        into.write(NOTE, note.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String words(String file, PackText.Problem problem) {
        String where = file + ", line " + problem.line();
        String words = problem.character().isEmpty() ? where + ": no tab after the ID"
                : where + " (" + problem.id() + "): " + problem.character() + " is not a character the game has";
        words = words.replaceAll("\\p{Cntrl}", " ");
        return words.length() > 200 ? words.substring(0, 200) : words;
    }
}
