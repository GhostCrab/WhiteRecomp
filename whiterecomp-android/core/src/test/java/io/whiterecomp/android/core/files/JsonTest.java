// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void everyKindOfValueIsRead() throws Exception {
        assertEquals(Map.of("a", Arrays.asList(1.0, -2.5e3, true, false, null), "b", Map.of(), "c", List.of()),
                Json.read(" {\"a\" : [1, -2.5e3, true, false, null],\r\n\t\"b\":{}, \"c\":[ ]} "));
        assertEquals("a \"quote\", a \\, a / and\r\n\ta \u00e9 \ud83c\udfae", Json.read("\"a \\\"quote\\\", a \\\\, a \\/ and\\r\\n\\ta \\u00e9 \\ud83c\\udfae\""));
    }

    @Test
    void anythingElseIsRefused() {
        for (String bad : List.of("", "{", "[1,]", "[1 2]", "{\"a\"}", "{\"a\":1,}", "{a:1}", "\"open", "\"\\x\"", "\"\\u12\"", "\"\\uzzzz\"", "tru", "1 2", "<html>",
                "[".repeat(100_000))) {
            assertThrows(IOException.class, () -> Json.read(bad), bad.substring(0, Math.min(20, bad.length())));
        }
    }
}
