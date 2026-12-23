// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core): the options a Build is made with, as the App keeps them and as rows on the Options tab.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BuildOptionsTest {
    private static Option row(String label) {
        return BuildOptions.rows().stream().filter(o -> o.label().equals(label)).findFirst().orElseThrow();
    }

    @Test
    void withNothingChosenItIsO2WithoutLinkTimeOptimization() {
        assertEquals(new BuildOptions(2, false), BuildOptions.parse(""));
        assertEquals("2", BuildOptions.read("").get(row("Optimization level")).label());
        assertEquals("Off", BuildOptions.read("").get(row("Link-time optimization")).label());
    }

    @Test
    void aChoiceIsKeptAndChangesNothingElse() {
        String kept = BuildOptions.choose("", row("Optimization level"), row("Optimization level").values().get(2));
        kept = BuildOptions.choose(kept, row("Link-time optimization"), row("Link-time optimization").values().get(1));
        assertEquals(new BuildOptions(3, true), BuildOptions.parse(kept));
        assertEquals("On", BuildOptions.read(kept).get(row("Link-time optimization")).label());
    }

    @Test
    void aLevelThatNoBuildIsOfferedWithCountsAsTheDefault() {
        assertEquals(new BuildOptions(2, false), BuildOptions.parse("optimization=9\nlto=perhaps\n"));
    }

    @Test
    void everyRowSaysThatItTakesANewBuildAndIsBehindAdvanced() {
        for (Option row : BuildOptions.rows()) {
            assertTrue(row.needsRebuild(), row.label());
            assertTrue(row.advanced(), row.label());
            assertFalse(new OptionsTable(1280, 960).options().contains(row), "ff13.cfg knows nothing of " + row.label());
        }
    }
}
