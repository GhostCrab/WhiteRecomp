// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.io.IOException;

/**
 * Why an archive isn't read: the one exception {@link RarArchive} throws of its own, with a reason that a sentence for the Player can be
 * made from. A failure of the source or the sink stays a plain {@link IOException}.
 */
public final class RarException extends IOException {
    public enum Reason {
        /** The file isn't a RAR archive. */
        NOT_RAR,
        /** A RAR archive of version 4 or older. */
        OLD_VERSION,
        /** It, or a file in it, needs a password. */
        ENCRYPTED,
        /** It is one part of several. */
        VOLUMES,
        /** A file needs more than {@link RarArchive#MAX_DICTIONARY} of memory to unpack. */
        DICTIONARY_TOO_LARGE,
        /** Packed with the newer compression of RAR 7, which it uses for very large dictionaries. */
        NEWER_COMPRESSION,
        /** It uses a part of the format that this reader doesn't know. */
        UNSUPPORTED,
        /** A name in it would lead out of the folder that it is unpacked into. */
        UNSAFE_NAME,
        /** Damaged, or cut off: a download that didn't finish. */
        BROKEN,
        /** A file came out other than the archive's checksum says. */
        CHECKSUM,
        /** The caller asked to stop. */
        CANCELLED
    }

    private final Reason reason;
    private final String entry;

    RarException(Reason reason, String entry, String detail) {
        super(reason + (entry == null ? "" : " in " + entry) + ": " + detail);
        this.reason = reason;
        this.entry = entry;
    }

    static RarException broken(String detail) {
        return new RarException(Reason.BROKEN, null, detail);
    }

    static RarException unsupported(String detail) {
        return new RarException(Reason.UNSUPPORTED, null, detail);
    }

    public Reason reason() {
        return reason;
    }

    /** The name of the file it happened at, or null where it is the archive's. */
    public String entry() {
        return entry;
    }
}
