// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.upstream;

import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Streams;
import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipInputStream;
import org.tukaani.xz.LZMAInputStream;

/**
 * The **Bundle** inside an **Upstream** release asset: listed, and unpacked part by part.
 *
 * <p>Upstream's launcher embeds the Bundle in its executable at compile time ({@code #load("bundle.bin")},
 * launcher_src/bundle.odin), so it has no fixed place in the file: it is found by its magic, {@code FFBUNDL2}, and
 * a header that holds together. Its format, all little-endian, offsets from the magic:
 *
 * <ul>
 *   <li>{@code "FFBUNDL2"}, block count (u32), file count (u32)
 *   <li>per block: unpacked size, packed size, offset (u64 each)
 *   <li>per file: path length (u16), path (UTF-8), flags (u32, bit 0: executable), block (u32), offset in the
 *       unpacked block and size (u64 each)
 *   <li>the blocks: each a .lzma stream (LZMA1 with its 13-byte header, as {@code xz --format=lzma} writes it,
 *       launcher_src/build.sh) holding its files back to back
 * </ul>
 *
 * <p>The format and the layout this relies on are rows of docs/upstream-touchpoints.md.
 */
public final class Bundle implements AutoCloseable {
    /** One file of the Bundle: its path inside the Bundle, unpacked size, and whether it is a program. */
    public record Entry(String path, long size, boolean executable) {
        /**
         * Whether the file is under one of the parts named by {@code prefixes}: a folder ending in "/" (such as
         * {@code "cross/android_arm64/"}), a whole path, or "" for every file.
         */
        public boolean isUnder(Collection<String> prefixes) {
            for (String p : prefixes) {
                if (path.startsWith(p)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record Block(long size, long packed, long offset) {}

    private record Item(Entry entry, int block, long offset) {}

    static final byte[] MAGIC = "FFBUNDL2".getBytes(StandardCharsets.US_ASCII);

    private final FileChannel file;
    private final long base;
    private final List<Block> blocks;
    private final List<Item> items;

    /** The flat file unpacked from an archive to search it, deleted on close; null when the asset is read itself. */
    private Path unwrapped;

    private Bundle(FileChannel file, long base, List<Block> blocks, List<Item> items) {
        this.file = file;
        this.base = base;
        this.blocks = blocks;
        this.items = items;
    }

    /**
     * Finds the Bundle in a release asset: a launcher executable, or a .tar.gz or .zip holding one (Upstream
     * publishes all three).
     *
     * <p>An archive's files are unpacked back to back into one file in {@code workDir}, kept while the Bundle is open:
     * a tar and a zip entry each hold a file's bytes in one run, so the launcher's embedded Bundle stays whole in it,
     * and no tar or zip structure needs reading beyond what java.util.zip does.
     */
    public static Bundle open(Path asset, Path workDir) throws IOException {
        Path flat = unwrap(asset, workDir);
        try {
            Bundle b = find(flat == null ? asset : flat, asset);
            b.unwrapped = flat;
            return b;
        } catch (IOException | RuntimeException e) {
            if (flat != null) {
                Files.deleteIfExists(flat);
            }
            throw e;
        }
    }

    /** The archive's files unpacked into one file in workDir, or null when the asset isn't a gzip or zip archive. */
    private static Path unwrap(Path asset, Path workDir) throws IOException {
        byte[] head = new byte[4];
        try (InputStream in = Files.newInputStream(asset)) {
            if (Streams.readUpTo(in, head, 4) < 4) {
                return null;
            }
        }
        boolean gzip = (head[0] & 0xff) == 0x1f && (head[1] & 0xff) == 0x8b;
        boolean zip = head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
        if (!gzip && !zip) {
            return null;
        }
        Files.createDirectories(workDir);
        Path flat = workDir.resolve(asset.getFileName() + ".unpacked");
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(asset), 1 << 16);
                OutputStream out = Files.newOutputStream(flat)) {
            if (gzip) {
                Streams.copyAll(new GZIPInputStream(raw, 1 << 16), out);
            } else {
                ZipInputStream z = new ZipInputStream(raw);
                while (z.getNextEntry() != null) {
                    Streams.copyAll(z, out);
                }
            }
        } catch (IOException e) {
            Files.deleteIfExists(flat);
            throw e;
        }
        return flat;
    }

    /** The first whole Bundle in the file. */
    private static Bundle find(Path flat, Path asset) throws IOException {
        FileChannel ch = FileChannel.open(flat, StandardOpenOption.READ);
        List<String> damage = new ArrayList<>();
        try {
            for (long at : magicOffsets(ch)) {
                try {
                    return parse(ch, at);
                } catch (NotABundle e) {
                    // (the magic can also turn up elsewhere in the launcher; only a Bundle that holds together counts)
                    damage.add("at byte " + at + ", " + e.getMessage());
                }
            }
        } catch (IOException | RuntimeException e) {
            ch.close();
            throw e;
        }
        ch.close();
        if (!damage.isEmpty()) {
            // (every candidate is named: a stray copy of the magic can't be told from a damaged Bundle)
            throw new UpstreamException(UpstreamException.Reason.CORRUPT_BUNDLE, asset + " has " + damage.size()
                    + " place(s) starting a Bundle, and none holds together: " + String.join("; ", damage));
        }
        throw new UpstreamException(UpstreamException.Reason.NO_BUNDLE, asset + " holds no Bundle");
    }

    /** The bytes the Bundle takes in its launcher: from its magic to the end of its last block. */
    public long size() {
        long end = 0;
        for (Block b : blocks) {
            end = Math.max(end, b.offset() + b.packed());
        }
        return end;
    }

    /** Every file of the Bundle, in the index's order. */
    public List<Entry> entries() {
        List<Entry> out = new ArrayList<>(items.size());
        for (Item i : items) {
            out.add(i.entry());
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Unpacks every file whose path starts with one of {@code prefixes} into {@code dir}, at its path in the Bundle.
     * Each block holding a chosen file is decoded once, as a stream: the files are copied out in their order in the
     * block, so memory holds only the decoder's dictionary, never a whole block (Upstream's biggest, the PGO profile,
     * is 69 MB). Programs are made runnable where the file system keeps modes.
     *
     * <p>A file already there with the same bytes is left alone, as Upstream's launcher does (bundle.odin
     * bundle_extract): its time stays, so an incremental **Build** keeps the object compiled from it. A file that
     * differs is written beside its place and renamed over it, so a cut-off unpack never leaves a half-written file
     * under its real name.
     *
     * @return how many files were written
     */
    public int unpack(Collection<String> prefixes, Path dir) throws IOException {
        Map<Integer, List<Item>> byBlock = new TreeMap<>();
        for (Item i : items) {
            if (i.entry().isUnder(prefixes)) {
                byBlock.computeIfAbsent(i.block(), k -> new ArrayList<>()).add(i);
            }
        }
        int written = 0;
        byte[] buf = new byte[1 << 16];
        byte[] old = new byte[1 << 16];
        for (Map.Entry<Integer, List<Item>> e : byBlock.entrySet()) {
            int index = e.getKey();
            List<Item> chosen = e.getValue();
            chosen.sort(Comparator.comparingLong(Item::offset));
            InputStream in = openBlock(index);
            long at = 0;
            try {
                for (Item i : chosen) {
                    if (i.offset() < at) { // (files that overlap: start the block again)
                        in.close();
                        in = openBlock(index);
                        at = 0;
                    }
                    skip(in, i.offset() - at, index);
                    if (copyOut(in, i, dir.resolve(i.entry().path()), buf, old, index)) {
                        written++;
                    }
                    at = i.offset() + i.entry().size();
                }
            } finally {
                in.close();
            }
        }
        return written;
    }

    /**
     * Deletes the files under {@code prefixes} in {@code dir} that this Bundle doesn't have, and the folders that leaves empty.
     *
     * @return how many files were deleted
     */
    public int prune(Collection<String> prefixes, Path dir) throws IOException {
        Set<Path> have = new HashSet<>();
        for (Item i : items) {
            have.add(dir.resolve(i.entry().path()));
        }
        int deleted = 0;
        for (String prefix : prefixes) {
            for (Path p : Folders.walk(dir.resolve(prefix))) {
                if (!Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS) && !have.contains(p)) {
                    Files.delete(p);
                    deleted++;
                }
            }
            Folders.deleteEmpty(dir.resolve(prefix));
        }
        return deleted;
    }

    /**
     * Copies the file's bytes from its block's stream to {@code dst}, unless {@code dst} already holds them.
     *
     * @return whether the file was written
     */
    private static boolean copyOut(InputStream in, Item item, Path dst, byte[] buf, byte[] old, int block)
            throws IOException {
        long size = item.entry().size();
        Path part = dst.resolveSibling(dst.getFileName() + ".part");
        InputStream existing = Files.isRegularFile(dst) && Files.size(dst) == size ? Files.newInputStream(dst) : null;
        OutputStream out = null;
        try {
            long done = 0;
            while (done < size) {
                int n = read(in, buf, (int) Math.min(buf.length, size - done), block);
                if (existing != null && (Streams.readUpTo(existing, old, n) != n || !samePrefix(buf, old, n))) {
                    // (the first difference: what came before it is the same in both, so copy that from dst)
                    existing.close();
                    existing = null;
                    Files.createDirectories(dst.getParent());
                    out = Files.newOutputStream(part);
                    try (InputStream same = Files.newInputStream(dst)) {
                        copy(same, out, done, buf.length);
                    }
                } else if (existing == null && out == null) {
                    Files.createDirectories(dst.getParent());
                    out = Files.newOutputStream(part);
                }
                if (out != null) {
                    out.write(buf, 0, n);
                }
                done += n;
            }
            if (existing == null && out == null) { // (an empty file that wasn't there)
                Files.createDirectories(dst.getParent());
                out = Files.newOutputStream(part);
            }
        } catch (IOException | RuntimeException e) {
            if (out != null) {
                out.close();
                Files.deleteIfExists(part);
            }
            throw e;
        } finally {
            if (existing != null) {
                existing.close();
            }
        }
        if (out != null) {
            out.close();
            Files.move(part, dst, StandardCopyOption.REPLACE_EXISTING);
        }
        // (also when the bytes were already there: a program whose mode was lost is made runnable again)
        if (item.entry().executable() && dst.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(dst, PosixFilePermissions.fromString("rwxr-xr-x"));
        }
        return out != null;
    }

    /** Copies the first {@code n} bytes of {@code in} to {@code out}. */
    private static void copy(InputStream in, OutputStream out, long n, int chunk) throws IOException {
        byte[] b = new byte[chunk];
        while (n > 0) {
            int got = in.read(b, 0, (int) Math.min(chunk, n));
            if (got < 0) {
                throw new EOFException();
            }
            out.write(b, 0, got);
            n -= got;
        }
    }

    /**
     * Block {@code index}, decoded as a stream. Upstream's .lzma headers give no size (-1, ended by a marker) and a
     * dictionary of up to 96 MiB; xz-java would allocate all of it. A match never reaches further back than the
     * bytes already decoded, so a dictionary as big as the block always suffices, and the decoder gets that instead.
     *
     * <p>LZMA carries no checksum: a damaged stream is caught only when it fails to decode or ends early. The asset's
     * SHA-256 (Download.java) is what proves the bytes are Upstream's.
     */
    private InputStream openBlock(int index) throws IOException {
        Block b = blocks.get(index);
        InputStream packed = new BufferedInputStream(new Region(file, base + b.offset(), b.packed()), 1 << 16);
        try {
            byte[] h = new byte[13];
            if (Streams.readUpTo(packed, h, 13) < 13) {
                throw new EOFException("no .lzma header");
            }
            ByteBuffer le = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            long declared = le.getInt(1) & 0xffffffffL;
            int dict = (int) Math.max(4096, Math.min(declared, b.size()));
            return new LZMAInputStream(packed, -1, h[0], dict);
        } catch (IOException | RuntimeException e) {
            packed.close();
            throw damaged(index, e);
        }
    }

    /** Reads up to {@code len} bytes the block must still have. */
    private static int read(InputStream in, byte[] buf, int len, int block) throws IOException {
        int n;
        try {
            n = Streams.readUpTo(in, buf, len);
        } catch (IOException | RuntimeException e) {
            throw damaged(block, e);
        }
        if (n < len) {
            throw damaged(block, new EOFException("the block ends early"));
        }
        return n;
    }

    /** Whether {@code a[0..n)} and {@code b[0..n)} hold the same bytes (ranged Arrays.equals is Android 13's). */
    private static boolean samePrefix(byte[] a, byte[] b, int n) {
        for (int i = 0; i < n; i++) {
            if (a[i] != b[i]) {
                return false;
            }
        }
        return true;
    }

    private static void skip(InputStream in, long n, int block) throws IOException {
        try {
            Streams.skipExactly(in, n);
        } catch (IOException | RuntimeException e) {
            throw damaged(block, e);
        }
    }

    /** xz-java's CorruptedInputException, UnsupportedOptionsException or EOFException: a damaged block. */
    private static UpstreamException damaged(int block, Exception e) {
        return new UpstreamException(UpstreamException.Reason.CORRUPT_BUNDLE, "Block " + block + " of the Bundle doesn't unpack: " + e, e);
    }

    @Override
    public void close() throws IOException {
        file.close();
        if (unwrapped != null) {
            Files.deleteIfExists(unwrapped);
        }
    }

    /** Every offset in the file where the magic starts. */
    private static List<Long> magicOffsets(FileChannel ch) throws IOException {
        List<Long> hits = new ArrayList<>();
        ByteBuffer buf = ByteBuffer.allocate(1 << 20);
        long pos = 0;
        long size = ch.size();
        while (pos < size) {
            ((Buffer) buf).clear(); // (Buffer's: ByteBuffer's own clear() is Android 11's)
            int n = ch.read(buf, pos);
            if (n <= 0) {
                break;
            }
            byte[] a = buf.array();
            for (int i = 0; i + MAGIC.length <= n; i++) {
                if (a[i] == 'F' && matches(a, i)) {
                    hits.add(pos + i);
                }
            }
            // (the next read starts just before this one's end, so a magic across the seam is still seen)
            pos += n <= MAGIC.length ? n : n - MAGIC.length + 1;
        }
        return hits;
    }

    private static boolean matches(byte[] a, int i) {
        for (int k = 0; k < MAGIC.length; k++) {
            if (a[i + k] != MAGIC[k]) {
                return false;
            }
        }
        return true;
    }

    /** Why the bytes after a magic aren't a whole Bundle. */
    private static final class NotABundle extends Exception {
        NotABundle(String why) {
            super(why, null, false, false);
        }
    }

    /**
     * The Bundle whose magic is at {@code base}. Every number in the index is checked against the file before it is
     * used, as Upstream's reader does (launcher_src/bundle.odin bundle_open), and further: each path must stay inside
     * the folder it is unpacked into, since it names a file the App writes.
     */
    private static Bundle parse(FileChannel ch, long base) throws IOException, NotABundle {
        long room = ch.size() - base; // (the bytes from the magic to the end of the file)
        Reader r = new Reader(ch, base, room);
        r.skip(MAGIC.length);
        long blockCount = r.u32();
        long fileCount = r.u32();
        // (each block takes 24 bytes of the index and each file at least 25: counts the file can't hold are refused
        // before anything is allocated for them)
        if (blockCount == 0 || blockCount * 24 + fileCount * 25 > room) {
            throw new NotABundle("its block and file counts (" + blockCount + ", " + fileCount + ") don't fit in the file");
        }
        List<Block> blocks = new ArrayList<>();
        for (long i = 0; i < blockCount; i++) {
            Block b = new Block(r.u64(), r.u64(), r.u64());
            // (a block is unpacked into one array: no bigger than Java allows)
            if (b.size() < 0 || b.size() > Integer.MAX_VALUE - 8 || b.packed() < 0 || b.offset() < 16
                    || b.offset() > room || b.packed() > room - b.offset()) {
                throw new NotABundle("block " + i + " lies outside the file");
            }
            blocks.add(b);
        }
        List<Item> items = new ArrayList<>();
        for (long i = 0; i < fileCount; i++) {
            int pathLength = r.u16();
            String path = new String(r.bytes(pathLength), StandardCharsets.UTF_8);
            long flags = r.u32();
            long block = r.u32();
            long offset = r.u64();
            long size = r.u64();
            if (!safePath(path)) {
                throw new NotABundle("the path \"" + path + "\" would be unpacked outside its folder");
            }
            if (block >= blockCount || offset < 0 || size < 0 || offset > blocks.get((int) block).size() - size) {
                throw new NotABundle(path + " lies outside its block");
            }
            items.add(new Item(new Entry(path, size, (flags & 1) != 0), (int) block, offset));
        }
        return new Bundle(ch, base, blocks, items);
    }

    /** A relative path of plain names joined by "/": nothing a file system could read as leaving the folder. */
    private static boolean safePath(String path) {
        if (path.isEmpty() || path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.indexOf('\0') >= 0) {
            return false;
        }
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                return false;
            }
        }
        return true;
    }

    /** A stretch of the file as a stream that ends with it; closing it leaves the file open for the next block. */
    private static final class Region extends InputStream {
        private final FileChannel ch;
        private long pos;
        private final long end;

        Region(FileChannel ch, long pos, long length) {
            this.ch = ch;
            this.pos = pos;
            this.end = pos + length;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 0xff;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (pos >= end) {
                return -1;
            }
            int n = ch.read(ByteBuffer.wrap(b, off, (int) Math.min(len, end - pos)), pos);
            if (n > 0) {
                pos += n;
            }
            return n;
        }
    }

    /** Reads the Bundle's index from the file, in order; an index running past the file's end is no Bundle. */
    private static final class Reader {
        private final FileChannel ch;
        private final long start;
        private final long room;
        private long at;

        Reader(FileChannel ch, long start, long room) {
            this.ch = ch;
            this.start = start;
            this.room = room;
        }

        void skip(int n) {
            at += n;
        }

        byte[] bytes(int n) throws IOException, NotABundle {
            if (n > room - at) {
                throw new NotABundle("its index runs past the end of the file");
            }
            ByteBuffer b = ByteBuffer.allocate(n);
            while (b.hasRemaining()) {
                if (ch.read(b, start + at + b.position()) < 0) {
                    throw new NotABundle("its index runs past the end of the file");
                }
            }
            at += n;
            return b.array();
        }

        private ByteBuffer le(int n) throws IOException, NotABundle {
            return ByteBuffer.wrap(bytes(n)).order(ByteOrder.LITTLE_ENDIAN);
        }

        int u16() throws IOException, NotABundle {
            return le(2).getShort() & 0xffff;
        }

        long u32() throws IOException, NotABundle {
            return le(4).getInt() & 0xffffffffL;
        }

        long u64() throws IOException, NotABundle {
            return le(8).getLong();
        }
    }
}
