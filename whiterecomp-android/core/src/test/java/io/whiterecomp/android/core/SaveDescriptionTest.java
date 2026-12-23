// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what the App can say about a Save from its bytes alone, wherever they came from.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class SaveDescriptionTest {
    private static SaveDescription read(String description) {
        return SaveDescription.of(MadeUpSave.of(description, 0));
    }

    private static void assertReads(String chapter, String place, String playTime, SaveDescription d) {
        assertEquals(chapter, d.chapter());
        assertEquals(place, d.place());
        assertEquals(playTime, d.playTime());
    }

    @Test
    void aSaveSaysItsChapterPlaceAndPlayTime() {
        SaveDescription d = read("Chapter 3: A Made-up Title\n\nThe Testing Lake\nPlay Time: 004:12:09");

        assertReads("Chapter 3: A Made-up Title", "The Testing Lake", "Play time 4:12:09", d);
        assertTrue(d.known());
    }

    @Test
    void theHoursLoseOnlyTheirLeadingZeros() {
        assertEquals("Play time 0:04:55", read("Chapter 1: A\n\nB\nPlay Time: 000:04:55").playTime());
        assertEquals("Play time 100:00:00", read("Chapter 1: A\n\nB\nPlay Time: 100:00:00").playTime());
    }

    /** The game's own two bytes for the upper half of Windows-1252: each of its three ranges, and both ends. */
    @Test
    void dashesAndAccentedLettersAreThoseOfTheGame() {
        assertReads("Chapitre 3 : L\u2019\u00e9t\u00e9 \u00c0 \u0152uvre", "Le Lac \u2014 Quai \u00ff\u00bf\u00be\u20ac", "Play time 1:02:03",
                read("Chapitre 3 : L\u0085R\u0085\u00c8t\u0085\u00c8 \u0085\u009f \u0085Luvre\n\nLe Lac \u0085W Quai \u0085\u00de\u0085\u0080\u0085~\u0085@\nTemps de jeu : 001:02:03"));
    }

    @Test
    void japaneseIsShownAsTheGameWroteIt() {
        // (Shift-JIS, two bytes a character)
        assertReads("\u7b2c7\u7ae0", "\u6e56", "Play time 4:12:09",
                read("\u0091\u00e67\u008f\u00cd\n\n\u008c\u00ce\n\u0083v\u0083\u008c\u0083C\u008e\u009e\u008a\u00d4:004:12:09"));
    }

    @Test
    void aPlayTimeOfAnotherShapeIsShownAsItIsWritten() {
        assertReads("Chapter 3: A", "B", "Play Time: 11h 48m", read("Chapter 3: A\n\nB\nPlay Time: 11h 48m"));
        assertReads("Chapter 3: A", "B", "Play Time: 011:99:30", read("Chapter 3: A\n\nB\nPlay Time: 011:99:30"));
    }

    @Test
    void whatIsMissingIsLeftOut() {
        assertReads("Chapter 3: A", "", "Play time 4:12:09", read("Chapter 3: A\n\nPlay Time: 004:12:09"));
        assertReads("Chapter 3: A", "B", "", read("Chapter 3: A\n\nB"));
        assertReads("", "", "Play time 4:12:09", read("Play Time: 004:12:09"));
    }

    /** The game's codes for a button's picture or for emphasis are no letters. */
    @Test
    void theGamesCodesAreNoText() {
        assertReads("Chapter 3: A", "B", "Play time 4:12:09", read("Chapter \u00023: A\n\nB\u00f7@\nPlay Time: 004:12:09"));
    }

    @Test
    void aPartThatCannotBeReadLeavesTheOthers() {
        assertReads("Chapter 3: A", "", "Play time 4:12:09", read("Chapter 3: A\n\n\u0081\u0001lake\nPlay Time: 004:12:09"));
    }

    @Test
    void thePlayerReadsALineForEachPartThereIs() {
        assertEquals("Chapter 3: A\nB\nPlay time 4:12:09 \u00b7 Saved today", read("Chapter 3: A\n\nB\nPlay Time: 004:12:09").text("Saved today"));
        assertEquals("Chapter 3: A\nB\nPlay time 4:12:09", read("Chapter 3: A\n\nB\nPlay Time: 004:12:09").text(""));
        assertEquals("Chapter 3: A\nSaved today", read("Chapter 3: A").text("Saved today"));
        assertEquals("What is in it can't be read.\nSaved today", SaveDescription.NONE.text("Saved today"));
        assertEquals("What is in it can't be read.", SaveDescription.NONE.text(""));
    }

    @Test
    void garbageSaysNothing() {
        byte[] noise = new byte[MadeUpSave.BYTES];
        Arrays.fill(noise, (byte) 'x'); // (no end)
        assertFalse(SaveDescription.of(noise).known());
        assertFalse(SaveDescription.of(new byte[MadeUpSave.BYTES]).known());
        assertFalse(read("\u0081\u0001\u00ff").known());
        assertFalse(read("\n\n \u0002").known());
        assertFalse(SaveDescription.of(new byte[3]).known());
        assertFalse(SaveDescription.of(new byte[0]).known());
    }
}
