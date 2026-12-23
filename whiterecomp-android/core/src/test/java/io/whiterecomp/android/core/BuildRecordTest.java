// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core): the last Build's record, read from the text beside the game library, and what makes that Build out of date.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class BuildRecordTest {
    private static final BuildRecord NOW = new BuildRecord("v0.0.43", "toolchain-kit-v0", new BuildOptions(2, false), "a1b2");

    @Test
    void whatWasWrittenIsReadBack() {
        assertEquals(Optional.of(NOW), BuildRecord.parse(NOW.text()));
        BuildRecord other = new BuildRecord("v0.0.44", "toolchain-kit-v1", new BuildOptions(3, true), "c3");
        assertEquals(Optional.of(other), BuildRecord.parse(other.text()));
    }

    @Test
    void theReleaseIsReadAndLinesItDoesNotKnowAreSkipped() {
        assertEquals("v0.0.43", BuildRecord.parse("a later line\nupstream=v0.0.43\r\nsomething=1\n").orElseThrow().upstreamTag());
    }

    @Test
    void aRecordThatNamesNoReleaseIsNone() {
        assertEquals(Optional.empty(), BuildRecord.parse(""));
        assertEquals(Optional.empty(), BuildRecord.parse("upstream=\n"));
    }

    @Test
    void aBuildOfTheSameThingsIsUpToDate() {
        assertEquals("", NOW.outOfDate(NOW));
    }

    @Test
    void anotherReleaseKitOrHookOrOtherOptionsMakeItOutOfDate() {
        assertEquals("This Build is from an older release (v0.0.42).",
                new BuildRecord("v0.0.42", "toolchain-kit-v0", NOW.options(), "a1b2").outOfDate(NOW));
        assertEquals("This Build is from an older WhiteRecomp.", new BuildRecord("v0.0.43", "toolchain-kit-v9", NOW.options(), "a1b2").outOfDate(NOW));
        assertEquals("This Build is from an older WhiteRecomp.", new BuildRecord("v0.0.43", "toolchain-kit-v0", NOW.options(), "ffff").outOfDate(NOW));
        assertEquals("The Build options were changed since this Build.",
                new BuildRecord("v0.0.43", "toolchain-kit-v0", new BuildOptions(3, false), "a1b2").outOfDate(NOW));
    }

    @Test
    void whatARecordDoesNotSayIsNoReasonToBuildAgain() {
        assertEquals("", BuildRecord.parse("upstream=v0.0.43\n").orElseThrow().outOfDate(NOW));
    }
}
