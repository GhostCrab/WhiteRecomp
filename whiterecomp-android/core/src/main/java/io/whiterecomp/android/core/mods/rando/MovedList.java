// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods.rando;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The Randomizer's list of what moved where, as the page shows it: in its own sections, one at a time, or the lines with a word. The
 * file is one text of thousands of lines ({@link Randomizer#LIST}): a head, then sections that begin with "== Name (what a line says)".
 */
public final class MovedList {
    private static final String MARK = "== ";

    /** @param legend what a line of it says; empty when it doesn't tell */
    public record Section(String name, String legend, List<String> lines) {
        public String text() {
            return String.join("\n", lines);
        }
    }

    private final List<Section> sections = new ArrayList<>();

    public MovedList(String text) {
        List<String> lines = null; // (null: the head, which the page says itself)
        for (String line : text.split("\r?\n")) {
            if (line.startsWith(MARK)) {
                String title = line.substring(MARK.length()).trim();
                int legend = title.endsWith(")") ? title.indexOf(" (") : -1;
                lines = new ArrayList<>();
                sections.add(new Section(legend < 0 ? title : title.substring(0, legend),
                        legend < 0 ? "" : title.substring(legend + 2, title.length() - 1), Collections.unmodifiableList(lines)));
            } else if (lines != null && !line.trim().isEmpty()) {
                lines.add(line);
            }
        }
    }

    public List<Section> sections() {
        return Collections.unmodifiableList(sections);
    }

    /** The sections with the lines alone that have that word in them, small or capital; those with none are left out. */
    public List<Section> find(String word) {
        String wanted = word.trim().toLowerCase(Locale.ROOT);
        List<Section> found = new ArrayList<>();
        if (wanted.isEmpty()) return found;
        for (Section section : sections) {
            List<String> lines = new ArrayList<>();
            for (String line : section.lines()) if (line.toLowerCase(Locale.ROOT).contains(wanted)) lines.add(line);
            if (!lines.isEmpty()) found.add(new Section(section.name(), section.legend(), lines));
        }
        return found;
    }
}
