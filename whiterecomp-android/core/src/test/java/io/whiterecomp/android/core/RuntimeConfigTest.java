// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): ff13.cfg's text, read as the Runtime reads it and changed one key at a time.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class RuntimeConfigTest {
    private static String set(String text, String key, String value) {
        RuntimeConfig config = new RuntimeConfig(text);
        config.set(key, value);
        return config.text();
    }

    @Test
    void aKeyIsReadAsTheRuntimeReadsIt() {
        // (the Runtime's cfg_apply: # lines skipped, the key is everything before the first =, line ends dropped)
        RuntimeConfig config = new RuntimeConfig("#XRC_FPS=30\nMY_XRC_FPS=90\nXRC_FPS\nXRC_FPS=120\r\nXRC_GAME_ARGS=-Shadow=512 -MSAA=0\n");
        assertEquals("120", config.get("XRC_FPS"));
        assertEquals("-Shadow=512 -MSAA=0", config.get("XRC_GAME_ARGS"));
        assertNull(config.get("XRC_FOV"));
    }

    @Test
    void ofTwoLinesTheRuntimeTakesTheFirst() {
        assertEquals("30", new RuntimeConfig("XRC_FPS=30\nXRC_FPS=60\n").get("XRC_FPS"));
    }

    @Test
    void aChangedKeyKeepsItsPlaceAndEveryOtherLine() {
        assertEquals("# mine\r\nXRC_FPS=60\r\n\r\nnonsense\nXRC_NEW=1", set("# mine\r\nXRC_FPS=30\r\n\r\nnonsense\nXRC_NEW=1", "XRC_FPS", "60"));
    }

    @Test
    void aSecondLineOfAChangedKeyGoes() {
        assertEquals("XRC_FPS=60\nXRC_NEW=1\n", set("XRC_FPS=30\nXRC_NEW=1\nXRC_FPS=90\n", "XRC_FPS", "60"));
    }

    @Test
    void aNewKeyGetsALineOfItsOwnAtTheEnd() {
        assertEquals("XRC_FPS=60\n", set("", "XRC_FPS", "60"));
        assertEquals("XRC_NEW=1\nXRC_FPS=60\n", set("XRC_NEW=1", "XRC_FPS", "60"));
    }

    @Test
    void theValueAlreadyThereChangesNothing() {
        assertEquals("XRC_FPS=60\r\nXRC_FPS=30\n", set("XRC_FPS=60\r\nXRC_FPS=30\n", "XRC_FPS", "60"));
    }

    @Test
    void theGamesArgumentsAreChangedOneAtATime() {
        RuntimeConfig config = new RuntimeConfig("XRC_GAME_ARGS=-Shadow=512  -VoiceJPMode -MSAA=4\n");
        assertEquals("512", config.argument("-Shadow="));
        assertEquals("", config.argument("-VoiceJPMode"));
        assertNull(config.argument("-Width="));
        config.setArgument("-Shadow=", "2048");
        config.setArgument("-Width=", "640");
        assertEquals("XRC_GAME_ARGS=-Shadow=2048 -VoiceJPMode -MSAA=4 -Width=640\n", config.text());
    }

    @Test
    void ofAnArgumentGivenTwiceTheGameTakesTheLast() {
        RuntimeConfig config = new RuntimeConfig("XRC_GAME_ARGS=-MSAA=2 -Shadow=512 -MSAA=8\n");
        assertEquals("8", config.argument("-MSAA="));
        config.setArgument("-MSAA=", "4");
        assertEquals("XRC_GAME_ARGS=-MSAA=4 -Shadow=512\n", config.text());
    }

    @Test
    void theFirstArgumentStartsTheLine() {
        RuntimeConfig config = new RuntimeConfig("");
        config.setArgument("-MSAA=", "0");
        assertEquals("XRC_GAME_ARGS=-MSAA=0\n", config.text());
    }
}
