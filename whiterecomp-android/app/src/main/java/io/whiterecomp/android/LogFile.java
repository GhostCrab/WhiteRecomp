// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.LogText;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** The core's view of a log: a Build's, or the Runtime's ff13.log. One that isn't there is empty. */
record LogFile(File file) implements LogText.File {
    @Override
    public long writtenAt() {
        return file.isFile() ? file.lastModified() : -1;
    }

    @Override
    public long size() {
        return file.length();
    }

    @Override
    public byte[] read(long from, int most) throws IOException {
        if (!file.isFile()) return new byte[0];
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] bytes = new byte[(int) Math.max(0, Math.min(most, in.length() - from))]; // (it may have been begun anew just now)
            in.seek(from);
            in.readFully(bytes);
            return bytes;
        }
    }

    /** Its last bytes. */
    byte[] end(int most) throws IOException {
        return read(Math.max(0, size() - most), most);
    }
}
