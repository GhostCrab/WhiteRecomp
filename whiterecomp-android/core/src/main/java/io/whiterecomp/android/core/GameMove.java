// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The game's files brought to another place (StorageChoice.java), up to 62 GB of them, so that one cut short at any moment
 * loses nothing: a full disk, a card pulled out, the App closed, the battery empty.
 *
 * <p>Where Android can rename the folder, that is all it takes. Otherwise every file is copied, then the game is switched to
 * the new place, and only then are the old files deleted, each one only when its copy has its size. Up to the switch the game
 * starts from the old place, which is whole; from then on from the new one, which is.
 *
 * <p>A record of the move is kept from {@link #begin} until it is over. {@link #run} goes on from whatever the record and the
 * two folders say, so the same call begins a move and continues one. A copy gets its real name once it is whole, so a
 * file under that name needn't be copied again. The game's program is copied last and deleted first: it is what a folder is
 * taken for the game by (GameFiles.java), and so a part of the game never looks like all of it.
 *
 * @param from the game's folder that the files leave
 * @param to its new folder
 * @param files how many files there were when the move began, and {@code bytes} how large together: when fewer can be seen,
 *     the place can't be reached properly
 * @param how what is being done, for the next run to go on with
 */
public record GameMove(String from, String to, long files, long bytes, How how) {
    enum How {
        /** The folder gets its new name: that may have happened or not. */
        RENAME,
        COPY,
        /** The Player took the move back. */
        BACK
    }

    /** Where the move's record is kept. */
    public interface Record {
        /** As last written; empty when there is none. */
        String record() throws IOException;

        /** Keeps the record in one step, whole or not at all; an empty one is deleted. */
        void record(String text) throws IOException;
    }

    /** The device round the files. */
    public interface Device extends Record {
        /** The game's folder now. */
        String chosen();

        /** From now on the game is in {@code folder}: written in one step. */
        void choose(String folder) throws IOException;

        /** Gives the folder its new name; false, with nothing changed, where that takes a copy (another volume). */
        boolean rename(Path from, Path to) throws IOException;

        /** -1 when it isn't known. */
        long freeBytes(Path folder);

        boolean gameRuns();

        /** Whatever was written so far is on the storage itself, and a power cut can't take it back. */
        void flush() throws IOException;

        /** Waits a moment before the next look at whether the game still runs. */
        void pause();

        /** Whether the move has to stop now, to be continued later. */
        boolean stopped();
    }

    public interface Progress {
        /** So many bytes of so many are in the new place. */
        void copied(long done, long total);
    }

    public enum Outcome { NOTHING_TO_DO, STOPPED, MOVED, TAKEN_BACK }

    /** Ends the name of a copy that isn't whole yet. */
    private static final String PART = ".moving";
    private static final int BUFFER = 1 << 20;

    /** Checks that the files can go there, and leaves the record that {@link #run} works from. Moves nothing yet. */
    public static void begin(Record kept, String from, String to) throws IOException {
        Path source = Paths.get(from);
        Path target = Paths.get(to);
        if (target.startsWith(source) || source.startsWith(target)) {
            throw new IOException("The game can't be moved into its own folder. Choose another folder.");
        }
        if (Files.exists(target) && !list(target).isEmpty()) {
            throw new IOException("There are other files in " + to + ". Choose another folder.");
        }
        Map<String, Long> files = list(source);
        kept.record(new GameMove(from, to, files.size(), total(files), How.RENAME).text());
    }

    /** The move that was begun and isn't over. */
    public static Optional<GameMove> unfinished(Record kept) throws IOException {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : kept.record().split("\n")) {
            int eq = line.indexOf('=');
            if (eq > 0) values.put(line.substring(0, eq), line.substring(eq + 1));
        }
        try {
            return values.containsKey("from") && values.containsKey("to")
                    ? Optional.of(new GameMove(values.get("from"), values.get("to"), Long.parseLong(values.get("files")),
                            Long.parseLong(values.get("bytes")), How.valueOf(values.get("how"))))
                    : Optional.empty();
        } catch (IllegalArgumentException | NullPointerException e) { // (a number or a word that isn't one, or none at all)
            throw new IOException("the record of the move can't be read", e);
        }
    }

    private GameMove by(How other) {
        return new GameMove(from, to, files, bytes, other);
    }

    /** Whether the game's folder may get its new name at any moment, so that no game can start now. */
    public boolean renames() {
        return how == How.RENAME;
    }

    private String text() {
        return "from=" + from + "\nto=" + to + "\nfiles=" + files + "\nbytes=" + bytes + "\nhow=" + how + "\n";
    }

    /** Whether the game is in the new place already, and only the old files are left to delete. */
    public boolean switched(String chosen) {
        return to.equals(chosen);
    }

    /**
     * Moves the files, or goes on where the last run ended.
     *
     * @throws IOException with a sentence for the Player where the App can say what is wrong; the move can go on later
     */
    public static Outcome run(Device device, Progress progress) throws IOException {
        GameMove move = unfinished(device).orElse(null);
        if (move == null) return Outcome.NOTHING_TO_DO;
        if (move.how == How.BACK) {
            cancel(device);
            return unfinished(device).isPresent() ? Outcome.STOPPED : Outcome.TAKEN_BACK;
        }
        Path source = Paths.get(move.from);
        Path target = Paths.get(move.to);
        if (!move.switched(device.chosen())) {
            if (move.renames() && Files.exists(source)) {
                if (!untilNoGameRuns(device)) return Outcome.STOPPED;
                if (Files.exists(target) && list(target).isEmpty()) deleteEmptyFolders(target);
                if (!device.rename(source, target)) {
                    move = move.by(How.COPY);
                    device.record(move.text());
                }
            }
            if (move.renames()) {
                if (!move.isWholeIn(target)) throw new IOException(unreachable(move.from));
                progress.copied(move.bytes, move.bytes);
            } else if (!move.copy(device, progress)) {
                return Outcome.STOPPED;
            }
            device.flush();
            device.choose(move.to);
            device.flush();
        }
        // (a game that is running has its files open in the old place, and opens more as it goes)
        if (!untilNoGameRuns(device)) return Outcome.STOPPED;
        if (!Files.isDirectory(target)) throw new IOException(unreachable(move.to));
        deleteCopied(source, target);
        device.record("");
        return Outcome.MOVED;
    }

    /**
     * Takes the move back: the game stays in the old place, and the copies made so far are deleted, nothing else in the new
     * folder. With the old files out of reach, nothing is deleted at all. The record says that it goes back, so that a way back
     * cut short isn't taken for a move to go on with; it stays while a game runs.
     *
     * <p>After the switch the game goes back to the old place if all of it is still there, for when the new one has failed, and
     * nothing is deleted.
     */
    public static void cancel(Device device) throws IOException {
        GameMove move = unfinished(device).orElse(null);
        if (move == null) return;
        Path source = Paths.get(move.from);
        Path target = Paths.get(move.to);
        if (move.renames() && !Files.exists(source) && move.isWholeIn(target)) {
            device.choose(move.to); // (renamed already, and there is no copy to go back to)
        } else if (move.switched(device.chosen())) {
            if (move.isWholeIn(source)) device.choose(move.from);
        } else {
            device.record(move.by(How.BACK).text());
            if (!untilNoGameRuns(device)) return;
            if (Files.exists(target) && move.isWholeIn(source)) {
                for (String file : list(source).keySet()) {
                    Files.deleteIfExists(target.resolve(file));
                    Files.deleteIfExists(target.resolve(file + PART));
                }
                deleteEmptyFolders(target);
            }
        }
        device.record("");
    }

    /** How large the files in {@code folder} are together; 0 when there are none, and there is nothing to move. */
    public static long bytesIn(String folder) throws IOException {
        Path path = Paths.get(folder);
        return Files.isDirectory(path) ? total(list(path)) : 0;
    }

    private static String unreachable(String folder) {
        return "Not all of the game's files can be reached now in " + folder + ".";
    }

    private static boolean untilNoGameRuns(Device device) {
        while (device.gameRuns()) {
            if (device.stopped()) return false;
            device.pause();
        }
        return true;
    }

    /** (more than there were is fine: the Player may have put something beside them) */
    private boolean isWholeIn(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) return false;
        Map<String, Long> there = list(folder);
        return there.size() >= files && total(there) >= bytes;
    }

    /** False when it was stopped. */
    private boolean copy(Device device, Progress progress) throws IOException {
        Path source = Paths.get(from);
        Path target = Paths.get(to);
        if (!isWholeIn(source)) throw new IOException(unreachable(from));
        Map<String, Long> all = list(source);
        long total = total(all);
        long[] done = {0};
        List<String> left = new ArrayList<>();
        for (Map.Entry<String, Long> file : all.entrySet()) {
            if (size(target.resolve(file.getKey())) == file.getValue()) done[0] += file.getValue();
            else left.add(file.getKey());
            Files.deleteIfExists(target.resolve(file.getKey() + PART)); // (begun afresh, and its room counts as free)
        }
        long needed = total - done[0] + StorageChoice.MARGIN_BYTES;
        long free = device.freeBytes(target);
        if (free >= 0 && free < needed) {
            throw new IOException("Not enough room there: " + StorageChoice.size(needed + 99_999_999L) + " needed, " + StorageChoice.size(free) + " free.");
        }
        progress.copied(done[0], total);
        Collections.reverse(left); // (the list has the program first)
        for (String file : left) {
            Path part = target.resolve(file + PART);
            Files.createDirectories(part.getParent());
            if (!copyFile(source.resolve(file), part, device, n -> progress.copied(done[0] += n, total))) return false;
            if (size(part) != all.get(file)) throw new IOException(unreachable(from));
            Files.move(part, target.resolve(file), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        return true;
    }

    private interface Copied {
        void bytes(int n);
    }

    private static boolean copyFile(Path source, Path target, Device device, Copied copied) throws IOException {
        byte[] buffer = new byte[BUFFER];
        try (InputStream in = Files.newInputStream(source);
                FileChannel out = FileChannel.open(target, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            while (true) {
                if (device.stopped()) return false;
                int n = in.read(buffer);
                if (n < 0) break;
                ByteBuffer bytes = ByteBuffer.wrap(buffer, 0, n);
                while (bytes.hasRemaining()) out.write(bytes);
                copied.bytes(n);
            }
            out.force(true); // (on the card, not just on its way there: the original is deleted for it)
        }
        return true;
    }

    private static void deleteCopied(Path source, Path target) throws IOException {
        if (!Files.exists(source)) return;
        for (Map.Entry<String, Long> file : list(source).entrySet()) {
            if (size(target.resolve(file.getKey())) == file.getValue()) Files.delete(source.resolve(file.getKey()));
        }
        deleteEmptyFolders(source);
    }

    private static long size(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.size(file) : -1;
    }

    private static long total(Map<String, Long> files) {
        return files.values().stream().mapToLong(Long::longValue).sum();
    }

    /** The files below {@code folder} by their paths in it, with their sizes, the game's program first; copies that aren't whole are left out. */
    private static Map<String, Long> list(Path folder) throws IOException {
        Map<String, Long> files = new LinkedHashMap<>();
        try (Stream<Path> all = Files.walk(folder)) {
            Path program = folder.resolve(GameFiles.PROGRAM);
            List<Path> found = new ArrayList<>();
            all.filter(Files::isRegularFile).filter(p -> !p.toString().endsWith(PART)).forEach(found::add);
            found.sort(Comparator.comparing((Path p) -> !p.equals(program)).thenComparing(Comparator.naturalOrder()));
            for (Path p : found) files.put(folder.relativize(p).toString(), Files.size(p));
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return files;
    }

    /** {@code folder} and those in it, as far as nothing is in them. */
    private static void deleteEmptyFolders(Path folder) throws IOException {
        List<Path> folders = new ArrayList<>();
        try (Stream<Path> all = Files.walk(folder)) {
            all.filter(Files::isDirectory).forEach(folders::add);
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        Collections.reverse(folders); // (a folder comes before those in it)
        for (Path p : folders) {
            try (Stream<Path> in = Files.list(p)) {
                if (in.findAny().isPresent()) continue;
            }
            Files.delete(p);
        }
    }
}
