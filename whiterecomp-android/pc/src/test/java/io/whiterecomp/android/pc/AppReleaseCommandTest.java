// SPDX-License-Identifier: GPL-3.0-or-later
// What the release workflow gets from AppReleaseCommand: the version of a tag, and the release's notes for a file.
package io.whiterecomp.android.pc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.fetch.HttpPort;
import io.whiterecomp.android.core.update.AppVersion;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppReleaseCommandTest {
    @TempDir
    Path dir;

    private Path file(String name, String text) throws Exception {
        return Files.writeString(dir.resolve(name), text);
    }

    private static String run(Object... args) throws Exception {
        String[] a = new String[args.length];
        for (int i = 0; i < a.length; i++) a[i] = args[i].toString();
        return AppReleaseCommand.answer(a);
    }

    @Test
    void aTagGivesTheBuildItsVersion() throws Exception {
        Path none = file("tags", "toolchain-kit-v0\n");
        assertEquals("NAME=0.1.0\nCODE=100099\nBETA=false\nAPK=WhiteRecomp-v0.1.0.apk\n", run("version", "v0.1.0", none));
        assertEquals("NAME=0.2.0-beta.1\nCODE=200001\nBETA=true\nAPK=WhiteRecomp-v0.2.0-beta.1.apk\n", run("version", "v0.2.0-beta.1", none));
    }

    @Test
    void aTagThatIsNoVersionIsRefused() throws Exception {
        Path none = file("tags", "");
        for (String tag : new String[] {"v0.1", "v0.1.0-rc.1", "toolchain-kit-v0"}) {
            assertThrows(IllegalArgumentException.class, () -> run("version", tag, none), tag);
        }
    }

    @Test
    void aReleaseHasToBeNewerThanEveryOneBefore() throws Exception {
        Path tags = file("tags", "v0.2.0\r\ntoolchain-kit-v0\r\nv0.10.0-beta.2\r\n");
        for (String tag : new String[] {"v0.9.0", "v0.10.0-beta.1", "v0.10.0-beta.2"}) {
            assertTrue(assertThrows(IllegalArgumentException.class, () -> run("version", tag, tags), tag).getMessage().contains("v0.10.0-beta.2"));
        }
        run("version", "v0.10.0-beta.3", tags);
        run("version", "v0.10.0", tags);
    }

    @Test
    void theNotesNameTheFileAndWhatItWasTestedWith() throws Exception {
        Path apk = file("WhiteRecomp-v0.1.0.apk", "hello");
        String notes = run("notes", "v0.1.0", apk, file("message", "The first release.\n\n- It plays\n"));
        assertTrue(notes.startsWith("The first release.\n\n- It plays\n\n## This release\n"), notes);
        assertTrue(notes.contains("| Size | 5 bytes"), notes);
        assertTrue(notes.contains("`2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824`"), notes); // ("hello", by sha256sum)
        assertTrue(notes.contains("v0.0.43"), notes);
        assertTrue(notes.contains("`24ae59c4b4b66241d6d8d6e215bc3f5250f927b27e0d38275c8c790f092deb08`"), notes);
        assertTrue(notes.contains("toolchain-kit-v0"), notes);
        assertTrue(notes.contains("`567ee4a149106abd7c698398d3a8f0aec64ad9c5fc814fa8b8598a39dcd9292a`"), notes);
    }

    @Test
    void aPublishedReleaseIsWhatTheAppIsOfferedOnlyWithTheSameFile() throws Exception {
        Path apk = file("WhiteRecomp-v0.2.0-beta.1.apk", "hello");
        AppVersion beta = AppVersion.ofTag("v0.2.0-beta.1").orElseThrow();
        HttpPort github = (url, from) -> new HttpPort.Response(0, new ByteArrayInputStream(("[{\"tag_name\":\"v0.2.0-beta.1\",\"prerelease\":true,\"assets\":[{\"id\":1,"
                + "\"name\":\"WhiteRecomp-v0.2.0-beta.1.apk\",\"state\":\"uploaded\",\"size\":5,\"digest\":\"sha256:2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824\"}]}]")
                .getBytes(StandardCharsets.UTF_8)));
        assertEquals("the App is offered v0.2.0-beta.1\n", AppReleaseCommand.offered(beta, apk, github));
        assertThrows(IllegalArgumentException.class, () -> AppReleaseCommand.offered(beta, file("other.apk", "hallo"), github));
        assertThrows(IllegalArgumentException.class, () -> AppReleaseCommand.offered(AppVersion.ofTag("v0.1.0").orElseThrow(), apk, github));
    }

    @Test
    void withNothingToSayTheNotesAreTheFactsAlone() throws Exception {
        assertTrue(run("notes", "v0.1.0", file("WhiteRecomp-v0.1.0.apk", "hello"), file("message", "\n")).startsWith("## This release\n"));
    }

    @Test
    void theFileHasToBeTheOneThatTheAppLooksFor() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> run("notes", "v0.1.0", file("app-release.apk", "hello"), file("message", "")));
    }
}
