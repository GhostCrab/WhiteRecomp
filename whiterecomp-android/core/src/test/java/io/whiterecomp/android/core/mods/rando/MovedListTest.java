// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the list of what moved as the page shows it, from a made-up one of the file's shape (its heads: Randomizer.files, and a real
// list that Upstream's launcher wrote for Standard, seed 0000ABCD).
package io.whiterecomp.android.core.mods.rando;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MovedListTest {
    private static final String LIST = "WhiteRecomp randomizer 2: seed 0000ABCD\nMusic: On\n\n== Music (track: plays instead)\nmade_one: made_two\n\n"
            + "== Treasures (box: item x count; no item: gil)\nbox_1: made_Potion x 1\nbox_2: gil x 100\n\n== Shops\nshop: made_potion\n";

    private static List<String> names(List<MovedList.Section> sections) {
        return sections.stream().map(MovedList.Section::name).collect(Collectors.toList());
    }

    @Test
    void theSectionsComeWithWhatTheirLinesSay() {
        List<MovedList.Section> sections = new MovedList(LIST).sections();
        assertEquals(List.of("Music", "Treasures", "Shops"), names(sections));
        assertEquals("box: item x count; no item: gil", sections.get(1).legend());
        assertEquals("box_1: made_Potion x 1\nbox_2: gil x 100", sections.get(1).text());
        assertEquals("", sections.get(2).legend());
    }

    @Test
    void aWordIsFoundInEverySectionSmallOrCapital() {
        List<MovedList.Section> found = new MovedList(LIST).find(" POTION ");
        assertEquals(List.of("Treasures", "Shops"), names(found));
        assertEquals(List.of("box_1: made_Potion x 1"), found.get(0).lines());
        assertTrue(new MovedList(LIST).find("seed").isEmpty(), "the head is no part of it");
        assertTrue(new MovedList(LIST).find(" ").isEmpty());
        assertTrue(new MovedList("").sections().isEmpty());
    }
}
