// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the App's connections of one account, on one handheld or two, don't end each other.
package io.whiterecomp.android.core.steam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class SteamAccountTest {
    private final ScriptedSteam steam = new ScriptedSteam();

    /** A handheld of its own, signed in to the one account. */
    private static SteamAccount handheld() {
        return new SteamAccount(new SteamAccount.Store() {
            @Override
            public String read() {
                return "account=cid\ntoken=secret-token\n";
            }

            @Override
            public void write(String text) {}
        });
    }

    /** Steam ends the older of two sessions that have the same number: a sync of the saves would end a download. */
    @Test
    void everyConnectionHasANumberOfItsOwn() throws IOException {
        SteamAccount one = handheld();
        SteamAccount other = handheld();
        for (int i = 0; i < 20; i++) {
            one.open(steam);
            other.open(steam);
        }
        assertEquals(40, new HashSet<>(steam.sessions).size());
        assertTrue(steam.sessions.stream().allMatch(n -> n > 0), "0 is none to Steam");
    }
}
