// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ZtrTest {
    /** Lines over more than one chunk of 4096 bytes, one of them empty and one with codes. */
    private static Ztr many() {
        List<String> ids = new ArrayList<>();
        List<byte[]> lines = new ArrayList<>();
        for (int i = 0; i < 700; i++) {
            ids.add("$line_" + i);
            lines.add(Ztr.line(i == 3 ? "" : i == 4 ? "a {F9 41}code{F9 40} here" : "line number " + i));
        }
        return new Ztr(ids, lines);
    }

    @Test
    void aFileReadsBackAsItWasWritten() throws IOException {
        Ztr back = Ztr.decode(many().encode());
        assertEquals(many().ids(), back.ids());
        for (int i = 0; i < back.lines().size(); i++) assertArrayEquals(many().lines().get(i), back.lines().get(i), "line " + i);
    }

    @Test
    void onlyTheNamedLinesAreChanged() throws IOException {
        Ztr changed = many().with(Map.of("$line_2", Ztr.line("new"), "$missing", Ztr.line("x")));
        Ztr back = Ztr.decode(changed.encode());
        assertArrayEquals(Ztr.line("new"), back.lines().get(2));
        assertArrayEquals(Ztr.line("line number 1"), back.lines().get(1));
        assertNull(many().with(Map.of("$missing", Ztr.line("x"))));
    }

    @Test
    void aBrokenFileIsRefused() throws IOException {
        byte[] whole = many().encode();
        assertThrows(IOException.class, () -> Ztr.decode(java.util.Arrays.copyOf(whole, whole.length / 2)));
        assertThrows(IOException.class, () -> Ztr.decode(new byte[64]));
    }
}
