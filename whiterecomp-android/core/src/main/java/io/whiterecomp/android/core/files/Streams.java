// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.files;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * The stream calls Java 9-11 added (readNBytes, skipNBytes, transferTo), written against Android 10's Java library:
 * the App's minSdk is 29, and Android gained those calls only in API 33, so the core calling them would crash on the
 * very handhelds it targets. core/build.gradle's Animal Sniffer check refuses any call Android 10 lacks; Bundle.java
 * and ToolchainKitFetch.java use these instead (Bundle.java and Download.java have their own replacements for ranged
 * Arrays.equals and HexFormat).
 */
public final class Streams {
    private Streams() {}

    /** Reads into {@code buf[0..len)} until it is full or the stream ends (InputStream.readNBytes): how many were read. */
    public static int readUpTo(InputStream in, byte[] buf, int len) throws IOException {
        int done = 0;
        while (done < len) {
            int n = in.read(buf, done, len - done);
            if (n < 0) {
                break;
            }
            done += n;
        }
        return done;
    }

    /** Copies the rest of the stream (InputStream.transferTo). */
    public static void copyAll(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) >= 0; ) {
            out.write(buf, 0, n);
        }
    }

    /** Skips exactly {@code n} bytes (InputStream.skipNBytes), or throws EOFException. */
    public static void skipExactly(InputStream in, long n) throws IOException {
        while (n > 0) {
            long s = in.skip(n);
            if (s > 0) {
                n -= s;
            } else if (in.read() >= 0) { // (skip may return 0 before the end: one byte read tells the two apart)
                n--;
            } else {
                throw new EOFException("the stream ends " + n + " bytes early");
            }
        }
    }
}
