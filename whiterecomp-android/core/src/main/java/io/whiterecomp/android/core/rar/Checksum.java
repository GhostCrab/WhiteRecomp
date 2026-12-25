// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.util.Arrays;
import java.util.zip.CRC32;

/** The checksum that an entry's header carries, run over its bytes: BLAKE2sp where there is one, else CRC32. */
final class Checksum {
    private final RarEntry entry;
    private final CRC32 crc32;
    private final Blake2sp blake2sp;

    Checksum(RarEntry entry) {
        this.entry = entry;
        this.crc32 = entry.blake2sp == null ? new CRC32() : null;
        this.blake2sp = entry.blake2sp == null ? null : new Blake2sp();
    }

    void update(byte[] b, int offset, int length) {
        if (blake2sp == null) crc32.update(b, offset, length);
        else blake2sp.update(b, offset, length);
    }

    /** Once, after the last byte. */
    boolean fits() {
        return blake2sp == null ? (int) crc32.getValue() == entry.crc32 : Arrays.equals(blake2sp.digest(), entry.blake2sp);
    }
}
