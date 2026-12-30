// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.CloudSync.State;
import java.io.IOException;

/**
 * Setup's question whether the Player's Saves are to be kept in step with Steam, and what is said once it is answered. It is asked once for each Steam
 * account, from when setup's download of the game fetches something, for as long as setup lasts: nothing in setup waits for the answer. Without a yes
 * the automatic Sync stays off. What was asked and answered is in the Sync's record (SaveSyncRecord).
 */
public final class SavesInSetup {
    /** Where the question stands, as the record has it. */
    enum Question {
        NOT_ASKED,
        OPEN,
        YES,
        NO,
        /** The Player has used the switch on the Saves page, which says it all. */
        SWITCHED;

        /** @param name as kept, perhaps by another version of the App; null when none was */
        static Question kept(String name) {
            for (Question q : values()) {
                if (q.name().equals(name)) return q;
            }
            return NOT_ASKED;
        }
    }

    static final String NONE_YET = "Steam has no saves of this game yet. New ones go there after you play.";

    private final CloudSync sync;

    public SavesInSetup(CloudSync sync) {
        this.sync = sync;
    }

    /**
     * The game's download has begun to fetch: the question is open from now on, on the way to the first game library.
     *
     * @param builtBefore a Build was done here at some time: this Player has finished setup before, though the game library may be gone
     */
    public void downloadFetches(SetupFlow.Results r, boolean builtBefore) throws IOException {
        boolean onTheWay = SetupFlow.now(r) == SetupFlow.Step.DOWNLOAD && r.download() == SetupFlow.Download.RUNS && !r.library() && !builtBefore;
        if (onTheWay && !sync.on() && sync.inSetup() == Question.NOT_ASKED) sync.inSetup(Question.OPEN);
    }

    /** Whether the question is to be shown now. */
    public boolean asks() {
        return sync.maySwitchOn() && !sync.paused() && sync.inSetup() == Question.OPEN;
    }

    /** The automatic Sync is on. The first one is the caller's to begin, and is made up for whenever the App is opened until one went through. */
    public void yes() throws IOException {
        sync.switchOnInSetup();
    }

    /** "Not now". */
    public void no() throws IOException {
        sync.inSetup(Question.NO);
    }

    /**
     * What setup says once the question is answered; empty when there is nothing to say.
     *
     * @param syncing a Sync is under way
     * @param last how the last one went; null when there was none since the App was opened
     */
    public String line(boolean syncing, Result last) {
        Question answer = sync.inSetup();
        if (answer == Question.NO) return "Your saves aren't synced with Steam. You can switch that on at any time in Settings, Saves.";
        if (answer != Question.YES || !sync.on()) return "";
        if (syncing) return "Syncing your saves with Steam\u2026";
        if (last == null) return "";
        if (last.state() == State.FAILED || last.state() == State.SIGNED_OUT) return last.text() + " It is tried again when you next open WhiteRecomp.";
        return sync.noneAnywhere(last) ? NONE_YET : last.text();
    }
}
