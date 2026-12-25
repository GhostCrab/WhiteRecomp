// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.files;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
        for (Path p : all) {
            before.run();
            Files.deleteIfExists(p);
        }
    }

    /** What a folder that goes is renamed to. It is never taken for anything again: only deleted. */
    public static final String GONE = ".gone";

    /**
     * Deletes it, renamed first: one cut off leaves nothing under a name that is looked for, so no half of it is ever taken for
     * the whole. What is left under the other name goes with the next look ({@code ModImport.sweep}).
     */
    public static void discard(Path folder) throws IOException {
        Path gone = renameGone(folder);
        if (gone != null) delete(gone);
    }

    /** The first half of {@link #discard}: the folder under its new name, or null when there was none. */
    public static synchronized Path renameGone(Path folder) throws IOException {
        if (!Files.exists(folder)) return null;
        Path gone = folder.resolveSibling(folder.getFileName() + GONE);
        delete(gone); // (what was cut off the last time)
        move(folder, gone);
        return gone;
    }

    /**
     * Run before each file is deleted and before each rename that a Mod's files go through: a test ends the process there
     * (ModCutTest). Nothing in the App.
     */
    public static volatile Runnable before = () -> {};

    /** A rename, in one step. */
    public static void move(Path from, Path to) throws IOException {
        before.run();
        Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
    }

    /** One file, or a folder that is empty, where it is there. */
    public static void deleteFile(Path file) throws IOException {
        before.run();
        Files.deleteIfExists(file);
    }
}
