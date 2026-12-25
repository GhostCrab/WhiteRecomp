// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.util.Map;

/** A made-up archive of stored files for tests outside this package, written by {@link RarWriter}. */
public final class MadeUpRar {
    private MadeUpRar() {}

    public static byte[] of(Map<String, byte[]> files) {
        RarWriter writer = new RarWriter();
        files.forEach((name, content) -> writer.add(RarWriter.file(name, content)));
        return writer.end();
    }
}
