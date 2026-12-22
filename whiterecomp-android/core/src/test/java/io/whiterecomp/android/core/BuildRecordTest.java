// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the last Build's record, read from its text.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class BuildRecordTest {
    @Test
    void itNamesTheUpstreamReleaseTheGameWasBuiltFrom() {
        assertEquals(Optional.of(new BuildRecord("v0.0.43")), BuildRecord.parse("upstream=v0.0.43\n"));
    }

    @Test
    void linesItDoesNotKnowAreSkipped() {
        assertEquals(Optional.of(new BuildRecord("v0.0.43")), BuildRecord.parse("kit=toolchain-kit-v0\r\nupstream=v0.0.43\r\n"));
    }

    @Test
    void aRecordThatNamesNoReleaseIsNoRecord() {
        assertEquals(Optional.empty(), BuildRecord.parse(""));
        assertEquals(Optional.empty(), BuildRecord.parse("upstream=\n"));
    }
}
