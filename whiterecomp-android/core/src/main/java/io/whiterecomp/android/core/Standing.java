// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/** How a Save here stands to the one of the same number on Steam. CloudSync works it out; the Player reads it on the Saves page. */
public enum Standing {
    /** Steam hasn't been looked at for the account that is signed in, or nobody is. */
    NOT_KNOWN(""),
    /** No whole Save on either side. */
    NOWHERE(""),
    IN_STEP("The same here and on Steam"),
    ONLY_HERE("Only on this device"),
    ONLY_THERE("Only on Steam"),
    /** Since the last Sync, and Steam's didn't. */
    CHANGED_HERE("Changed on this device since the last sync"),
    CHANGED_THERE("Changed on Steam since the last sync"),
    /** Both changed, or they were never in step. */
    CONFLICT("Differs here and on Steam: it waits for your decision"),
    /** A Conflict of which both are to be kept, cut short halfway. */
    KEPT_BOTH("You kept both, here and on Steam: the next sync finishes that"),
    /** The next game puts a newer one from the Shared save folder over the one here. */
    NOT_TAKEN_IN("A newer one is in the shared save folder: the next game takes it in first"),
    /** An upload from here replaced what Steam still lists, a moment later or because another device has put it back. */
    SENT("The last one sent isn't on Steam's list yet: this number is left alone until it is"),
    /** What is on Steam isn't a whole Save. */
    STRANGE("What Steam has under this number isn't a whole save, and is left alone");

    /** What the Player reads; empty when there is nothing to say. */
    public final String line;

    Standing(String line) {
        this.line = line;
    }
}
