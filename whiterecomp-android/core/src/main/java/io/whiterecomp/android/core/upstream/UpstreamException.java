// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.upstream;

import java.io.IOException;

/** Why an **Upstream** release asset or its **Bundle** was refused (UpstreamFetch.java, Bundle.java). */
public final class UpstreamException extends IOException {
    public enum Reason {
        /** The downloaded asset's SHA-256 isn't the pinned one: a broken or tampered download. */
        CHECKSUM_MISMATCH,
        /** The asset has no Bundle in it at all. */
        NO_BUNDLE,
        /** A Bundle is there but damaged: its index doesn't hold together, or a block doesn't unpack. */
        CORRUPT_BUNDLE,
        /** The Bundle lacks a part the **Build** needs (UpstreamFetch.BUILD_PARTS). */
        MISSING_BUILD_PARTS,
    }

    private final Reason reason;

    public UpstreamException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public UpstreamException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
