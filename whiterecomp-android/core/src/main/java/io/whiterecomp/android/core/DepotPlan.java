// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.DepotFile.Chunk;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * What is left to download of the game, from Steam's list of its files and what is in its folder. The same plan begins a
 * download, goes on with one and repairs a game.
 *
 * <p>A file that is whole stays. One that isn't is downloaded into a {@code .part} file beside it, and of that only the chunks
 * that aren't in it yet: every chunk is known by its SHA-1, so nothing has to be remembered of a download that was cut short.
 * A damaged file becomes its own {@code .part}, so that only its damaged chunks are fetched.
 *
 * <p>A cutscene left out becomes Upstream's stand-in for it: its first 4 KB, which the Runtime passes over
 * (docs/upstream-touchpoints.md, "Cutscene playback"). One of a language that isn't wanted stays as it is where it has its size, unread, and
 * nothing of it is downloaded: only the Player has originals deleted ({@link Wanted#leave}).
 *
 * <p>The cutscenes that are wanted come last, after all the rest and the game's program, so that the game can be played while they are fetched.
 * Until one is there whole it has its stand-in, made before anything else ({@link Kind#START}).
 *
 * <p>The game's program comes after everything but them, and is put aside as a {@code .part} while anything else but a cutscene is missing: it is
 * what a folder is taken for the game by (GameFiles.java), so a part of the game never looks like all of it.
 *
 * <p>Where smaller cutscenes are wanted, their originals come one by one by {@link #original}, and a part of one stays for that.
 *
 * @param items the files to do, in this order
 * @param total how large the game will be, and {@code need} how much of that is left to download
 */
public record DepotPlan(List<Item> items, long total, long need) {
    static final int STAND_IN_BYTES = Cutscenes.STAND_IN_BYTES;

    /**
     * @param leave the languages whose originals the Player has deleted, and that aren't stand-ins yet
     * @param alone only the cutscenes are looked at, for another choice of them over a whole game; those that have their size count as whole,
     *     unread: a repair is what reads them
     */
    record Wanted(CutsceneChoice cutscenes, Set<Cutscenes.Language> leave, boolean alone) {
        private boolean looksAt(DepotFile file) {
            return !alone || Cutscenes.is(file);
        }

        private boolean original(DepotFile file) {
            return cutscenes.originals().contains(Cutscenes.language(file));
        }

        /** Whether a smaller one is to be made from it (CutsceneConversion). */
        private boolean madeFrom(DepotFile file) {
            return cutscenes.smaller(Cutscenes.language(file)) != null;
        }

        /** Whether what is there under the file's name stays without being read. */
        private boolean stays(DepotFile file, long size) {
            return Cutscenes.is(file) && size == file.size() && (original(file) ? alone : !leave.contains(Cutscenes.language(file)));
        }
    }

    enum Kind {
        /** The file, or what is missing of it. */
        WHOLE,
        /** Only the first 4 KB are wanted. */
        STAND_IN,
        /** The stand-in of a cutscene that is wanted, and its first chunk in its {@code .part}: the rest is another item. */
        START
    }

    /**
     * @param missing the chunks to download; none for a file that only has to get its name back
     * @param aside what is under the file's name now has to become its {@code .part} first
     */
    record Item(DepotFile file, List<Chunk> missing, Kind kind, boolean aside) {
        long need() {
            return kind == Kind.STAND_IN ? STAND_IN_BYTES : missing.stream().mapToLong(Chunk::size).sum();
        }
    }

    /** Whether something is left to do, and all of it is about cutscenes: the game can be played meanwhile. */
    boolean cutscenesAlone() {
        return !items.isEmpty() && items.stream().allMatch(item -> Cutscenes.is(item.file()));
    }

    /** Whether a cutscene is to come whole. */
    boolean bringsCutscenes() {
        return items.stream().anyMatch(item -> item.kind() == Kind.WHOLE && Cutscenes.is(item.file()));
    }

    /** The files found whole since the download began, so that going on with it doesn't read 62 GB again. */
    interface Checked {
        boolean has(DepotFile file, Path there) throws IOException;

        void add(DepotFile file, Path there) throws IOException;
    }

    /** @param read told of the bytes read of files that are there, up to {@link #toRead} */
    static DepotPlan make(List<DepotFile> files, Path folder, Wanted wanted, Checked checked, Sha1.Read read) throws IOException {
        List<Item> items = new ArrayList<>();
        List<Item> cutscenes = new ArrayList<>();
        DepotFile program = null;
        boolean aside = false; // (the program has to be)
        long total = 0;
        for (DepotFile file : files) {
            Path there = path(folder, file);
            if (file.name().equalsIgnoreCase(GameFiles.PROGRAM)) program = file;
            if (!wanted.looksAt(file)) continue;
            long size = size(there);
            boolean cutscene = Cutscenes.is(file);
            if (wanted.stays(file, size)) {
                total += size;
                continue;
            }
            if (cutscene && !wanted.original(file)) {
                total += STAND_IN_BYTES;
                // (a part of the whole one, from before it was left out, goes too)
                if (size != STAND_IN_BYTES || size(part(there)) >= 0 && !wanted.madeFrom(file)) items.add(new Item(file, file.chunks().subList(0, 1), Kind.STAND_IN, false));
                continue;
            }
            total += file.size();
            if (whole(file, there, size, checked, read)) continue;
            Path part = part(there);
            boolean hasPart = size(part) >= 0;
            boolean fromItself = !hasPart && size > 0 && !(cutscene && size == STAND_IN_BYTES);
            List<Chunk> missing = missing(file, hasPart ? part : fromItself ? there : null, read);
            if (!cutscene) {
                items.add(new Item(file, missing, Kind.WHOLE, fromItself));
                aside = true;
                continue;
            }
            if (size != STAND_IN_BYTES) {
                int first = !missing.isEmpty() && missing.get(0).offset() == 0 ? 1 : 0;
                items.add(new Item(file, missing.subList(0, first), Kind.START, fromItself));
                missing = missing.subList(first, missing.size());
            }
            cutscenes.add(new Item(file, missing, Kind.WHOLE, false));
        }
        if (program == null) throw new GameFilesException("Steam's list of the game's files doesn't have its program.");
        DepotFile last = program;
        List<Item> ofProgram = new ArrayList<>(items);
        ofProgram.removeIf(i -> i.file() != last);
        items.removeAll(ofProgram);
        if (ofProgram.isEmpty() && aside) ofProgram.add(new Item(program, Collections.emptyList(), Kind.WHOLE, true));
        items.addAll(ofProgram);
        items.addAll(cutscenes);
        return new DepotPlan(items, total, items.stream().mapToLong(Item::need).sum());
    }

    /** One original of a cutscene and nothing else, which stands in the place of its stand-in once it is whole. */
    static DepotPlan original(List<DepotFile> files, Path folder, Cutscenes.Original original, Sha1.Read read) throws IOException {
        DepotFile file = files.stream().filter(f -> f.name().equalsIgnoreCase(original.name())).findFirst()
                .orElseThrow(() -> new GameFilesException("Steam's list of the game's files doesn't have " + original.fileName() + "."));
        Path there = path(folder, file);
        if (size(there) == file.size()) return new DepotPlan(Collections.emptyList(), file.size(), 0);
        Path part = part(there);
        Item item = new Item(file, missing(file, size(part) >= 0 ? part : null, read), Kind.WHOLE, false);
        return new DepotPlan(Collections.singletonList(item), file.size(), item.need());
    }

    /** How much {@link #make} may read, for its progress: every file that is there, or a part of it. */
    static long toRead(List<DepotFile> files, Path folder, Wanted wanted, Checked checked) throws IOException {
        long sum = 0;
        for (DepotFile file : files) {
            Path there = path(folder, file);
            if (!wanted.looksAt(file) || wanted.stays(file, size(there))) continue;
            if (size(there) == file.size() && !checked.has(file, there)) sum += file.size();
            sum += Math.max(0, size(part(there)));
        }
        return sum;
    }

    /** @throws IOException for a name that leads out of the folder, which nothing of Steam's should have */
    static Path path(Path folder, DepotFile file) throws IOException {
        Path there = folder.resolve(file.name()).normalize();
        if (!there.startsWith(folder) || there.equals(folder)) throw new GameFilesException("Steam's list of the game's files names a place outside its folder.");
        return there;
    }

    static Path part(Path there) {
        return there.resolveSibling(there.getFileName() + ".part");
    }

    private static long size(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.size(file) : -1;
    }

    private static boolean whole(DepotFile file, Path there, long size, Checked checked, Sha1.Read read) throws IOException {
        if (size != file.size()) return false;
        if (size == 0 || checked.has(file, there)) return true;
        if (!Sha1.of(there, read).equals(file.sha1())) return false;
        checked.add(file, there);
        return true;
    }

    private static List<Chunk> missing(DepotFile file, Path source, Sha1.Read read) throws IOException {
        if (source == null) return file.chunks();
        List<Chunk> missing = new ArrayList<>();
        try (FileChannel in = FileChannel.open(source, StandardOpenOption.READ)) {
            for (Chunk chunk : file.chunks()) {
                boolean there = chunk.offset() + chunk.size() <= in.size() && Sha1.of(in, chunk.offset(), chunk.size(), read).equals(chunk.sha1());
                if (!there) missing.add(chunk);
            }
        }
        return missing;
    }
}
