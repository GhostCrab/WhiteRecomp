// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;

/**
 * The game's text as the App shows it: a Save's own description ({@link SaveDescription}) and the names the running game gives
 * ({@link GameState}). Its characters are ASCII, Shift-JIS, and a row of the game's own for the upper half of Windows-1252
 * (the header of launcher_src/ztr.odin).
 */
final class GameText {
    private static final Charset SHIFT_JIS = Charset.forName("windows-31j");
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private GameText() {}

    /** Trimmed, without the game's codes; empty when something in it is no character. */
    static String of(byte[] part) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < part.length; i++) {
            int b = part[i] & 0xff;
            boolean two = b >= 0x81 && b <= 0x9f || b >= 0xe0;
            if (!two) {
                if (b >= 0x80) text.append(character(SHIFT_JIS, part[i]));
                else if (b >= 0x20 && b != 0x7f) text.append((char) b); // (the others are the game's codes)
                continue;
            }
            if (++i == part.length) return "";
            if (b >= 0xf0) continue; // (a code too: the picture of a button, a number to fill in)
            text.append(b == 0x85 ? latin(part[i] & 0xff) : character(SHIFT_JIS, part[i - 1], part[i]));
        }
        return text.indexOf("\ufffd") < 0 ? text.toString().trim() : "";
    }

    private static String latin(int second) {
        if (second >= 0x40 && second <= 0x7e) return character(WINDOWS_1252, (byte) (second + 0x40));
        if (second == 0x80) return character(WINDOWS_1252, (byte) 0xbf);
        if (second >= 0x9f && second <= 0xde) return character(WINDOWS_1252, (byte) (second + 0x21));
        return "\ufffd";
    }

    /** One character; U+FFFD for what is none. */
    private static String character(Charset charset, byte... bytes) {
        try {
            String c = charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return c.length() == 1 && !Character.isISOControl(c.charAt(0)) ? c : "\ufffd";
        } catch (CharacterCodingException e) {
            return "\ufffd";
        }
    }
}
