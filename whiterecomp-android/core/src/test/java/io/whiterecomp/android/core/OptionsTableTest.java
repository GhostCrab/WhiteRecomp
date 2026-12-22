// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): OptionsTable driven through an in-memory ff13.cfg.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class OptionsTableTest {
    /** An ff13.cfg in memory; text null: no such file yet. */
    static final class FakeConfig implements OptionsTable.ConfigFile {
        String text;
        int writes;

        FakeConfig(String text) {
            this.text = text;
        }

        @Override
        public String read() {
            return text == null ? "" : text;
        }

        @Override
        public void write(String newText) {
            text = newText;
            writes++;
        }
    }

    private static String afterDefaults(String text) throws IOException {
        FakeConfig config = new FakeConfig(text);
        OptionsTable.writeMissingDefaults(config);
        return config.text;
    }

    @Test
    void withNoConfigYetTurnipIsWritten() throws IOException {
        assertEquals("XRC_VK_DRIVER=turnip\n", afterDefaults(null));
    }

    @Test
    void theOtherLinesStayAsTheyAre() throws IOException {
        assertEquals("# mine\nXRC_MOVIES=bink\nXRC_VK_DRIVER=turnip\n", afterDefaults("# mine\nXRC_MOVIES=bink\n"));
    }

    @Test
    void aLastLineWithNoLineEndIsNotRunTogetherWithTheNewOne() throws IOException {
        assertEquals("XRC_MOVIES=bink\nXRC_VK_DRIVER=turnip\n", afterDefaults("XRC_MOVIES=bink"));
    }

    @Test
    void thePhonesOwnDriverOnceChosenIsKept() throws IOException {
        FakeConfig config = new FakeConfig("XRC_VK_DRIVER=system\r\nXRC_MOVIES=bink\r\n");
        OptionsTable.writeMissingDefaults(config);
        assertEquals("XRC_VK_DRIVER=system\r\nXRC_MOVIES=bink\r\n", config.text);
        assertEquals(0, config.writes);
    }

    @Test
    void whatTheRuntimeDoesNotReadAsTheKeyIsNoChoice() throws IOException {
        // (the Runtime's cfg_apply: a line starting with # is skipped, and a key is everything before the =)
        String notTheKey = "#XRC_VK_DRIVER=system\nMY_XRC_VK_DRIVER=system\nXRC_VK_DRIVER\n";
        assertEquals(notTheKey + "XRC_VK_DRIVER=turnip\n", afterDefaults(notTheKey));
    }

    @Test
    void aConfigThatCannotBeReadIsNeverOverwritten() {
        FakeConfig config = new FakeConfig("XRC_VK_DRIVER=system\n");
        OptionsTable.ConfigFile unreadable = new OptionsTable.ConfigFile() {
            @Override
            public String read() throws IOException {
                throw new IOException("no access");
            }

            @Override
            public void write(String text) {
                config.write(text);
            }
        };
        assertThrows(IOException.class, () -> OptionsTable.writeMissingDefaults(unreadable));
        assertEquals(0, config.writes);
    }
}
