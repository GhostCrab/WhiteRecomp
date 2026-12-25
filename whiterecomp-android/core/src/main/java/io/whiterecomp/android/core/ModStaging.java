// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The folder beside a Mod's place into which a recognizer (ModKind.java) unpacks: every file the import writes goes through here, so that
 * none lands outside the folder, and together they are never more than was checked for. ModImport moves the folder into place when all
 * is written.
 *
 * <p>Where an import may be gone on with ({@link ModImport.Found#version}), a record beside the files names each that is whole: it is
 * written after that file was closed and is on the storage, never before. The record's first line says which version of the files it is;
 * a part of another version is thrown away. A file larger than {@code partEvery} has a line of its own while it is written, "@" and the
 * bytes of it that are on the storage, after each such part: the next run goes on from there.
 */
final class ModStaging {
    static final String RECORD = ".done";

    /** Looked at between the pieces of a file: it throws when the import is to end. */
    interface Check {
        void go() throws IOException;
    }

    private final Path folder;
    private final long most;
    private final Check check;
    private final ModImport.Progress progress;
    private final Path record; // (null: nothing is gone on with)
    private final Map<String, String> done; // (name: its line of the record)
    private long written;
    long partEvery = 256L << 20;
    private final Map<String, Long> begun = new HashMap<>(); // (by "bytes\tcheck\tname": how much of it is on the storage)

    ModStaging(Path folder, long most, Check check, ModImport.Progress progress) {
        this(folder, most, check, progress, null, new HashMap<>());
    }

    private ModStaging(Path folder, long most, Check check, ModImport.Progress progress, Path record, Map<String, String> done) {
        this.folder = folder;
        this.most = most;
        this.check = check;
        this.progress = progress;
        this.record = record;
        this.done = done;
    }

    /** One that goes on with what the folder holds of the same version; anything of another is deleted before. */
    static ModStaging resuming(Path folder, String version, long most, Check check, ModImport.Progress progress) throws IOException {
        Path record = folder.resolve(RECORD);
        Map<String, String> done = whole(folder, version);
        if (done == null) {
            if (Files.exists(folder)) io.whiterecomp.android.core.files.Folders.delete(folder);
            Files.createDirectories(folder);
            write(record, "version " + version + "\n", StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            done = new HashMap<>();
        }
        ModStaging staging = new ModStaging(folder, most, check, progress, record, done);
        staging.begun.putAll(begun(folder));
        return staging;
    }

    /** The files that were cut off in the middle, by their record's words, with how much of each holds. */
    private static Map<String, Long> begun(Path folder) throws IOException {
        Map<String, Long> begun = new HashMap<>();
        Path record = folder.resolve(RECORD);
        if (!Files.isRegularFile(record)) return begun;
        for (String line : lines(record)) {
            if (!line.startsWith("@")) continue;
            String[] parts = line.substring(1).split("\t", 4); // (there, bytes, check, name)
            if (parts.length != 4) continue;
            Path file = folder.resolve(parts[3]);
            if (Files.isRegularFile(file) && Files.size(file) >= Long.parseLong(parts[0]) && Files.size(file) < Long.parseLong(parts[1])) {
                begun.put(parts[1] + "\t" + parts[2] + "\t" + parts[3], Long.parseLong(parts[0]));
            }
        }
        return begun;
    }

    /** The bytes of {@code version}'s files that the folder holds whole. */
    static long there(Path folder, String version) throws IOException {
        Map<String, String> done = whole(folder, version);
        return done == null ? 0 : done.values().stream().mapToLong(line -> Long.parseLong(line.substring(0, line.indexOf('\t')))).sum()
                + begun(folder).values().stream().mapToLong(Long::longValue).sum();
    }

    /** The bytes of whatever version's files the folder holds whole, by its record alone: cheap, for a page to show. */
    static long bytesRecorded(Path folder) throws IOException {
        Path record = folder.resolve(RECORD);
        if (!Files.isRegularFile(record)) return 0;
        long sum = 0;
        for (String line : lines(record)) {
            int tab = line.indexOf('\t');
            if (tab > 0 && !line.startsWith("@")) sum += Long.parseLong(line.substring(0, tab));
        }
        return sum + begun(folder).values().stream().mapToLong(Long::longValue).sum();
    }

    /** Null: the folder holds no part of that version. Else the record's line of each file that is there as recorded, by its name. */
    private static Map<String, String> whole(Path folder, String version) throws IOException {
        Path record = folder.resolve(RECORD);
        if (!Files.isRegularFile(record)) return null;
        List<String> lines = lines(record);
        if (lines.isEmpty() || !lines.get(0).equals("version " + version)) return null;
        Map<String, String> done = new HashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.startsWith("@")) continue; // (a file's part: begun)
            String[] parts = line.split("\t", 3); // (bytes, check, name)
            Path file = parts.length == 3 ? folder.resolve(parts[2]) : null;
            if (file != null && Files.isRegularFile(file) && Files.size(file) == Long.parseLong(parts[0])) done.put(parts[2], line);
        }
        return done;
    }

    /** Whole lines only: the last may have been cut off. */
    private static List<String> lines(Path record) throws IOException {
        String text = new String(Files.readAllBytes(record), StandardCharsets.UTF_8);
        int end = text.lastIndexOf('\n');
        return end < 0 ? new ArrayList<>() : new ArrayList<>(Arrays.asList(text.substring(0, end).split("\n")));
    }

    /** What tells one set of files from another: their names, sizes and checks. */
    static String version(Map<ModSource.Item, String> files) {
        Map<String, String> sorted = new TreeMap<>();
        files.forEach((item, name) -> sorted.put(name, item.bytes() + "\t" + item.check()));
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sorted.forEach((name, about) -> sha.update((name + "\t" + about + "\n").getBytes(StandardCharsets.UTF_8)));
            StringBuilder hex = new StringBuilder();
            for (byte b : sha.digest()) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // (every Java has it)
        }
    }

    void write(String name, byte[] bytes) throws IOException {
        write(name, new ByteArrayInputStream(bytes), bytes.length);
    }

    /**
     * A file of exactly {@code bytes}, on the storage once this returns.
     *
     * @param name its path in the folder, with {@code /}
     */
    void write(String name, InputStream in, long bytes) throws IOException {
        byte[] piece = new byte[1 << 17];
        try (Writing out = new Writing(name, bytes)) {
            for (int n; (n = in.read(piece)) >= 0; ) out.write(piece, 0, n);
            out.whole();
        }
    }

    /**
     * The files of {@code wanted}, each under the name it has there, as far as they aren't there whole already.
     */
    void copy(ModSource source, Map<ModSource.Item, String> wanted) throws IOException {
        List<ModSource.Item> missing = new ArrayList<>();
        wanted.forEach((item, name) -> {
            String line = done.get(name);
            if (line == null || !line.equals(item.bytes() + "\t" + item.check() + "\t" + name)) missing.add(item);
            else written += item.bytes();
        });
        progress.at(written, most);
        if (source.opens() && record != null) {
            for (java.util.Iterator<ModSource.Item> each = missing.iterator(); each.hasNext(); ) {
                ModSource.Item item = each.next();
                Long there = begun.get(item.bytes() + "\t" + item.check() + "\t" + wanted.get(item));
                if (there == null) continue;
                goOn(source, item, wanted.get(item), there);
                each.remove();
            }
        }
        final Writing[] open = new Writing[1];
        source.copy(missing, new ModSource.Target() {
            @Override
            public OutputStream open(ModSource.Item item) throws IOException {
                check.go();
                String name = wanted.get(item);
                open[0] = new Writing(name, item.bytes());
                if (record != null) open[0].note = item.bytes() + "\t" + item.check() + "\t" + name;
                return open[0];
            }

            @Override
            public void complete(ModSource.Item item) throws IOException {
                open[0].whole();
                recorded(item, wanted.get(item));
            }
        }, () -> {
            try {
                check.go();
                return false;
            } catch (IOException e) {
                return true;
            }
        });
    }

    private void recorded(ModSource.Item item, String name) throws IOException {
        if (record != null) write(record, item.bytes() + "\t" + item.check() + "\t" + name + "\n", StandardOpenOption.APPEND);
    }

    /** The rest of a file of which {@code there} bytes are on the storage. */
    private void goOn(ModSource source, ModSource.Item item, String name, long there) throws IOException {
        check.go();
        written += there;
        byte[] piece = new byte[1 << 17];
        try (InputStream in = source.open(item); Writing out = new Writing(name, item.bytes(), there)) {
            out.note = item.bytes() + "\t" + item.check() + "\t" + name;
            skip(in, there);
            for (int n; (n = in.read(piece)) >= 0; ) out.write(piece, 0, n);
            out.whole();
        }
        recorded(item, name);
    }

    /** Passes over {@code bytes} of a stream: a seek where it is a file's. */
    static void skip(InputStream in, long bytes) throws IOException {
        while (bytes > 0) {
            long n = in.skip(bytes);
            if (n <= 0) {
                if (in.read() < 0) throw new ModRefused("That mod is incomplete or damaged. Download it again.");
                n = 1;
            }
            bytes -= n;
        }
    }

    private static void write(Path file, String text, StandardOpenOption... how) throws IOException {
        List<StandardOpenOption> options = new ArrayList<>(Arrays.asList(how));
        options.add(StandardOpenOption.WRITE);
        try (FileChannel out = FileChannel.open(file, options.toArray(new StandardOpenOption[0]))) {
            for (ByteBuffer b = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8)); b.hasRemaining(); ) out.write(b);
        }
    }

    /** One file being written: held against its size and against all that may be written, and on the storage once it is closed. */
    private final class Writing extends OutputStream {
        private final long bytes;
        private final FileChannel out;
        private long mine;
        private boolean closed;
        private long noted; // (how much the record says is on the storage)
        String note; // (the record's words for this file; null: no part of it is noted)

        Writing(String name, long bytes) throws IOException {
            this(name, bytes, 0);
        }

        Writing(String name, long bytes, long there) throws IOException {
            if (name == null || !ModSource.safe(name) || name.equalsIgnoreCase(RECORD)) throw new ModRefused("A name in that mod leads out of its place. It was left alone.");
            if (bytes > most - written) throw new ModRefused("That mod holds more than it says. It was left alone.");
            this.bytes = bytes;
            Path file = folder.resolve(name);
            Files.createDirectories(file.getParent());
            if (there == 0) {
                // (what a cut-off run left of it goes)
                Files.deleteIfExists(file);
                out = FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } else {
                // (what was written after the last part that was noted isn't trusted)
                out = FileChannel.open(file, StandardOpenOption.WRITE);
                out.truncate(there);
                out.position(there);
                mine = noted = there;
            }
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[] {(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] piece, int off, int n) throws IOException {
            check.go();
            if (n > bytes - mine) throw new ModRefused("That mod holds more than it says. It was left alone.");
            for (ByteBuffer b = ByteBuffer.wrap(piece, off, n); b.hasRemaining(); ) out.write(b);
            mine += n;
            written += n;
            if (note != null && mine - noted >= partEvery && mine < bytes) {
                out.force(false);
                ModStaging.write(record, "@" + mine + "\t" + note + "\n", StandardOpenOption.APPEND);
                noted = mine;
            }
            progress.at(written, most);
        }

        /** All that was to come is there, and on the storage. */
        void whole() throws IOException {
            if (mine != bytes) throw new ModRefused("That mod is incomplete or damaged. Download it again.");
            if (!closed) {
                out.force(true);
                close();
            }
        }

        @Override
        public void close() throws IOException {
            if (closed) return;
            closed = true;
            if (mine == bytes) out.force(true);
            out.close();
        }
    }
}
