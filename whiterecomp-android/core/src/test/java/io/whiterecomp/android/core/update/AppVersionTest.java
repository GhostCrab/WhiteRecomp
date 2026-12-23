// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the App's own versions, as the tags of the fork's releases name them.
package io.whiterecomp.android.core.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AppVersionTest {
    private static AppVersion v(String tag) {
        return AppVersion.ofTag(tag).orElseThrow(() -> new AssertionError(tag + " is refused"));
    }

    @Test
    void theVersionCodeIsComputedFromTheTag() {
        assertEquals(100_099, v("v0.1.0").code());
        assertEquals(100_003, v("v0.1.0-beta.3").code());
        assertEquals(1_203_499, v("v0.12.34").code());
        assertEquals(2_099_999_999, v("v20.999.999").code(), "below the 2,100,000,000 that Android takes");
    }

    @Test
    void theVersionCodeRisesFromEachTagToTheNextBetaOnesIncluded() {
        List<String> tags = List.of("v0.0.1", "v0.1.0-beta.1", "v0.1.0-beta.2", "v0.1.0-beta.10", "v0.1.0-beta.98", "v0.1.0",
                "v0.1.1-beta.1", "v0.1.1", "v0.1.999", "v0.2.0-beta.1", "v0.2.0", "v0.10.0", "v0.999.999", "v1.0.0-beta.1", "v1.0.0");
        for (int i = 1; i < tags.size(); i++) {
            AppVersion before = v(tags.get(i - 1));
            AppVersion after = v(tags.get(i));
            assertTrue(after.code() > before.code(), tags.get(i - 1) + " then " + tags.get(i));
            assertTrue(after.compareTo(before) > 0, tags.get(i - 1) + " then " + tags.get(i));
        }
    }

    @Test
    void aTagSaysWhetherItIsForBetaAndGivesBackItsName() {
        assertTrue(v("v0.1.0-beta.3").isBeta());
        assertFalse(v("v0.1.0").isBeta());
        assertEquals("0.1.0-beta.3", v("v0.1.0-beta.3").name());
        assertEquals("v0.1.0", v("v0.1.0").tag());
        assertEquals(v("v0.1.0-beta.3"), AppVersion.ofName("0.1.0-beta.3").orElseThrow());
    }

    @Test
    void nothingElseIsAVersion() {
        for (String tag : List.of("", "v", "0.1.0", "v0.1", "v0.1.0.0", "v01.0.0", "v0.1.0-dev", "v0.1.0-rc.1", "v0.1.0-beta", "v0.1.0-beta.0",
                "v0.1.0-beta.99", "v0.1.0-beta.01", "v21.0.0", "v0.1000.0", "v0.0.1000", "v99999999999.0.0", "V0.1.0", "v0.1.0 ", "v0.1.0\n", "toolchain-kit-v0")) {
            assertTrue(AppVersion.ofTag(tag).isEmpty(), tag);
        }
        assertTrue(AppVersion.ofName("0.1.0-dev").isEmpty(), "a build from somebody's own PC");
    }
}
