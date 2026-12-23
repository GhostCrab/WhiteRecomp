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

/**
 * What is left to download of the game, from Steam's list of its files and what is in its folder. The same plan begins a
 * download, goes on with one and repairs a game.
 *
 * <p>A file that is whole stays. One that isn't is downloaded into a {@code .part} file beside it, and of that only the chunks
 * that aren't in it yet: every chunk is known by its SHA-1, so nothing has to be remembered of a download that was cut short.
 * A damaged file becomes its own {@code .part}, so that only its damaged chunks are fetched.
 *
 * <p>A cutscene left out becomes Upstream's stand-in for it: its first 4 KB, which the Runtime passes over
 * (docs/upstream-touchpoints.md, "Cutscene playback"). One that is whole already stays, whatever was chosen.
 *
 * <p>The game's program comes last, and is put aside as a {@code .part} while anything else but a cutscene is missing: it is what
 * a folder is taken for the game by (GameFiles.java), so a part of the game never looks like all of it.
 *
 * @param items the files to do, in this order
 * @param total how large the game will be, and {@code need} how much of that is left to download
 */
public record DepotPlan(List<Item> items, long total, long need) {
    static final String CUTSCENES = "white_data/movie/";
    static final int STAND_IN_BYTES = 4096;
    /** A cutscene file this small is one of the game's own placeholders, and no larger than a stand-in would have to be. */
    private static final long CUTSCENE_FROM = 1 << 20;

    /**
     * @param missing the chunks to download; none for a file that only has to get its name back
     * @param standIn only the first 4 KB are wanted
     * @param aside what is under the file's name now has to become its {@code .part} first
     */
    record Item(DepotFile file, List<Chunk> missing, boolean standIn, boolean aside) {
        long need() {
            return standIn ? STAND_IN_BYTES : missing.stream().mapToLong(Chunk::size).sum();
        }
    }

    /** The files found whole since the download began, so that going on with it doesn't read 62 GB again. */
    interface Checked {
        boolean has(DepotFile file, Path there) throws IOException;

        void add(DepotFile file, Path there) throws IOException;
    }

    /** @param read told of the bytes read of files that are there, up to {@link #toRead} */
    static DepotPlan make(List<DepotFile> files, Path folder, boolean cutscenes, Checked checked, Sha1.Read read) throws IOException {
        List<Item> items = new ArrayList<>();
        DepotFile program = null;
        boolean aside = false; // (the program has to be)
        long total = 0;
        for (DepotFile file : files) {
            Path there = path(folder, file);
            long size = size(there);
            boolean cutscene = cutscene(file);
            if (file.name().equalsIgnoreCase(GameFiles.PROGRAM)) program = file;
            if (cutscene && !cutscenes && size != file.size()) {
                total += STAND_IN_BYTES;
                // (a part of the whole one, from before it was left out, goes too)
                if (size != STAND_IN_BYTES || size(part(there)) >= 0) items.add(new Item(file, file.chunks().subList(0, 1), true, false));
                continue;
            }
            total += file.size();
            if (whole(file, there, size, checked, read)) continue;
            Path part = part(there);
            boolean hasPart = size(part) >= 0;
            boolean fromItself = !hasPart && size > 0 && !(cutscene && size == STAND_IN_BYTES);
            items.add(new Item(file, missing(file, hasPart ? part : fromItself ? there : null, read), false, fromItself));
            if (!cutscene) aside = true;
        }
        if (program == null) throw new GameFilesException("Steam's list of the game's files doesn't have its program.");
        DepotFile last = program;
        List<Item> ofProgram = new ArrayList<>(items);
        ofProgram.removeIf(i -> i.file() != last);
        items.removeAll(ofProgram);
        if (ofProgram.isEmpty() && aside) ofProgram.add(new Item(program, Collections.emptyList(), false, true));
        items.addAll(ofProgram);
        return new DepotPlan(items, total, items.stream().mapToLong(Item::need).sum());
    }

    /** How much {@link #make} may read, for its progress: every file that is there, or a part of it. */
    static long toRead(List<DepotFile> files, Path folder, Checked checked) throws IOException {
        long sum = 0;
        for (DepotFile file : files) {
            Path there = path(folder, file);
            if (size(there) == file.size() && !checked.has(file, there)) sum += file.size();
            sum += Math.max(0, size(part(there)));
        }
        return sum;
    }

    static boolean cutscene(DepotFile file) {
        String name = file.name().toLowerCase(java.util.Locale.ROOT);
        return name.startsWith(CUTSCENES) && name.endsWith(".wmp") && file.size() > CUTSCENE_FROM;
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
