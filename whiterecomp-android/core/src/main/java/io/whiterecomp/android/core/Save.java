// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * One of the game's Saves as the Player tells it from others, wherever it lies: its number, what it says about itself, and when it was
 * written. What a file has to be to count as a Save is decided here for the whole App.
 *
 * @param name the file's, in lower case: ff13-00.dat
 * @param writtenAt in milliseconds since 1970. It isn't in the Save: only where the Save lies can say it
 */
public record Save(String name, SaveDescription description, long writtenAt) {
    /** Every Save has this size; a file of another isn't a whole one. */
    public static final int BYTES = 300_600;

    /** The game knows the numbers 00 to 98 (docs/upstream-touchpoints.md). */
    private static final int NUMBERS = 99;

    private static final Pattern NAME = Pattern.compile("ff13-[0-9]{2}\\.dat");

    /** Whether a file of that name is one of the game's Saves. */
    public static boolean isName(String file) {
        return NAME.matcher(file.toLowerCase(Locale.ROOT)).matches();
    }

    /** The name of a Save whose file is called that, whichever case it is in: "FF13-02.DAT" is ff13-02.dat. */
    static String name(String file) {
        return file.toLowerCase(Locale.ROOT);
    }

    /** Every name that the game knows, by number. */
    static List<String> names() {
        List<String> all = new ArrayList<>();
        for (int i = 0; i < NUMBERS; i++) all.add(String.format(Locale.ROOT, "ff13-%02d.dat", i));
        return all;
    }

    /** What the game calls it: its list begins with "Save Data 01", which is ff13-00.dat. */
    public static String title(String name) {
        return String.format(Locale.ROOT, "Save Data %02d", Integer.parseInt(name.substring(5, 7)) + 1);
    }

    public String title() {
        return title(name);
    }

    /** The whole Saves right in {@code folder}, by number, each with its file's time; none when the folder isn't there. */
    public static List<Save> in(Path folder) throws IOException {
        List<Save> found = new ArrayList<>();
        if (!Files.isDirectory(folder)) return found;
        for (Map.Entry<String, Path> file : files(folder).entrySet()) {
            try {
                if (!Files.isRegularFile(file.getValue()) || Files.size(file.getValue()) != BYTES) continue;
                long writtenAt = Files.getLastModifiedTime(file.getValue()).toMillis();
                found.add(new Save(file.getKey(), described(file.getValue()), writtenAt));
            } catch (NoSuchFileException e) {
                // (gone since the folder was read)
            }
        }
        return found;
    }

    /** What the Save in that file says; nothing when the file can't be read, since it is a Save all the same. */
    static SaveDescription described(Path file) {
        try {
            return SaveDescription.of(file);
        } catch (IOException e) {
            return SaveDescription.NONE;
        }
    }

    /** The files right in {@code folder} that are named like Saves, whole or not, by name. */
    static Map<String, Path> files(Path folder) throws IOException {
        Map<String, Path> found = new TreeMap<>();
        try (DirectoryStream<Path> all = Files.newDirectoryStream(folder)) {
            for (Path p : all) {
                if (isName(p.getFileName().toString())) found.put(p.getFileName().toString().toLowerCase(Locale.ROOT), p);
            }
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        }
        return found;
    }
}
