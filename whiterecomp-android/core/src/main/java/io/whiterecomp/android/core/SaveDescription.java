// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What a Save says about itself, read from its own bytes: so it is the same for one on this device, on Steam and in a Backup.
 * From byte 8 on the game writes a text of up to three parts, ended by a zero (docs/upstream-touchpoints.md):
 *
 * <pre>Chapter 3: Its Title
 *
 * The Region — The Place
 * Play Time: 004:12:09</pre>
 *
 * <p>It is in the language the game was in, and is shown as it is. Only the play time is taken apart, when it has that shape.
 * Its characters are those of the game's text (the header of launcher_src/ztr.odin): ASCII, Shift-JIS, and a row of the game's own
 * for the upper half of Windows-1252.
 *
 * @param chapter with its title; like the others empty when the Save doesn't say it or it can't be read
 * @param playTime to be shown: "Play time 4:12:09", or as the game wrote it when that has another shape
 */
public record SaveDescription(String chapter, String place, String playTime) {
    /** Of a Save that can't be read. */
    public static final SaveDescription NONE = new SaveDescription("", "", "");

    private static final int FROM = 8;
    /** Up to here there is room for the text; what follows is something else. */
    private static final int TO = 0x100;
    private static final Pattern PLAY_TIME = Pattern.compile("(?:.*[^0-9])?([0-9]{3}):([0-5][0-9]):([0-5][0-9])");
    /** The same once it is to be shown. */
    private static final Pattern SHOWN = Pattern.compile("Play time ([0-9]+):([0-9]{2}):([0-9]{2})");
    private static final Charset SHIFT_JIS = Charset.forName("windows-31j");
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    /** @param save its bytes, or at least the first 256 of them */
    public static SaveDescription of(byte[] save) {
        int end = FROM;
        while (end < Math.min(save.length, TO) && save[end] != 0) end++;
        if (end >= Math.min(save.length, TO)) return NONE; // (no Save's text: it has no end)
        List<String> parts = new ArrayList<>();
        int start = FROM;
        for (int i = FROM; i <= end; i++) {
            if (i < end && save[i] != '\n') continue; // (never the second byte of a character: those begin at 0x40)
            if (i > start) parts.add(text(Arrays.copyOfRange(save, start, i)));
            start = i + 1;
        }
        String playTime = "";
        if (!parts.isEmpty()) {
            String last = parts.get(parts.size() - 1);
            Matcher known = PLAY_TIME.matcher(last);
            if (known.matches()) playTime = "Play time " + Integer.parseInt(known.group(1)) + ":" + known.group(2) + ":" + known.group(3);
            else if (parts.size() > 2) playTime = last;
            if (known.matches() || parts.size() > 2) parts.remove(parts.size() - 1);
        }
        String chapter = parts.isEmpty() ? "" : parts.remove(0);
        return new SaveDescription(chapter, String.join(" ", parts).trim(), playTime);
    }

    /** The same from a file, of which only the beginning is read. */
    public static SaveDescription of(Path file) throws IOException {
        ByteBuffer start = ByteBuffer.allocate(TO);
        try (FileChannel in = FileChannel.open(file)) {
            while (start.hasRemaining() && in.read(start) >= 0) {
                // (until it is full, or the file is over)
            }
        }
        return of(Arrays.copyOf(start.array(), start.position()));
    }

    /** Whether it says anything. */
    public boolean known() {
        return !equals(NONE);
    }

    /** The play time in seconds, to tell which game is the longer one; -1 when it isn't known. */
    long played() {
        Matcher shown = SHOWN.matcher(playTime);
        return shown.matches() ? Long.parseLong(shown.group(1)) * 3600 + Long.parseLong(shown.group(2)) * 60 + Long.parseLong(shown.group(3)) : -1;
    }

    /**
     * What the Player reads of the Save, wherever it is shown: a line for the chapter, one for the place, and one for the play time.
     *
     * @param when goes behind the play time, on its line: "Saved Dec 23"; empty for nothing
     */
    public String text(String when) {
        List<String> last = new ArrayList<>(Arrays.asList(playTime, when));
        last.removeIf(String::isEmpty);
        List<String> lines = new ArrayList<>(Arrays.asList(chapter, place, String.join(" \u00b7 ", last)));
        if (!known()) lines.set(0, "What is in it can't be read.");
        lines.removeIf(String::isEmpty);
        return String.join("\n", lines);
    }

    /** Empty when something in it is no character. */
    private static String text(byte[] part) {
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
