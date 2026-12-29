// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the one file the Player shares, whole, and that nothing of the Steam account or a save is in it.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.update.UpdateSettings;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LogReportTest {
    private static final Instant NOW = Instant.parse("2026-12-23T04:10:00Z");
    private static final String TOKEN = "eyAidHlwIjogIkpXVCIgfQ.eyJzdWIiOiI3NjU2MTE5In0.c2lnbmF0dXJl";

    private final FakeStorage storage = new FakeStorage();
    private final FakeLog buildLog = new FakeLog();
    private final FakeLog gameLog = new FakeLog();
    private Optional<BadGame> badGame = Optional.empty();
    private String account = "";
    private String updatesTab = ""; // (what is kept of Settings' Updates tab)
    private final UpdateSettings updates = new UpdateSettings(new UpdateSettings.Store() {
        @Override
        public String read() {
            return updatesTab;
        }

        @Override
        public void write(String text) {
            updatesTab = text;
        }
    });

    private String report() throws IOException {
        storage.free.put("/storage/emulated/0", 100_000_000_000L);
        Readiness readiness = Readiness.look(new Readiness.Device("QCS8550", 0x403000, "Adreno (TM) 740", "V@0676.53", 7_540_269_056L), storage, 0);
        return new LogReport("0.1.0-dev", "Retroid Pocket Nova, Android 13", readiness, buildLog, badGame, "Shader combinations: 5.", "English: 28 smaller, 70 original, 8 missing.", gameLog).text(steam(), updates, NOW, ZoneId.of("America/Los_Angeles"));
    }

    private SteamAccount steam() {
        return new SteamAccount(new SteamAccount.Store() {
            @Override
            public String read() {
                return account;
            }

            @Override
            public void write(String text) {
                account = text;
            }
        });
    }

    @Test
    void everythingIsInItInOrder() throws IOException {
        buildLog.text = "302 files\nBuilt\n";
        buildLog.writtenAt = Instant.parse("2026-12-22T20:00:00Z").toEpochMilli();
        badGame = Optional.of(new BadGame(Instant.parse("2026-12-22T21:00:00Z").toEpochMilli(), 5, "The game crashed.", "signal 11\n"));
        gameLog.text = "all well\n";
        gameLog.writtenAt = Instant.parse("2026-12-23T04:00:00Z").toEpochMilli();
        assertEquals(String.join("\n",
                "WhiteRecomp 0.1.0-dev, for Upstream's v0.0.44",
                "Retroid Pocket Nova, Android 13",
                "Shared on 2026-12-22 20:10",
                "",
                "==== This device",
                "This device is supported.",
                "Processor: Snapdragon 8 Gen 2 (QCS8550)",
                "Vulkan: 1.3",
                "Graphics driver: Adreno (TM) 740, V@0676.53",
                "Memory: 7.5 GB",
                "Free space: App storage: 100 GB free",
                "",
                "==== The last Build's log (2026-12-22 12:00)",
                "302 files",
                "Built",
                "",
                "==== The last game that ended badly: The game crashed. (started 2026-12-22 13:00)",
                "signal 11",
                "",
                "==== Shaders",
                "Shader combinations: 5.",
                "",
                "==== Cutscenes",
                "English: 28 smaller, 70 original, 8 missing.",
                "",
                "==== The last game's log, ff13.log (2026-12-22 20:00)",
                "all well",
                ""), report());
    }

    @Test
    void whatIsNotThereIsSaid() throws IOException {
        String report = report();
        assertTrue(report.contains("==== The last Build's log\n(none)\n"), report);
        assertTrue(report.contains("==== The last game's log, ff13.log\n(none)\n"), report);
        assertFalse(report.contains("ended badly"), report);
    }

    @Test
    void theCrashedGamesLogIsNotInItTwice() throws IOException {
        gameLog.text = "signal 11\n";
        gameLog.writtenAt = 5_000_000;
        badGame = Optional.of(new BadGame(4_000_000, 5_000_000, "The game crashed.", "signal 11\n"));
        String report = report();
        assertEquals(report.indexOf("signal 11"), report.lastIndexOf("signal 11"), report);
        assertTrue(report.contains("==== The last game's log, ff13.log (1969-12-31 17:23)\n(the same, above)\n"), report);
    }

    @Test
    void aProblemOfTheDeviceIsInIt() throws IOException {
        storage.gameIn(FakeStorage.APP + "/FINAL FANTASY XIII");
        Readiness old = Readiness.look(new Readiness.Device("SM8550", 0x400000, "Adreno (TM) 740", "", 12_000_000_000L), storage, 0);
        String text = new LogReport("1", "x", old, buildLog, badGame, "Shader combinations: 5.", "English: 28 smaller, 70 original, 8 missing.", gameLog).text(new SteamAccount(none()), updates, NOW, ZoneId.of("UTC"));
        assertTrue(text.contains("\nThis device can't run the game.\n"), text);
        assertTrue(text.contains("\nVulkan: 1.0. The game needs Vulkan 1.1 or newer.\n"), text);
    }

    @Test
    void nothingPrivateIsInIt() throws IOException {
        for (String name : new String[] {"SomePlayer", "player.one@mail.example.org"}) {
            account = "account=" + name + "\ntoken=" + TOKEN + "\n";
            // (none of these logs has ever held any of it: this is the last net)
            buildLog.text = "HOME=/data/" + name + "\n" + TOKEN + "\n";
            badGame = Optional.of(new BadGame(1, 1, "The game crashed.", "steam: " + name.toUpperCase(Locale.ROOT) + " 76561197960287930\n"));
            gameLog.text = "xrc: steam: user " + name + " token=" + TOKEN + "\n";
            String report = report().toLowerCase(Locale.ROOT);
            assertFalse(report.contains(name.toLowerCase(Locale.ROOT)), report);
            assertFalse(report.contains(TOKEN.toLowerCase(Locale.ROOT)), report);
            assertFalse(report.contains("76561197960287930"), report);
            assertTrue(report.contains("xrc: steam: user [removed] token=[removed]"), report);
        }
    }

    @Test
    void theGitHubTokenIsNotInIt() throws IOException {
        // (the older kind has nothing to tell it by: only the App knows that it is one)
        for (String token : new String[] {"github_pat_11ABCDEFG0abcdefghijkl_MNOPQRSTUV", "0123456789abcdef0123456789abcdef01234567"}) {
            assertTrue(updates.keepToken(token));
            buildLog.text = "GET https://api.github.com/ with Bearer " + token + "\n";
            String report = report();
            assertFalse(report.contains(token), report);
            assertTrue(report.contains("with Bearer [removed]\n"), report);
        }
    }

    @Test
    void aLogThatCannotBeReadDoesNotStopTheRest() throws IOException {
        gameLog.text = "all well\n";
        gameLog.writtenAt = 1;
        LogText.File broken = new LogText.File() {
            @Override
            public long writtenAt() {
                return 1;
            }

            @Override
            public long size() {
                return 10;
            }

            @Override
            public byte[] read(long from, int most) throws IOException {
                throw new IOException("gone");
            }
        };
        String text = new LogReport("1", "x", Readiness.look(new Readiness.Device("", 0, "", "", 0), storage, 0), broken, badGame, "Shader combinations: 5.", "English: 28 smaller, 70 original, 8 missing.", gameLog)
                .text(new SteamAccount(none()), updates, NOW, ZoneId.of("UTC"));
        assertTrue(text.contains("(can't be read: gone)\n"), text);
        assertTrue(text.contains("all well\n"), text);
    }

    /** The Builds page shares a Build's log by itself: as much is taken out of that one. */
    @Test
    void nothingPrivateIsInABuildsLogEither() throws IOException {
        account = "account=SomePlayer\ntoken=" + TOKEN + "\n";
        assertTrue(updates.keepToken("0123456789abcdef0123456789abcdef01234567"));
        buildLog.text = "302 files\nHOME=/data/someplayer\nBearer 0123456789abcdef0123456789abcdef01234567\n" + TOKEN + "\n";
        assertEquals("302 files\nHOME=/data/[removed]\nBearer [removed]\n[removed]\n", LogReport.ofBuild(buildLog, steam(), updates));
    }

    private static SteamAccount.Store none() {
        return new SteamAccount.Store() {
            @Override
            public String read() {
                return "";
            }

            @Override
            public void write(String text) {}
        };
    }
}
