// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which Builds the Player is told of once they have ended, in which words, and which page the notification opens.
package io.whiterecomp.android.core.build;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.build.BuildHistory.Entry;
import io.whiterecomp.android.core.build.BuildHistory.Result;
import java.util.Collections;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BuildNoticeTest {
    private static Entry ended(Result result, String problem) {
        return new Entry(1, null, 0, 0, 0, Collections.emptyMap(), result, problem);
    }

    @Test
    void aBuildThatIsDoneLeadsHome() {
        BuildNotice notice = BuildNotice.of(ended(Result.DONE, ""), false, false).get();
        assertEquals("The Build is done", notice.title());
        assertEquals(LauncherPage.OPENED, notice.page());
    }

    @Test
    void oneThatShadersFollowSaysThatWhiteRecompHasToBeOpenedForThem() {
        assertEquals("FINAL FANTASY XIII is Built for this device.", BuildNotice.of(ended(Result.DONE, ""), false, false).get().text());
        assertEquals("FINAL FANTASY XIII is Built for this device. Open WhiteRecomp to prepare its shaders.",
                BuildNotice.of(ended(Result.DONE, ""), false, true).get().text());
        assertEquals("no", BuildNotice.of(ended(Result.FAILED, "no"), false, true).get().text());
    }

    @Test
    void oneThatFailedSaysWhyAndLeadsToItsLog() {
        BuildNotice notice = BuildNotice.of(ended(Result.FAILED, "page_0001.c doesn't compile."), false, false).get();
        assertEquals("The Build failed", notice.title());
        assertEquals("page_0001.c doesn't compile.", notice.text());
        assertEquals(LauncherPage.BUILD_NOW, notice.page());
    }

    @Test
    void withTheAppInFrontNothingIsTold() {
        assertEquals(Optional.empty(), BuildNotice.of(ended(Result.DONE, ""), true, true));
        assertEquals(Optional.empty(), BuildNotice.of(ended(Result.FAILED, "no"), true, true));
    }

    @Test
    void oneThatWasCancelledOrGoesOnLaterIsNotToldOf() {
        assertEquals(Optional.empty(), BuildNotice.of(ended(Result.CANCELLED, ""), false, true));
        assertEquals(Optional.empty(), BuildNotice.of(ended(Result.CUT_SHORT, ""), false, true));
    }
}
