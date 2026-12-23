// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/** What keeps the automatic Sync from its work until the Player does something: a line on Home (CloudSync.need). */
public enum SyncNeed {
    NOTHING("", null),
    /** Steam ended the App's sign-in. */
    SIGN_IN("Steam ended this sign-in, so your saves aren't synced. Sign in again.", LauncherPage.STEAM),
    STORAGE("Your saves can't be synced: this device's storage may be full.", LauncherPage.STORAGE),
    /** They aren't where the game puts them. */
    STEAMS_WAY("Your saves aren't synced: Steam keeps them in a way that WhiteRecomp doesn't know.", LauncherPage.SAVES),
    /** A Conflict waits. */
    DECISION("A save that differs here and on Steam waits for your decision.", LauncherPage.SAVES);

    /** For the Player; empty for nothing. */
    public final String line;
    /** Where it can be seen to; null for nothing. */
    public final LauncherPage page;

    SyncNeed(String line, LauncherPage page) {
        this.line = line;
        this.page = page;
    }

    /** @param name as kept, perhaps by another version of the App; null when none was */
    static SyncNeed kept(String name) {
        for (SyncNeed n : values()) {
            if (n.name().equals(name)) return n;
        }
        return NOTHING;
    }
}
