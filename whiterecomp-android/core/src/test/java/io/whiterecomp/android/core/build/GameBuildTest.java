// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): a whole Build on fake programs and real folders: the library, its record and what Home says after it,
// what the history keeps, and which Builds go on by themselves.
package io.whiterecomp.android.core.build;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.BuildOptions;
import io.whiterecomp.android.core.BuildRecord;
import io.whiterecomp.android.core.GameRun;
import io.whiterecomp.android.core.build.BuildHistory.Entry;
import io.whiterecomp.android.core.build.BuildHistory.Result;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class GameBuildTest {
    private static final GameHooks HOOKS = new GameHooks(Map.of("dock.c", bytes("int dock;\n"), "frames.c", bytes("int frames;\n")));
    private static final BuildRecord MAKE = new BuildRecord("v0.0.43", "toolchain-kit-v0", new BuildOptions(2, false), HOOKS.id());

    @TempDir
    Path files;

    private final FakeKit kit = new FakeKit();
    private final FakeDevice device = new FakeDevice();

    @BeforeEach
    void prepared() throws IOException {
        BuildFolder.fill(files.resolve("build"));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private String text(String file) throws IOException {
        return new String(Files.readAllBytes(files.resolve(file)), StandardCharsets.UTF_8);
    }

    private GameBuild build(BuildRecord make) {
        return new GameBuild(files, make, HOOKS, List.of("loader"), kit, device, p -> {});
    }

    private Entry asked(BuildRecord make) throws IOException {
        GameBuild.want(files);
        return build(make).run();
    }

    @Test
    void theLibraryIsInItsPlaceWithItsRecordBesideIt() throws IOException {
        assertEquals(Result.DONE, asked(MAKE).result());
        assertArrayEquals(FakeKit.LIBRARY, Files.readAllBytes(files.resolve("game/libmain.so")));
        assertEquals(Optional.of(MAKE), BuildRecord.parse(text("game/build-record.txt")));
        assertFalse(GameBuild.wanted(files));
    }

    @Test
    void aBuildThatFailsLeavesTheGameThatWasThere() throws IOException {
        asked(MAKE);
        kit.saysAbout("page_0001.c", "error: no");
        BuildRecord other = new BuildRecord("v0.0.44", "toolchain-kit-v0", new BuildOptions(1, false), HOOKS.id());
        Entry failed = asked(other);
        assertEquals(Result.FAILED, failed.result());
        assertEquals("page_0001.c doesn't compile. The log has what the compiler said.", failed.problem());
        assertEquals(Optional.of(MAKE), BuildRecord.parse(text("game/build-record.txt")));
        assertTrue(Files.exists(files.resolve("game/libmain.so")));
        assertFalse(GameBuild.wanted(files)); // (it would only fail again)
    }

    @Test
    void theHooksOfThisAppAreCompiledAndOldOnesAreGone() throws IOException {
        asked(MAKE);
        assertTrue(kit.compiled.contains("frames.c"));
        assertFalse(kit.compiled.contains("turnip_assets.c")); // (an older App's, which this one doesn't have)
        kit.compiled.clear();
        asked(MAKE);
        assertEquals(List.of(), kit.compiled); // (the same ones aren't written again)
    }

    @Test
    void otherHooksHaveAnotherName() {
        assertNotEquals(HOOKS.id(), new GameHooks(Map.of("dock.c", bytes("int dock2;\n"), "frames.c", bytes("int frames;\n"))).id());
        assertEquals(HOOKS.id(), new GameHooks(Map.of("frames.c", bytes("int frames;\n"), "dock.c", bytes("int dock;\n"))).id());
    }

    @Test
    void theLastGamesMarksSayThatTheLibraryIsAnother() throws IOException {
        Files.write(files.resolve(GameRun.PATH), bytes(GameRun.started(7, 5) + GameRun.cannotLoad("bad")));
        asked(MAKE);
        assertTrue(GameRun.parse(text(GameRun.PATH)).newLibrary());
    }

    /** What there is to tell of it comes later, and is about that game. */
    @Test
    void aGameThatRunsAsTheBuildEndsIsToldOfWhenItEnds() throws IOException {
        String marks = GameRun.started(7, 5);
        Files.write(files.resolve(GameRun.PATH), bytes(marks));
        device.gameRuns = true;
        assertEquals(Result.DONE, asked(MAKE).result());
        assertEquals(marks, text(GameRun.PATH));
    }

    @Test
    void withNoGameSoFarThereAreNoMarks() throws IOException {
        asked(MAKE);
        assertFalse(Files.exists(files.resolve(GameRun.PATH)));
    }

    // ---- the ways it ends early

    @Test
    void oneThatWasCancelledIsNotWantedAnyMore() throws IOException {
        GameBuild build = build(MAKE);
        GameBuild.want(files);
        kit.onCompile = name -> {
            build.cancel();
            throw new InterruptedException();
        };
        assertEquals(Result.CANCELLED, build.run().result());
        assertFalse(GameBuild.wanted(files));
        assertFalse(Files.exists(files.resolve("game/libmain.so")));
    }

    /** What it needs would have come over a metered connection, and the Player said no: so it doesn't begin on another day either. */
    @Test
    void oneThatNeverBeganCanBeTakenBack() throws IOException {
        GameBuild.want(files);
        GameBuild.unwant(files);
        assertFalse(GameBuild.wanted(files));
        GameBuild.unwant(files); // (none is)
        assertEquals(Optional.empty(), GameBuild.history(files).last());
    }

    @Test
    void oneThatAndroidEndedIsStillWantedAndCutShort() throws IOException {
        GameBuild build = build(MAKE);
        GameBuild.want(files);
        kit.onCompile = name -> {
            build.interrupt();
            throw new InterruptedException();
        };
        build.run();
        assertTrue(GameBuild.wanted(files));
        assertEquals(Result.CUT_SHORT, GameBuild.history(files).last().orElseThrow().result());
    }

    // ---- the history

    @Test
    void theHistoryHasTheNewestFirstWithTheirTimesAndLogs() throws IOException {
        device.cores = 1; // (one compiler at a time, a second each)
        kit.onCompile = name -> device.now += 1000;
        asked(MAKE);
        device.now += 60_000;
        kit.saysAbout("dock.c", "dock.c:1: error: no");
        BuildRecord slow = new BuildRecord("v0.0.43", "toolchain-kit-v0", new BuildOptions(3, true), HOOKS.id());
        asked(slow);
        List<Entry> all = GameBuild.history(files).entries();
        assertEquals(2, all.size());
        assertEquals(slow, all.get(0).madeFrom());
        assertEquals(Result.FAILED, all.get(0).result());
        Entry first = all.get(1);
        assertEquals(12, first.units());
        assertEquals(12, first.compiled());
        assertEquals("12 s: compile 12 s", first.times());
        String log = new String(Files.readAllBytes(GameBuild.history(files).log(all.get(0).began())), StandardCharsets.UTF_8);
        assertEquals(Optional.of(GameBuild.history(files).log(all.get(0).began())), GameBuild.history(files).newestLog());
        assertTrue(log.startsWith("WhiteRecomp 1.2.3 on a Test Handheld, Android 13"), log);
        assertTrue(log.contains("  dock.c:1: error: no"), log);
        assertTrue(log.contains("dock.c doesn't compile. The log has what the compiler said."), log);
    }

    @Test
    void onlyTheLastTwentyAreKept() throws IOException {
        for (int i = 0; i < 22; i++) {
            device.now += 1000;
            asked(MAKE);
        }
        List<Entry> all = GameBuild.history(files).entries();
        assertEquals(20, all.size());
        assertTrue(all.stream().allMatch(e -> Files.exists(GameBuild.history(files).log(e.began()))));
        try (java.util.stream.Stream<Path> logs = Files.list(files.resolve("builds")).filter(p -> p.toString().endsWith(".log"))) {
            assertEquals(20, logs.count());
        }
    }

    // ---- what the Launcher reads of it

    @Test
    void theLauncherReadsHowFarItIs() throws IOException {
        assertEquals(BuildProgress.BEGINNING, GameBuild.progress(files));
        asked(MAKE);
        assertEquals(12, GameBuild.progress(files).compiled());
        GameBuild.want(files);
        assertEquals(BuildProgress.BEGINNING, GameBuild.progress(files)); // (not the last one's)
    }

    @Test
    void howFarItIsInWords() {
        assertEquals("44 %, 132 of 300 files, about 3 min left", new BuildProgress(BuildProgress.Step.COMPILE, 132, 300, 44, 190, false).line());
        assertEquals("98 %, 299 of 300 files, less than a minute left", new BuildProgress(BuildProgress.Step.COMPILE, 299, 300, 98, 20, false).line());
        assertEquals("2 %, 1 of 300 files", new BuildProgress(BuildProgress.Step.COMPILE, 1, 300, 2, -1, false).line());
        assertEquals("Paused: the battery is low. It goes on once a charger is plugged in.",
                new BuildProgress(BuildProgress.Step.COMPILE, 132, 300, 44, 190, true).line());
    }

    @Test
    void howFarItIsForAPageWithABar() {
        BuildProgress compiling = new BuildProgress(BuildProgress.Step.COMPILE, 132, 300, 44, 190, false);
        assertEquals("132 of 300 files", compiling.work());
        assertEquals("about 3 min left", compiling.timeLeft());
        assertEquals("", new BuildProgress(BuildProgress.Step.COMPILE, 1, 300, 2, -1, false).timeLeft());
        BuildProgress paused = new BuildProgress(BuildProgress.Step.COMPILE, 132, 300, 44, 190, true);
        assertEquals(paused.line(), paused.work());
        assertEquals("", paused.timeLeft());
        assertEquals("Putting the game together. This is the longest step.", new BuildProgress(BuildProgress.Step.LINK, 300, 300, 60, 100, false).work());
    }
}
