// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Conflict.Side;

/**
 * One of the game's numbers on the Saves page: the Save here, the one on Steam, and how the two stand. "Send to Steam" and "Get from
 * Steam" are given what the Player was shown, and count only for that (CloudSync).
 *
 * @param save the name of it: ff13-00.dat
 * @param here null when there is no whole one
 * @param there null when Steam has none, or nobody knows
 */
public record SaveState(String save, Side here, Side there, Standing standing) {
    /** What the game calls the Save. */
    public String title() {
        return Save.title(save);
    }

    /** Whether there is one here that Steam doesn't have, and nothing holds the number back. */
    public boolean maySend() {
        return here != null && differs();
    }

    /** Whether there is one on Steam that isn't here, likewise. */
    public boolean mayGet() {
        return there != null && differs();
    }

    private boolean differs() {
        switch (standing) {
            case ONLY_HERE:
            case ONLY_THERE:
            case CHANGED_HERE:
            case CHANGED_THERE:
            case CONFLICT: return true;
            default: return false;
        }
    }

    boolean isOf(SaveState now) {
        return sha1(here).equals(sha1(now.here)) && sha1(there).equals(sha1(now.there));
    }

    private static String sha1(Side side) {
        return side == null ? "" : side.sha1();
    }
}
