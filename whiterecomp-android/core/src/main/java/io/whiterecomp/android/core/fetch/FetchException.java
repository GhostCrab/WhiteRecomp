// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.io.IOException;

/** Why a pinned asset isn't there (Download.java), or can't be used (ToolchainKitFetch.java). */
public final class FetchException extends IOException {
    public enum Reason {
        /** The downloaded asset's SHA-256 isn't the pinned one: a broken or tampered download. */
        CHECKSUM_MISMATCH,
        /** The connection couldn't be made, or broke off and didn't come back. What was fetched is kept. */
        CUT_OFF,
        /** The server won't give the file. */
        REFUSED,
        /** The download leads to a host that isn't GitHub's. Its message is for the Player. */
        OTHER_HOST,
        /** Too little free space on the device. */
        NO_ROOM,
        /** The Toolchain kit's zip isn't one. */
        BAD_KIT,
    }

    private final Reason reason;
    private final int status;

    public FetchException(Reason reason, String message) {
        this(reason, message, null);
    }

    /** The server answered {@code status} to a request for {@code url}, which asking again wouldn't change. */
    public static FetchException refused(int status, String url) {
        return new FetchException(Reason.REFUSED, "HTTP " + status + " for " + url, null, status);
    }

    public FetchException(Reason reason, String message, Throwable cause) {
        this(reason, message, cause, 0);
    }

    private FetchException(Reason reason, String message, Throwable cause, int status) {
        super(message, cause);
        this.reason = reason;
        this.status = status;
    }

    /** The server's answer, of a REFUSED one. */
    public int status() {
        return status;
    }

    public Reason reason() {
        return reason;
    }
}
