// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The saves that were replaced, each put aside whole before that. CloudSync keeps those it replaces, here or on Steam, in a
 * folder of the App's; the Runtime keeps those it replaces, here or in the Shared save folder, beside the game's own save folder
 * (docs/upstream-touchpoints.md). Both name a copy {@code ff13-02.dat.steam-20261223-101500}, so one list has them all.
 *
 * <p>Whatever a sync may have decided wrongly is kept for good. Only the copies that were in step on both sides, one for each save
 * the Player makes, are thinned out: the newest {@link #IN_STEP_KEPT} of each save stay.
 */
public final class SaveBackups {
    /** Where the copy was, and so what it is. */
    public enum From {
        /** The one of this device, which Steam's hadn't seen. */
        HERE,
        /** Steam's, which this device hadn't seen. */
        STEAM,
        /** The older save that both had, before one of them changed. */
        BOTH,
        /** Put aside by the Runtime. */
        GAME
    }

    /**
     * @param save the name that it had, and gets back
     * @param at when it was put aside, in milliseconds since 1970
     */
    public record Backup(Path file, String save, From from, long at, SaveDescription description) {}

    static final int IN_STEP_KEPT = 10;

    private static final Pattern NAME = Pattern.compile("(ff13-[0-9]{2}\\.dat)\\.([a-z]+)-([0-9]{8}-[0-9]{6})", Pattern.CASE_INSENSITIVE);

    private final Path own;
    private final Path runtimes;

    SaveBackups(Path own, Path runtimes) {
        this.own = own;
        this.runtimes = runtimes;
    }

    /** Those that can be put back, the newest first. */
    public List<Backup> list() throws IOException {
        List<Backup> found = in(own, false);
        found.addAll(in(runtimes, true));
        found.sort(Comparator.comparingLong(Backup::at).reversed());
        return found;
    }

    /** The newest {@code most} of them, and besides those every one that lost to the other side: these may be missed. */
    public List<Backup> newest(int most) throws IOException {
        List<Backup> newest = new ArrayList<>();
        int others = 0;
        for (Backup b : list()) {
            if (b.from() == From.HERE || b.from() == From.STEAM || others++ < most) newest.add(b);
        }
        return newest;
    }

    private static List<Backup> in(Path folder, boolean runtimes) throws IOException {
        List<Backup> found = new ArrayList<>();
        for (Path p : Folders.walk(folder)) {
            Matcher name = NAME.matcher(p.getFileName().toString());
            if (!name.matches() || Files.size(p) != Save.BYTES) continue;
            try {
                From from = runtimes ? From.GAME : From.valueOf(name.group(2).toUpperCase(Locale.ROOT));
                found.add(new Backup(p, name.group(1).toLowerCase(Locale.ROOT), from, stamp().parse(name.group(3)).getTime(), Save.described(p)));
            } catch (ParseException | IllegalArgumentException e) {
                // (a file of somebody else's)
            }
        }
        return found;
    }

    /** Returns only once the copy is on the storage. One that is there already, from the same side, isn't kept twice. */
    void keep(From from, String save, byte[] bytes, long now) throws IOException {
        if (bytes.length == 0) return;
        List<Backup> same = new ArrayList<>();
        for (Backup b : in(own, false)) {
            if (b.from() == from && b.save().equals(save)) same.add(b);
        }
        for (Backup b : same) {
            if (Arrays.equals(Files.readAllBytes(b.file()), bytes)) return;
        }
        Files.createDirectories(own);
        Path file;
        do {
            file = own.resolve(save + "." + from.name().toLowerCase(Locale.ROOT) + "-" + stamp().format(new Date(now)));
            now += 1000; // (two within a second)
        } while (Files.exists(file));
        writeWhole(file, bytes);
        if (from != From.BOTH) return;
        same.sort(Comparator.comparingLong(Backup::at));
        Collections.reverse(same);
        for (Backup old : same.subList(Math.min(same.size(), IN_STEP_KEPT - 1), same.size())) Files.delete(old.file());
    }

    /** A place to write a save to before it is moved over another, on the same volume. */
    Path spare(String save) throws IOException {
        return Files.createDirectories(own).resolve(save + ".new");
    }

    private void writeWhole(Path file, byte[] bytes) throws IOException {
        Path whole = spare(file.getFileName().toString());
        write(whole, bytes);
        Files.move(whole, file, StandardCopyOption.ATOMIC_MOVE);
    }

    /** On the storage once this returns. */
    static void write(Path file, byte[] bytes) throws IOException {
        try (FileChannel out = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer left = ByteBuffer.wrap(bytes);
            while (left.hasRemaining()) out.write(left);
            out.force(true);
        }
    }

    private static SimpleDateFormat stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT);
    }
}
