// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: how many shader combinations a game knew as it started, and how many it added, for the shared log.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShaderCountTest {
    private static final byte[] NONE = new byte[0]; // (no such file)

    /** What the shared log says after a game that started with these, kept in between as the App does. */
    private static String said(byte[] ownAtStart, byte[] starter, byte[] ownNow) {
        return ShaderCount.sentence(ShaderCount.atPlay(list(ownAtStart), list(starter)), list(ownNow), list(starter));
    }

    private static ShaderList list(byte[] file) {
        return ShaderList.read(file).orElseGet(ShaderList::new);
    }

    @Test
    void whatWasKnownAndWhatCameNew() {
        assertEquals("Shader combinations known when the last game started: 5 (this device's own list has 3, the App's starter list 4). New in that game: 2. Known ones can come late too.",
                said(MadeUpShaderList.of(1, 2, 3), MadeUpShaderList.of(2, 3, 4, 5), MadeUpShaderList.of(1, 2, 3, 8, 9)));
    }

    @Test
    void aFirstGameHasNoListOfItsOwn() {
        assertEquals("Shader combinations known when the last game started: 2 (this device's own list has 0, the App's starter list 2). New in that game: 1. Known ones can come late too.",
                said(NONE, MadeUpShaderList.of(1, 2), MadeUpShaderList.of(3)));
    }

    /** The Runtime begins one of another version again, and what the App can't read it doesn't count. */
    @Test
    void aListOfAnotherVersionCountsAsNone() {
        byte[] other = MadeUpShaderList.of(1, 2, 3);
        other[8] = 4;
        assertEquals("Shader combinations known when the last game started: 0 (this device's own list has 0, the App's starter list 0). New in that game: 0. Known ones can come late too.",
                said(other, other, other));
    }

    @Test
    void aListThatWasTakenAwaySinceAddedNothing() {
        assertEquals("Shader combinations known when the last game started: 3 (this device's own list has 3, the App's starter list 0). New in that game: 0. Known ones can come late too.",
                said(MadeUpShaderList.of(1, 2, 3), NONE, NONE));
    }

    @Test
    void withNothingKeptItSaysSo() {
        for (String kept : new String[] {"", "known=5\nown=3\n", "known=many\nown=3\nstarter=4\n"}) {
            assertEquals("Shader combinations: not counted for the last game.", ShaderCount.sentence(kept, list(MadeUpShaderList.of(1)), new ShaderList()));
        }
    }

    @Test
    void theLogSaysOfEachDriversPackWhichItIsForAndHowMuchOfItIsReady() {
        ShaderPack.Standing now = new ShaderPack.Standing(40_000, 46_645, 12, 3, new ShaderList());
        java.time.ZoneId utc = java.time.ZoneOffset.UTC;
        assertEquals("Shader pack, Turnip (Turnip from release v0.0.43): 40,000 of 46,645 known ready, 15 left out, made 2026-12-24.",
                ShaderCount.pack(ShaderPack.TURNIP, "Turnip from release v0.0.43", now, 1_798_113_600_000L, utc));
        assertEquals("Shader pack, the device's own driver (Android 15): 0 of 1,370 known ready, 0 left out, not made.",
                ShaderCount.pack(ShaderPack.SYSTEM, "Android 15", new ShaderPack.Standing(0, 1370, 0, 0, new ShaderList()), 0, utc));
    }
}
