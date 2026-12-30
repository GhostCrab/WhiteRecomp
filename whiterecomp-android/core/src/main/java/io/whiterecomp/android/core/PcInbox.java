// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What has arrived of one Mod that a PC sends, until it is all there and added like a folder that the Player picked; and of the smaller
 * cutscenes, each of which is taken as soon as it is whole (PcCutscenes). It lies beside the
 * Mods' places, on the storage where the next one goes:
 *
 * <pre>
 *   received/&lt;mod&gt;/files/   the files under the names they have in the Mod: whole and checked, or not there
 *   received/&lt;mod&gt;/part/    what has come of a file, named by the sum it is to have: a file of another content starts anew
 *   received/&lt;mod&gt;/have.txt a line for each file in files/, its sum, size and name, written after the file is in place
 * </pre>
 *
 * A file goes into {@code files} only once it is on the storage and its SHA-256 is the one that was said, so one cut off at any moment
 * is never taken for whole. A transfer goes on where it was by what lies here, after either side was closed.
 */
public final class PcInbox {
    static final String NAME = "received";

    private final Path top, files, parts, record;
    private PcInbox(Path top) {
        this.top = top;
        this.files = top.resolve("files");
        this.parts = top.resolve("part");
        this.record = top.resolve("have.txt");
    }

    static PcInbox of(ModFolders folders, PcMod mod) throws ModRefused {
        return new PcInbox(folders.into(NAME).resolve(mod.inbox));
    }

    /** The one on another storage than the game's, where HD Textures have no room there. */
    static PcInbox on(Path storage, PcMod mod) {
        return new PcInbox(storage.resolve(NAME).resolve(mod.inbox));
    }

    /** The one of the smaller cutscenes, in the game's movie folder: taking one is a rename there, whatever storage the App's own folder is on. */
    static PcInbox cutscenes(Path game) {
        return new PcInbox(game.resolve(Cutscenes.FOLDER).resolve(NAME).resolve("cutscenes"));
    }

    /** The names of the files that are whole: in place, noted, and of the size that was noted. */
    List<String> whole() throws IOException {
        List<String> whole = new ArrayList<>();
        Map<String, String> recorded = recorded();
        if (!Files.isDirectory(files)) return whole;
        for (Path file : Folders.walk(files)) {
            if (!Files.isRegularFile(file)) continue;
            String name = files.relativize(file).toString().replace('\\', '/');
            String noted = recorded.get(low(name));
            if (noted != null && noted.endsWith(" " + Files.size(file)) && !noted.startsWith("- ")) whole.add(name);
        }
        return whole;
    }

    /** The bytes of a Mod that are here, whole files and parts. */
    long here() throws IOException {
        long sum = 0;
        for (Path dir : new Path[] {files, parts}) {
            if (!Files.isDirectory(dir)) continue;
            for (Path file : io.whiterecomp.android.core.files.Folders.walk(dir)) if (Files.isRegularFile(file)) sum += Files.size(file);
        }
        return sum;
    }

    /** The folder to add, as if it had been picked. */
    Path files() {
        return files;
    }

    /** One file as the PC says it: its name in the Mod (PcMod.name), its size and SHA-256 in hex. */
    record Offered(String name, long size, String sum) {}

    /**
     * How much of each offered file is here. A part that has all its bytes is checked now and put in place; what is of another content,
     * or of a file that isn't offered, goes.
     */
    long[] reconcile(List<Offered> offered) throws IOException {
        Map<String, String> recorded = recorded();
        // (the storage takes no notice of case, so neither do the names here; and a part is one, though two files may have its content)
        Set<String> wanted = new HashSet<>(), given = new HashSet<>();
        long[] have = new long[offered.size()];
        for (int i = 0; i < offered.size(); i++) {
            Offered file = offered.get(i);
            wanted.add(low(file.name()));
            Path there = files.resolve(file.name()), part = parts.resolve(file.sum());
            if (Files.isRegularFile(there) && Files.size(there) == file.size()
                    && (file.sum() + " " + file.size()).equals(recorded.get(low(file.name())))) {
                have[i] = file.size();
                continue;
            }
            if (!Files.isRegularFile(part) || given.contains(file.sum())) continue;
            long size = Files.size(part);
            if (size > file.size()) Folders.deleteFile(part);
            else if (size < file.size()) {
                have[i] = size;
                given.add(file.sum()); // (the next file of this content starts anew, after this one took the part)
            }
            else if (sum(part).equals(file.sum())) {
                place(file);
                have[i] = file.size();
            } else {
                Folders.deleteFile(part);
            }
        }
        keep(wanted);
        keepParts(offered);
        return have;
    }

    /** Everything in files/ that isn't offered goes: what is added is what the PC has now. */
    private void keep(Set<String> wanted) throws IOException {
        if (!Files.isDirectory(files)) return;
        Files.walkFileTree(files, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                if (!wanted.contains(low(files.relativize(file).toString().replace('\\', '/')))) Folders.deleteFile(file);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** So does a part of a content that isn't offered any more: nothing would ever ask for it again. */
    private void keepParts(List<Offered> offered) throws IOException {
        if (!Files.isDirectory(parts)) return;
        Set<String> sums = new HashSet<>();
        for (Offered file : offered) sums.add(file.sum());
        for (Path part : Folders.walk(parts)) {
            if (Files.isRegularFile(part) && !sums.contains(part.getFileName().toString())) Folders.deleteFile(part);
        }
    }

    private Map<String, String> recorded() throws IOException {
        Map<String, String> recorded = new HashMap<>();
        if (!Files.isRegularFile(record)) return recorded;
        String text = new String(Files.readAllBytes(record), StandardCharsets.UTF_8);
        int end = text.lastIndexOf('\n'); // (the last line may have been cut off)
        if (end < 0) return recorded;
        for (String line : text.substring(0, end).split("\n")) {
            String[] words = line.split(" ", 3);
            if (words.length == 3) recorded.put(low(words[2]), words[0] + " " + words[1]);
        }
        return recorded;
    }

    /** A file that is coming: from {@code at}, what is there of it, to its size. */
    final class Arriving implements AutoCloseable {
        private final Offered file;
        private final MessageDigest sha = sha();
        private final FileChannel out;
        private long at;

        private Arriving(Offered file, long at) throws IOException {
            this.file = file;
            Files.createDirectories(parts);
            Path part = parts.resolve(file.sum());
            if (at > 0) {
                try (InputStream in = Files.newInputStream(part)) {
                    byte[] piece = new byte[1 << 16];
                    for (long left = at; left > 0; ) {
                        int n = in.read(piece, 0, (int) Math.min(piece.length, left));
                        if (n < 0) throw new IOException("the part is shorter than it was");
                        sha.update(piece, 0, n);
                        left -= n;
                    }
                }
            }
            this.out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            out.truncate(at);
            out.position(at);
            this.at = at;
        }

        long left() {
            return file.size() - at;
        }

        void write(byte[] piece) throws IOException {
            if (piece.length > left()) throw new IOException("more than was announced");
            for (ByteBuffer b = ByteBuffer.wrap(piece); b.hasRemaining(); ) out.write(b);
            sha.update(piece);
            at += piece.length;
        }

        /** @return whether it is as it was said, and so in place; if not, nothing of it is kept */
        boolean finish() throws IOException {
            out.force(true);
            out.close();
            if (!hex(sha.digest()).equals(file.sum())) {
                Folders.deleteFile(parts.resolve(file.sum()));
                return false;
            }
            place(file);
            return true;
        }

        @Override
        public void close() throws IOException {
            out.close();
        }
    }

    Arriving arriving(Offered file, long at) throws IOException {
        return new Arriving(file, at);
    }

    private void place(Offered file) throws IOException {
        Path there = files.resolve(file.name()).normalize();
        if (!there.startsWith(files.normalize())) throw new IOException("a name that leads elsewhere"); // (PcMod.name lets none through)
        Files.createDirectories(there.getParent());
        note("- 0 " + file.name()); // (what was recorded of this name no longer holds, whatever becomes of the move)
        Folders.before.run();
        Files.move(parts.resolve(file.sum()), there, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        Folders.before.run();
        note(file.sum() + " " + file.size() + " " + file.name());
    }

    /** A line of the record; it begins a line of its own also after one that was cut off. */
    private void note(String line) throws IOException {
        try (FileChannel out = FileChannel.open(record, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                OutputStream to = Channels.newOutputStream(out)) {
            to.write(("\n" + line + "\n").getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String low(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    /** Nothing of this Mod is wanted any more. */
    void clear() throws IOException {
        if (Files.exists(top)) Folders.delete(top);
        Path all = top.getParent(); // (and the folder of all that arrived, once nothing is in it)
        if (Files.isDirectory(all)) {
            try (DirectoryStream<Path> in = Files.newDirectoryStream(all)) {
                if (!in.iterator().hasNext()) Files.delete(all);
            }
        }
    }

    /** The bytes that have arrived of Mods that aren't added, on every storage: what {@link #discard} frees. */
    public static long bytes(ModFolders folders) throws IOException {
        long[] sum = new long[1];
        for (Path place : folders.all()) {
            if (!Files.isDirectory(place.resolve(NAME))) continue;
            Files.walkFileTree(place.resolve(NAME), new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                    sum[0] += attributes.size();
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        return sum[0];
    }

    public static void discard(ModFolders folders) throws IOException {
        for (Path place : folders.all()) {
            if (Files.exists(place.resolve(NAME))) Folders.delete(place.resolve(NAME));
        }
    }

    static String sum(Path file) throws IOException {
        MessageDigest sha = sha();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] piece = new byte[1 << 16];
            for (int n; (n = in.read(piece)) >= 0; ) sha.update(piece, 0, n);
        }
        return hex(sha.digest());
    }

    private static MessageDigest sha() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // (every Java has it)
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder hex = new StringBuilder();
        for (byte b : bytes) hex.append(String.format("%02x", b));
        return hex.toString();
    }
}
