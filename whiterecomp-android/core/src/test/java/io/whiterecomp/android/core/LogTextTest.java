// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what is read of a log, and what is taken out of it before it leaves the device.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LogTextTest {
    private final FakeLog log = new FakeLog();

    @Test
    void aLogIsReadWhole() throws IOException {
        log.text = "one\ntwo é\n";
        assertEquals("one\ntwo é\n", LogText.of(log));
    }

    @Test
    void aVeryLongLogKeepsItsStartAndMoreOfItsEndInWholeLines() throws IOException {
        log.text = IntStream.range(0, 200_000).mapToObj(i -> "line " + i + " é").collect(Collectors.joining("\n")) + "\n";
        String text = LogText.of(log);
        assertTrue(text.length() < 1_200_000, "" + text.length());
        assertTrue(text.startsWith("line 0 é\nline 1 é\n"));
        assertTrue(text.endsWith("line 199998 é\nline 199999 é\n"));
        List<String> odd = text.lines().filter(l -> !l.matches("line \\d+ é")).collect(Collectors.toList());
        assertEquals(List.of("[... some of this log was left out ...]"), odd);
    }

    @Test
    void theAccountsNameAndTokenAreTakenOut() {
        String secret = "eyAidHlwIjogIkpXVCIgfQ.c2VjcmV0.c2ln";
        assertEquals("signed in as [removed], with [removed], [removed] again",
                LogText.withoutPrivate("signed in as SomePlayer, with " + secret + ", someplayer again", "SomePlayer", secret));
    }

    @Test
    void anAccountThatIsAnEmailAddressIsTakenOut() {
        assertEquals("for [removed]:", LogText.withoutPrivate("for player.one+ff@mail.example.org:", "player.one+ff@mail.example.org", ""));
    }

    @Test
    void whatOnlyLooksPrivateIsTakenOutToo() { // (an account that has signed out since, whose name nobody has any more)
        assertEquals("a [removed] b", LogText.withoutPrivate("a player.one@mail.example.org b", "", ""));
        assertEquals("a [removed] b", LogText.withoutPrivate("a eyAidHlwIjogIkpXVCIgfQ.eyJzdWIiOiI3.Zm9v-_x b", "", ""));
        assertEquals("saves of [removed]/save", LogText.withoutPrivate("saves of 76561197960287930/save", "", ""));
    }

    @Test
    void anOrdinaryLineStaysAsItIs() {
        String line = "xrc: vulkan: GPU 0: Turnip Adreno (TM) 740 (5143:43050a01, integrated, Vulkan 1.4): score 101127\n"
                + "OpenGL ES 3.2 V@0676.53 (GIT@69e13475cb, I1df7ad3aa9, 1703680572) (Date:12/27/23)\n"
                + "/data/app/~~UIYuWkDZRH-h4swH8vX93w==/io.whiterecomp.android-kxJbFePxKex3subvnQKQuA==/base.apk\n";
        assertEquals(line, LogText.withoutPrivate(line, "", ""));
        assertFalse(LogText.withoutPrivate(line, "", "").contains("[removed]"));
    }
}
