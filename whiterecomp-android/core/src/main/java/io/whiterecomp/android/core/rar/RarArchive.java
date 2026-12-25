// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import static io.whiterecomp.android.core.rar.RarException.Reason.*;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * A RAR 5 archive, the form that a Mod can come in: what is in it, and its files streamed out one after another in its own order, each
 * checked against the archive's checksum. Written for the App, since Android and Java don't open RAR (ticket 60).
 *
 * <p>Read: stored and compressed files (RAR 5's compression, methods 1 to 5), solid ones too, with the filters for x86, ARM and
 * multimedia data, CRC32 and BLAKE2sp. Refused, with a {@link RarException}: passwords, several volumes, RAR 4, RAR 7's compression, a
 * dictionary above {@link #MAX_DICTIONARY}, files saved as references to other files, and older versions of files kept beside them.
 * Recovery records and comments are passed over. A damaged archive isn't repaired.
 *
 * <p>Memory: the decoder's window, at most {@link #MAX_DICTIONARY}, and for a file that is not solid no more than the power of two
 * above its size; beside it under 1 MiB for what WinRAR writes, and 24 MiB at the format's most (a block of 16 MiB, a filter of
 * 4 MiB and its result). They are plain arrays, on the Java heap.
 *
 * <p>The headers are in {@link Headers}, the decompression in {@link Unpacker}.
 */
public final class RarArchive {
    /** The largest dictionary taken: what a file may ask the reader to keep in memory. WinRAR's own default is 32 MiB. */
    public static final long MAX_DICTIONARY = 64L << 20;
    private static final int MAX_ENTRIES = 100_000;
    /** Of all names together, so that a list of long ones can't take the heap. */
    private static final int MAX_NAME_CHARS = 4 << 20;

    private final RarSource source;
    private final List<RarEntry> entries;

    private RarArchive(RarSource source, List<RarEntry> entries) {
        this.source = source;
        this.entries = entries;
    }

    /** Reads the headers, all of them, and unpacks nothing. */
    public static RarArchive open(RarSource source) throws IOException {
        List<RarEntry> entries = new ArrayList<>();
        try (InputStream in = new BufferedInputStream(source.open(), 1 << 16)) {
            Headers headers = new Headers(in);
            boolean compressed = false;
            long names = 0;
            for (RarEntry e; (e = headers.next()) != null; ) {
                if (entries.size() == MAX_ENTRIES) throw RarException.unsupported("more than " + MAX_ENTRIES + " entries");
                names += e.name().length();
                if (names > MAX_NAME_CHARS) throw RarException.unsupported("names of " + MAX_NAME_CHARS + " characters and more");
                if (e.solid && !compressed) throw new RarException(BROKEN, e.name(), "solid, with nothing before it");
                compressed |= e.method != 0;
                entries.add(e);
            }
        }
        return new RarArchive(source, Collections.unmodifiableList(entries));
    }

    /** In the archive's order. */
    public List<RarEntry> entries() {
        return entries;
    }

    /** The bytes that all the files take unpacked, as their headers say; no file system's rounding in it. */
    public long unpackedSize() {
        long sum = 0;
        for (RarEntry e : entries) {
            sum += e.size();
            if (sum < 0) return Long.MAX_VALUE;
        }
        return sum;
    }

    /**
     * The files that {@code wanted} says, in the archive's order, into {@code sink}; folders and links are never opened. To go on after
     * a break, the caller leaves out what it has whole. That is free for a file that is not solid, which is passed over unread. In a
     * solid group the files before a wanted one are unpacked without being written: it costs the time of unpacking them again, and
     * nothing on the storage.
     *
     * <p>{@code cancelled} is asked before each file and each block of it (a block is 64 KiB or so in what WinRAR writes, 16 MiB at
     * the format's most); true ends the work with {@link RarException.Reason#CANCELLED}.
     */
    public void extract(Predicate<RarEntry> wanted, RarSink sink, BooleanSupplier cancelled) throws IOException {
        int n = entries.size();
        boolean[] write = new boolean[n];
        boolean[] unpack = new boolean[n];
        long[] window = new long[n];
        plan(wanted, write, unpack, window);

        try (InputStream in = new BufferedInputStream(source.open(), 1 << 16)) {
            Headers headers = new Headers(in);
            Unpacker unpacker = new Unpacker(cancelled);
            for (int i = 0; i < n; i++) {
                RarEntry e = headers.next();
                RarEntry listed = entries.get(i);
                if (e == null || !e.name().equals(listed.name()) || e.size() != listed.size() || e.packedSize != listed.packedSize) {
                    throw RarException.broken("the file changed while it was read");
                }
                if (!write[i] && !unpack[i]) continue;
                if (cancelled.getAsBoolean()) throw new RarException(CANCELLED, listed.name(), "stopped");
                try (OutputStream out = write[i] ? sink.open(listed) : null) {
                    unpacker.unpack(listed, headers, window[i], out);
                }
                if (write[i]) sink.complete(listed);
            }
        }
    }

    /**
     * Which files are written, which only unpacked, and the window each compressed one needs. A solid group is a compressed file that
     * is not solid and the solid ones after it: they share one window, and each is unpacked when a later one of them is wanted.
     */
    private void plan(Predicate<RarEntry> wanted, boolean[] write, boolean[] unpack, long[] window) {
        List<Integer> group = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            RarEntry e = entries.get(i);
            write[i] = e.kind() == RarEntry.Kind.FILE && wanted.test(e);
            if (e.kind() != RarEntry.Kind.FILE || e.method == 0) continue;
            if (!e.solid) {
                close(group, write, unpack, window);
                group.clear();
            }
            group.add(i);
        }
        close(group, write, unpack, window);
    }

    private void close(List<Integer> group, boolean[] write, boolean[] unpack, long[] window) {
        long dictionary = 0;
        long total = 0;
        boolean later = false;
        for (int k = group.size() - 1; k >= 0; k--) {
            int i = group.get(k);
            unpack[i] = later;
            later |= write[i];
            dictionary = Math.max(dictionary, entries.get(i).dictionary);
            total += entries.get(i).size();
            if (total < 0) total = Long.MAX_VALUE;
        }
        // (8 MiB at least where there is that much to hold: a filter may cover 4 MiB, more than a small dictionary)
        long size = Unpacker.windowFor(Math.min(Math.max(dictionary, 8L << 20), total));
        for (int i : group) window[i] = size;
    }
}
