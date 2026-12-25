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

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }

    /** The Latin letters have a row of their own (0x85), Japanese and the signs are Shift-JIS, the codes stay. */
    @Test
    void textBecomesTheGamesCharacters() {
        assertArrayEquals(bytes('A', 0x85, 0xC8, 0x85, 0x80, 0x85, 0x40, 0x85, 0x69, 0x85, 0xBF), Ztr.line("A\u00e9\u00bf\u20ac\u00a9\u00e0"));
        assertArrayEquals(bytes(0x82, 0xA0, 0x93, 0xFA, 0xB1, 0x81, 0x99), Ztr.line("\u3042\u65e5\uff71\u2606"));
        assertArrayEquals(bytes(0xF7, 0x40, '@', 'r', 0x00, 0x01, '{', '}'), Ztr.line("{F7 40}@r{00 01}{7B}}"));
        assertArrayEquals(new byte[0], Ztr.line(""));
    }

    @Test
    void aCharacterTheGameDoesNotHaveIsNamed() {
        for (String[] bad : new String[][] {{"a\ud83d\ude00b", "\ud83d\ude00"}, {"a\tb", "\t"}, {"x{F7", "{F7"}, {"{7}", "{7}"}, {"{GG}", "{GG}"},
                {"\ufffd", "\ufffd"}, {"\ue000", "\ue000"}}) {
            assertEquals(bad[1], assertThrows(Ztr.Unshowable.class, () -> Ztr.line(bad[0]), bad[0]).character());
        }
    }

    /** The table of Japanese characters is the standard code page 932, without its area for a user's own signs. */
    @Test
    void theTableIsCodePage932() throws Exception {
        java.nio.charset.CharsetDecoder decoder = java.nio.charset.Charset.forName("windows-31j").newDecoder();
        for (int lead = 0x81; lead <= 0xFC; lead++) {
            if (lead > 0x9F && lead < 0xE0) continue;
            for (int trail = 0x40; trail <= 0xFC; trail++) {
                String found;
                try {
                    found = decoder.decode(java.nio.ByteBuffer.wrap(bytes(lead, trail))).toString();
                } catch (java.nio.charset.CharacterCodingException e) {
                    continue;
                }
                char c = found.charAt(0);
                if (found.length() != 1 || c == 0xFFFD || c >= 0xE000 && c <= 0xF8FF || c < 0x100) continue;
                byte[] ours = Ztr.line(found);
                // (a character with two places in the code page is written at the first; the Latin ones have the game's row)
                if (ours.length == 2 && (ours[0] & 0xff) != 0x85) assertEquals(found, decoder.decode(java.nio.ByteBuffer.wrap(ours)).toString());
            }
        }
    }
}
