// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.archive;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A text file of a translation pack, read as Upstream's launcher reads it (ztr.odin, ztr_parse_text): UTF-8, a line for each of
 * the game's ({@code ID<tab>text}), empty lines and those that begin with {@code #} passed over. The text becomes the game's
 * bytes ({@link Ztr#line}); a line that can't is left out and said, so that the game's own stays.
 */
public final class PackText {
    /**
     * @param line its number in the file, from 1
     * @param id the line's ID; empty when it has none
     * @param character what the game can't show; empty when the line has no tab after an ID
     */
    public record Problem(int line, String id, String character) {}

    /** The game's bytes by ID (the later of two lines of one ID), and the lines that were left out. */
    public record Read(Map<String, byte[]> lines, List<Problem> problems) {}

    private PackText() {}

    public static Read read(byte[] file) {
        String text = new String(file, StandardCharsets.UTF_8); // (what isn't UTF-8 comes out as a character the game doesn't have)
        if (text.startsWith("\ufeff")) text = text.substring(1);
        Map<String, byte[]> lines = new LinkedHashMap<>();
        List<Problem> problems = new ArrayList<>();
        int number = 0;
        for (int from = 0; from < text.length(); ) {
            int to = text.indexOf('\n', from);
            if (to < 0) to = text.length();
            number++;
            int end = to;
            while (end > from && text.charAt(end - 1) == '\r') end--;
            String line = text.substring(from, end);
            from = to + 1;
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            int tab = line.indexOf('\t');
            if (tab <= 0) {
                problems.add(new Problem(number, "", ""));
                continue;
            }
            try {
                lines.put(line.substring(0, tab), Ztr.line(line.substring(tab + 1)));
            } catch (Ztr.Unshowable e) {
                problems.add(new Problem(number, line.substring(0, tab), e.character()));
            }
        }
        return new Read(lines, problems);
    }
}
