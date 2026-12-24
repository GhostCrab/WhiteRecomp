// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: which preparings of shaders the Player is told of once they have ended, in which words, and which page the notification opens.
package io.whiterecomp.android.core.build;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.ShaderPreparation.Kind;
import io.whiterecomp.android.core.ShaderPreparation.Result;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ShaderNoticeTest {
    private static final Result DONE = new Result(Kind.DONE, "");

    @Test
    void oneThatIsDoneSaysThatTheGameCanBePlayedAndLeadsHome() {
        ShaderNotice notice = ShaderNotice.of(DONE, false, false).get();
        assertEquals("The shaders are ready", notice.title());
        assertEquals("FINAL FANTASY XIII can be played.", notice.text());
        assertEquals(LauncherPage.OPENED, notice.page());
    }

    @Test
    void oneThatEndedWithAProblemSaysItAndLeadsToTheShadersPage() {
        ShaderNotice notice = ShaderNotice.of(new Result(Kind.PROBLEM, "Not enough free space."), false, false).get();
        assertEquals("Preparing the shaders failed", notice.title());
        assertEquals("Not enough free space.", notice.text());
        assertEquals(LauncherPage.SHADERS, notice.page());
    }

    @Test
    void withTheAppInFrontNothingIsTold() {
        assertEquals(Optional.empty(), ShaderNotice.of(DONE, false, true));
        assertEquals(Optional.empty(), ShaderNotice.of(new Result(Kind.PROBLEM, "no"), false, true));
    }

    @Test
    void oneThatThePlayerStoppedOrSkippedIsNotToldOfHoweverItEnded() {
        assertEquals(Optional.empty(), ShaderNotice.of(new Result(Kind.STOPPED, ""), true, false));
        assertEquals(Optional.empty(), ShaderNotice.of(new Result(Kind.PROBLEM, "the process was ended"), true, false));
        assertEquals(Optional.empty(), ShaderNotice.of(DONE, true, false));
    }

    @Test
    void oneThatEndedBeforeItWasDoneWithoutAProblemIsNotToldOf() {
        assertEquals(Optional.empty(), ShaderNotice.of(new Result(Kind.STOPPED, ""), false, false));
    }
}
