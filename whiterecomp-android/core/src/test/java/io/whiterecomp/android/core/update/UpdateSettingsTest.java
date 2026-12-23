// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what the Player set for updates, kept in a file of the App's private folder.
package io.whiterecomp.android.core.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UpdateSettingsTest {
    private static final String TOKEN = "github_pat_11ABCDEFG0abcdefghijkl_ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private String file = "";
    private final UpdateSettings settings = again();

    private UpdateSettings again() {
        return new UpdateSettings(new UpdateSettings.Store() {
            @Override
            public String read() {
                return file;
            }

            @Override
            public void write(String text) {
                file = text;
            }
        });
    }

    @Test
    void betaIsOffAndThereIsNoTokenUntilThePlayerSaysSo() {
        assertFalse(settings.beta());
        assertEquals("", settings.token());
    }

    @Test
    void bothAreKept() throws Exception {
        settings.beta(true);
        assertTrue(settings.keepToken("  " + TOKEN + "\n")); // (as it is pasted)
        assertTrue(again().beta());
        assertEquals(TOKEN, again().token());
        settings.beta(false);
        assertEquals(TOKEN, again().token());
        settings.forgetToken();
        assertEquals("", again().token());
        assertFalse(file.contains(TOKEN));
    }

    @Test
    void whatIsNoTokenIsNotKeptAndTheOldOneStays() throws Exception {
        settings.keepToken(TOKEN);
        for (String no : new String[] {"", "hello", "ghp_short", TOKEN + "\r\nHost: evil.example", "a password with spaces in it", "\u00e9".repeat(40), "x".repeat(300)}) {
            assertFalse(settings.keepToken(no), no);
        }
        assertEquals(TOKEN, settings.token());
    }
}
