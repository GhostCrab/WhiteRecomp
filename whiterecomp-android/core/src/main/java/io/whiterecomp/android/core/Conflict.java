// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A Save that differs here and on Steam, where neither side is simply the later state of the other. The Player decides it, never the
 * App: CloudSync finds it, leaves it alone on both sides, and does what the Player's {@link Answer} says.
 *
 * @param save the name of it: ff13-00.dat
 * @param free the names that this device's can move to when both are kept, the best one first
 */
public record Conflict(String save, Side here, Side there, List<String> free) {
    /**
     * One side's, as the Player is shown it.
     *
     * @param sha1 of its bytes, in lower-case hex: an answer holds only for these
     * @param writtenAt when it was written in the game, in milliseconds since 1970
     */
    public record Side(String sha1, SaveDescription description, long writtenAt) {}

    /** Which one both sides have from then on. Of the first two the other is a Backup first. */
    public enum Keep {
        HERE,
        STEAMS,
        /** Steam's under its number, and this device's under {@link #movesTo}. */
        BOTH
    }

    /** @param shown what the Player saw as they decided. If either side is another by then, nothing is replaced */
    public record Answer(Conflict shown, Keep keep) {}

    /** What the game calls the Save. */
    public String title() {
        return Save.title(save);
    }

    /** The name that this device's gets when both are kept; empty when no number is free, and both can't be. */
    public String movesTo() {
        return free.isEmpty() ? "" : free.get(0);
    }

    /** The same Conflict once that name is another Save's. */
    Conflict without(String taken) {
        List<String> left = new ArrayList<>(free);
        left.remove(taken);
        return new Conflict(save, here, there, left);
    }

    boolean isOf(String sha1Here, String sha1There) {
        return here.sha1().equals(sha1Here) && there.sha1().equals(sha1There);
    }
}
