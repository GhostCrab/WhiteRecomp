// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.steam;

/** What Steam gives the App in place of a password: it signs the account in until Steam or the Player ends that. */
public record SteamToken(String account, String secret) {
    /** (a record writes out its fields, and this one must never be in a log) */
    @Override
    public String toString() {
        return "SteamToken";
    }
}
