// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.files;

import java.io.IOException;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** SHA-1 in lower-case hex, which Steam names its files' contents by. */
public final class Sha1 {
    /** Told of the bytes read since the last call; may throw to end the work. */
    public interface Read {
        void bytes(long n) throws IOException;
    }

    private static final int BUFFER = 1 << 20;

    private Sha1() {}

    public static String of(byte[] bytes) {
        return hex(bytes(bytes));
    }

    /** As the 20 bytes themselves. */
    public static byte[] bytes(byte[] of) {
        return digest().digest(of);
    }

    public static String of(Path file, Read read) throws IOException {
        try (FileChannel in = FileChannel.open(file, StandardOpenOption.READ)) {
            return of(in, 0, in.size(), read);
        }
    }

    /** Of the part of an open file; of what there is of it when the file ends early. */
    public static String of(FileChannel in, long offset, long size, Read read) throws IOException {
        MessageDigest md = digest();
        ByteBuffer buf = ByteBuffer.allocate((int) Math.min(BUFFER, Math.max(1, size)));
        for (long at = 0; at < size; ) {
            ((Buffer) buf).clear(); // (ByteBuffer has its own of these two only since Java 9, and Android 10 lacks them)
            ((Buffer) buf).limit((int) Math.min(buf.capacity(), size - at));
            int n = in.read(buf, offset + at);
            if (n < 0) break;
            md.update(buf.array(), 0, n);
            at += n;
            read.bytes(n);
        }
        return hex(md.digest());
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java and Android runtime has SHA-1", e);
        }
    }

    /** Any bytes in lower-case hex, two digits each (HexFormat is Android 14's). */
    public static String hex(byte[] bytes) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[2 * i] = digits[(bytes[i] >> 4) & 0xf];
            out[2 * i + 1] = digits[bytes[i] & 0xf];
        }
        return new String(out);
    }
}
