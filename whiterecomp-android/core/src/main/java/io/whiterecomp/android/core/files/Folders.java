// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.files;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

/** Whole folders: listed, measured and deleted. */
public final class Folders {
    private Folders() {}

    /** Everything in {@code folder}, itself included, each folder before what is in it; nothing when it isn't there. */
    public static List<Path> walk(Path folder) throws IOException {
        List<Path> found = new ArrayList<>();
        if (!Files.exists(folder)) return found;
        try (Stream<Path> all = Files.walk(folder)) {
            all.forEach(found::add);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return found;
    }

    /** The files right in {@code folder} whose names end in {@code ending}, by name; none when it isn't there. */
    public static List<Path> list(Path folder, String ending) throws IOException {
        List<Path> found = new ArrayList<>();
        if (!Files.isDirectory(folder)) return found;
        try (Stream<Path> all = Files.list(folder)) {
            all.filter(p -> p.getFileName().toString().endsWith(ending) && Files.isRegularFile(p)).sorted().forEach(found::add);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return found;
    }

    /** How large the files in it are together. */
    public static long bytes(Path folder) throws IOException {
        long sum = 0;
        for (Path p : walk(folder)) {
            if (Files.isRegularFile(p)) sum += Files.size(p);
        }
        return sum;
    }

    /** {@code folder} and those in it, as far as nothing is in them. */
    public static void deleteEmpty(Path folder) throws IOException {
        List<Path> all = walk(folder);
        Collections.reverse(all); // (a folder comes before those in it)
        for (Path p : all) {
            if (!Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) continue;
            try (Stream<Path> in = Files.list(p)) {
                if (in.findAny().isPresent()) continue;
            }
            Files.delete(p);
        }
    }

    public static void delete(Path folder) throws IOException {
        List<Path> all = walk(folder);
        Collections.reverse(all);
        for (Path p : all) Files.delete(p);
    }
}
