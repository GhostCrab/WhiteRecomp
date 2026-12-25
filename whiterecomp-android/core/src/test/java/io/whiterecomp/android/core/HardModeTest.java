// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): Hard Mode's choice read from, and written to, an in-memory ff13.cfg.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class HardModeTest {
    private static final String BEFORE = "XRC_VK_DRIVER=turnip\nXRC_FXAA=4\n";

    private static int[] of(int... values) {
        return values;
    }

    private static HardMode over(FakeConfig config) {
        return new HardMode(config);
    }

    @Test
    void theSevenChangesAndTheirStrengthsAreUpstreams() {
        assertEquals(List.of("Faster enemy ATB", "Chain bonus limit", "Enemy HP", "Enemy Strength and Magic", "Enemy stagger gauge",
                "Stagger time", "Vercingetorix and Poison"), HardMode.CHANGES.stream().map(HardMode.Change::name).collect(Collectors.toList()));
        assertEquals(List.of(3, 2, 3, 3, 2, 2, 2), HardMode.CHANGES.stream().map(c -> c.choices().size()).collect(Collectors.toList()));
    }

    @Test
    void untouchedItShowsHardAndWritesNothing() throws IOException {
        FakeConfig config = new FakeConfig(BEFORE);
        assertEquals("Hard", over(config).preset());
        assertArrayEquals(of(2, 1, 2, 1, 0, 1, 0), over(config).changes());
        assertEquals(BEFORE, config.text);
        assertEquals(0, config.writes);
    }

    @Test
    void eachReadyMadeChoiceIsWrittenAsUpstreamsLauncherWritesItAndReadBack() throws IOException {
        for (String[] expected : new String[][] {{"Harder Normal", "1,1,1,0,0,0,0,0"}, {"Easy Hard", "1,1,1,1,0,0,0,0"},
                {"Everything", "2,1,2,2,1,1,1,0"}}) {
            FakeConfig config = new FakeConfig(BEFORE);
            assertTrue(over(config).choosePreset(expected[0]));
            assertEquals(BEFORE + "XRC_HARD=" + expected[1] + "\n", config.text);
            assertEquals(expected[0], over(config).preset());
        }
        assertEquals(List.of("Harder Normal", "Easy Hard", "Hard", "Everything"),
                HardMode.PRESETS.stream().map(HardMode.Preset::name).collect(Collectors.toList()));
    }

    @Test
    void hardIsWrittenAsNoLineAtAll() throws IOException {
        for (String before : new String[] {BEFORE, "", "A=1\r\nB=2\r\n"}) {
            FakeConfig config = new FakeConfig(before);
            over(config).choosePreset("Everything");
            over(config).choosePreset("Hard");
            assertEquals(before, config.text, "as it was: " + before);
        }
    }

    @Test
    void changingOneByHandShowsCustom() throws IOException {
        FakeConfig config = new FakeConfig(BEFORE);
        assertTrue(over(config).choose(4, 1)); // the stagger gauge, on top of Hard
        assertEquals("Custom", over(config).preset());
        assertArrayEquals(of(2, 1, 2, 1, 1, 1, 0), over(config).changes());
        assertEquals(BEFORE + "XRC_HARD=2,1,2,1,1,1,0,0\n", config.text);
    }

    @Test
    void theSameValuesByHandShowTheReadyMadeChoice() throws IOException {
        FakeConfig config = new FakeConfig("XRC_HARD=1,1,1,0,0,0,0,0\n");
        over(config).choose(3, 1);
        assertEquals("Easy Hard", over(config).preset());
    }

    @Test
    void theLastChangeTurnedOffLeavesHardAsTheRuntimeDoes() throws IOException {
        FakeConfig config = new FakeConfig("XRC_HARD=1,0,0,0,0,0,0,0\n");
        over(config).choose(0, 0);
        assertEquals("", config.text);
        assertEquals("Hard", over(config).preset());
    }

    @Test
    void theLastChangeThatIsOnIsKnownAsSuch() throws IOException {
        HardMode one = over(new FakeConfig("XRC_HARD=1,0,0,0,0,0,0,0\n")), two = over(new FakeConfig("XRC_HARD=1,1,0,0,0,0,0,0\n"));
        assertTrue(one.isLast(0));
        assertFalse(one.isLast(1), "off already");
        assertFalse(two.isLast(0));
    }

    @Test
    void valuesAreReadAsTheRuntimeReadsThem() throws IOException {
        // hard_opts (ovr_game.c): C's atoi, held within what each has; what is missing is off; all off is Hard
        assertArrayEquals(of(2, 1, 0, 0, 0, 0, 0), over(new FakeConfig("XRC_HARD=9,5,x,-3\n")).changes());
        assertArrayEquals(of(2, 1, 2, 1, 0, 1, 0), over(new FakeConfig("XRC_HARD=0,0,0,0,0,0,0,0\n")).changes());
        assertArrayEquals(of(2, 1, 2, 1, 0, 1, 0), over(new FakeConfig("XRC_HARD=\n")).changes());
        assertArrayEquals(of(2, 1, 2, 1, 0, 1, 0), over(new FakeConfig("XRC_HARD=off\n")).changes());
        assertArrayEquals(of(1, 0, 0, 0, 0, 0, 0), over(new FakeConfig("XRC_HARD=1abc\n")).changes());
    }

    @Test
    void anUnknownValueStaysInTheFileUntilTheNextChoice() throws IOException {
        FakeConfig config = new FakeConfig("XRC_HARD=9,9,9\n");
        over(config).preset();
        assertEquals("XRC_HARD=9,9,9\n", config.text);
    }

    @Test
    void nothingIsWrittenWhileAGameRuns() throws IOException {
        FakeConfig config = new FakeConfig(BEFORE);
        config.gameRuns = true;
        assertFalse(over(config).choosePreset("Everything"));
        assertFalse(over(config).choose(0, 0));
        assertEquals(0, config.writes);
    }
}
