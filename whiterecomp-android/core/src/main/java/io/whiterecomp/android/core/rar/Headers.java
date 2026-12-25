// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import static io.whiterecomp.android.core.rar.RarException.Reason.*;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.CRC32;

/**
 * Reads an archive's headers one after another, after the published format (rarlab.com/technote.htm): a signature, then headers, each
 * with its own CRC32, each file's followed by its packed data, and an end header. What isn't read is refused here.
 */
final class Headers {
    private static final byte[] SIGNATURE = {'R', 'a', 'r', '!', 0x1A, 0x07};
    private static final int MAX_NAME_BYTES = 4096;
    private static final int MAX_HEADER_BYTES = 2 << 20;

    private final InputStream in;
    /** What of the current header's data area is still unread. */
    private long data;
    private boolean ended;

    Headers(InputStream in) throws IOException {
        this.in = in;
        byte[] start = new byte[8];
        int n = read(start, 8);
        if (n < 7 || !Arrays.equals(Arrays.copyOf(start, 6), SIGNATURE)) throw new RarException(NOT_RAR, null, "no signature");
        if (start[6] == 0) throw new RarException(OLD_VERSION, null, "the signature of RAR 4");
        if (n < 8 || start[6] != 1 || start[7] != 0) throw new RarException(NOT_RAR, null, "no signature of RAR 5");
    }

    /** The next file's header, or null after the last. The unread rest of the one before is skipped. */
    RarEntry next() throws IOException {
        while (!ended) {
            skip(data);
            data = 0;
            Fields h = header();
            long type = h.vint();
            long flags = h.vint();
            long extra = (flags & 1) != 0 ? h.vint() : 0;
            data = (flags & 2) != 0 ? h.vint() : 0;
            if (extra < 0 || extra > h.left() || data < 0) throw RarException.broken("a header's sizes");
            if ((flags & (8 | 16)) != 0) throw new RarException(VOLUMES, null, "data of another volume");
            if (type == 1) {
                if ((h.vint() & 1) != 0) throw new RarException(VOLUMES, null, "a volume");
            } else if (type == 2) {
                return file(h, (int) extra);
            } else if (type == 4) {
                throw new RarException(ENCRYPTED, null, "encrypted headers");
            } else if (type == 5) {
                if ((h.vint() & 1) != 0) throw new RarException(VOLUMES, null, "not the last volume");
                ended = true;
            }
            // (3 is a service header, as the quick-open and recovery records: its data is skipped, as any unknown header's)
        }
        return null;
    }

    /** The current file's packed bytes: the stream stands at the first that isn't used yet. */
    InputStream stream() {
        return in;
    }

    /** Says that {@code n} bytes of the current file's data have been taken from {@link #stream}. */
    void used(long n) {
        data -= n;
    }

    private Fields header() throws IOException {
        byte[] crc = new byte[4];
        fill(crc, 4);
        byte[] size = new byte[3];
        int sizeBytes = 0;
        long length = 0;
        do {
            if (sizeBytes == 3) throw RarException.broken("a header's size");
            int b = in.read();
            if (b < 0) throw RarException.broken("cut off");
            size[sizeBytes] = (byte) b;
            length |= (long) (b & 0x7f) << (7 * sizeBytes);
        } while ((size[sizeBytes++] & 0x80) != 0);
        if (length == 0 || length > MAX_HEADER_BYTES) throw RarException.broken("a header of " + length + " bytes");
        byte[] body = new byte[(int) length];
        fill(body, body.length);
        CRC32 c = new CRC32();
        c.update(size, 0, sizeBytes);
        c.update(body);
        if ((int) c.getValue() != (int) new Fields(crc).uint32()) throw RarException.broken("a header's checksum");
        return new Fields(body);
    }

    private RarEntry file(Fields h, int extraSize) throws IOException {
        long fileFlags = h.vint();
        long size = h.vint();
        h.vint(); // attributes
        if ((fileFlags & 2) != 0) h.uint32(); // the time
        Integer crc = (fileFlags & 4) != 0 ? (int) h.uint32() : null;
        long compression = h.vint();
        h.vint(); // the host's system
        long nameLength = h.vint();
        if (nameLength < 0 || nameLength > MAX_NAME_BYTES || nameLength > h.left()) throw RarException.broken("a name's length");
        String name = name(h.bytes((int) nameLength));
        if (size < 0) throw RarException.broken("a size");

        byte[] blake2sp = null;
        boolean link = false;
        if (extraSize > h.left()) throw RarException.broken("the extra area");
        h.at = h.b.length - extraSize;
        while (h.left() > 0) {
            long record = h.vint();
            if (record <= 0 || record > h.left()) throw RarException.broken("an extra record");
            int end = h.at + (int) record;
            long type = h.vint();
            if (type == 1) throw new RarException(ENCRYPTED, name, "an encrypted file");
            if (type == 2 && h.vint() == 0 && h.left() >= 32) blake2sp = h.bytes(32);
            if (type == 4) throw new RarException(UNSUPPORTED, name, "an older version of a file is kept beside it");
            if (type == 5) {
                // (1 to 3 are symbolic links and junctions, which are never made; a hard link and "the same as that file", which
                // WinRAR can save identical files as, would leave a file of the Mod missing if it were passed over)
                long to = h.vint();
                if (to == 4 || to == 5) throw new RarException(UNSUPPORTED, name, "saved as a reference to another file");
                link = true;
            }
            h.at = end;
        }

        RarEntry.Kind kind = (fileFlags & 1) != 0 ? RarEntry.Kind.DIRECTORY : link ? RarEntry.Kind.LINK : RarEntry.Kind.FILE;
        if (kind != RarEntry.Kind.FILE) return new RarEntry(name, kind, 0, data, null, null, 0, 0, false);

        if ((fileFlags & 8) != 0) throw new RarException(UNSUPPORTED, name, "its size isn't known");
        if ((compression & 0x3f) != 0) throw new RarException(NEWER_COMPRESSION, name, "version " + (compression & 0x3f));
        int method = (int) (compression >> 7) & 7;
        if (method > 5) throw new RarException(UNSUPPORTED, name, "method " + method);
        long dictionary = method == 0 ? 0 : (128L << 10) << ((compression >> 10) & 31);
        if (dictionary > RarArchive.MAX_DICTIONARY) throw new RarException(DICTIONARY_TOO_LARGE, name, (dictionary >> 20) + " MiB");
        if (crc == null && blake2sp == null) throw new RarException(UNSUPPORTED, name, "no checksum");
        if (method == 0 && size != data) throw new RarException(BROKEN, name, "a stored file of two sizes");
        boolean solid = method != 0 && (compression & 0x40) != 0;
        return new RarEntry(name, kind, size, data, crc, blake2sp, method, dictionary, solid);
    }

    /** The name, refused when it could lead out of the folder it is unpacked into. */
    private static String name(byte[] utf8) throws RarException {
        String name;
        try {
            name = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(utf8)).toString();
        } catch (CharacterCodingException e) {
            throw RarException.broken("a name that isn't UTF-8");
        }
        // (a backslash and a colon are no part of a name that Windows wrote, and mean a folder or a drive where they are read)
        if (name.indexOf('\0') >= 0 || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0) {
            throw new RarException(UNSAFE_NAME, name, "a character no name has");
        }
        for (String part : name.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new RarException(UNSAFE_NAME, name, "not a path inside");
        }
        return name;
    }

    /** Skips {@code n} bytes; a stream that ends first is found at the next header. */
    private void skip(long n) throws IOException {
        while (n > 0) {
            long skipped = in.skip(n);
            if (skipped <= 0) {
                if (in.read() < 0) return;
                skipped = 1;
            }
            n -= skipped;
        }
    }

    private int read(byte[] b, int length) throws IOException {
        int at = 0;
        for (int n; at < length && (n = in.read(b, at, length - at)) >= 0; ) at += n;
        return at;
    }

    private void fill(byte[] b, int length) throws IOException {
        if (read(b, length) < length) throw RarException.broken("cut off");
    }

    /** A header's bytes, read field by field, never past their end. */
    private static final class Fields {
        final byte[] b;
        int at;

        Fields(byte[] b) {
            this.b = b;
        }

        int left() {
            return b.length - at;
        }

        int one() throws RarException {
            if (at >= b.length) throw RarException.broken("a short header");
            return b[at++] & 0xff;
        }

        /** Seven bits to a byte, the lowest first, the top bit saying that more follow. */
        long vint() throws RarException {
            long v = 0;
            for (int shift = 0; shift < 63; shift += 7) {
                int c = one();
                v |= (long) (c & 0x7f) << shift;
                if (c < 0x80) return v;
            }
            throw RarException.broken("a number too long");
        }

        long uint32() throws RarException {
            long v = 0;
            for (int i = 0; i < 4; i++) v |= (long) one() << (8 * i);
            return v;
        }

        byte[] bytes(int n) throws RarException {
            if (n > left()) throw RarException.broken("a short header");
            at += n;
            return Arrays.copyOfRange(b, at - n, at);
        }
    }
}
