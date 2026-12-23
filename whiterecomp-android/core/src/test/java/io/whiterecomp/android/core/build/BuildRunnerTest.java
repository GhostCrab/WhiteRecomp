// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): a Build carried out on fake programs and real folders: what is compiled and linked, how far it says
// it is, what a stop, a killed compiler and an error do, and the pause on a low battery.
package io.whiterecomp.android.core.build;

import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.BuildOptions;
import io.whiterecomp.android.core.fetch.StoppedException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(30)
class BuildRunnerTest {
    @TempDir
    Path folder;

    private final FakeKit kit = new FakeKit();
    private final FakeDevice device = new FakeDevice();
    private final List<String> log = Collections.synchronizedList(new ArrayList<>());
    private final List<BuildProgress> shown = Collections.synchronizedList(new ArrayList<>());

    private Consumer<BuildProgress> onShown = p -> {};

    @BeforeEach
    void unpackedBundle() throws IOException {
        BuildFolder.fill(folder);
    }

    private BuildRunner runner() {
        return new BuildRunner(folder, new BuildPlanner(folder, new BuildOptions(2, false), "kit 0", List.of("loader")), kit, device, log::add, p -> {
            shown.add(p);
            onShown.accept(p);
        });
    }

    private Path build() throws IOException {
        return runner().run();
    }

    @Test
    void itCompilesEveryUnitAndLinksThemInOrder() throws IOException {
        Path library = build();
        assertEquals(12, kit.compiled.size());
        assertArrayEquals(FakeKit.LIBRARY, Files.readAllBytes(library));
        List<String> linked = kit.linked.lines().map(l -> l.replace(folder.toString().replace('\\', '/') + "/obj/", "")).collect(toList());
        assertEquals(List.of("\"rt_android_native_app_glue.o\"", "\"m_m1.o\"", "\"ovr_ovr_game.o\"", "\"page_0001.o\"", "\"page_0002.o\"", "\"page_1001e.o\"",
                "\"xrc_main.o\"", "\"xrc_table.o\"", "\"rt_xrc_android.o\"", "\"rt_xrc_rt.o\"", "\"hook_dock.o\"", "\"hook_turnip_assets.o\""), linked);
    }

    @Test
    void aSecondRunCompilesNothingAndLinksAgain() throws IOException {
        build();
        kit.compiled.clear();
        assertTrue(Files.exists(build()));
        assertEquals(List.of(), kit.compiled);
    }

    @Test
    void theProfileIsUsedOnlyWhenTheCompilerCanReadIt() throws IOException {
        build();
        assertTrue(kit.commands.stream().filter(c -> c.contains("page_0001.c")).allMatch(c -> c.contains("-fprofile-instr-use=")));
        kit.commands.clear();
        kit.saysAbout("pgo_probe.c", "error: unsupported profile version");
        build();
        assertTrue(kit.commands.stream().filter(c -> c.contains("page_0001.c")).noneMatch(c -> c.contains("-fprofile-instr-use=")));
        assertEquals(24, kit.compiled.size()); // (other flags: everything again)
    }

    @Test
    void asManyCompilersRunAtOnceAsThePlanAllows() throws IOException {
        device.cores = 3;
        kit.waitForSideBySide = 3; // (each compiler ends once three run, or fails after a while)
        build();
        assertEquals(3, kit.mostAtOnce);
    }

    // ---- how far it is

    @Test
    void progressOnlyMovesForwardAndEndsShortOfTheWhole() throws IOException {
        build();
        int before = 0;
        for (BuildProgress p : shown) {
            assertTrue(p.percent() >= before, shown.toString());
            before = p.percent();
        }
        assertTrue(before >= 95 && before < 100, "ended at " + before);
        assertEquals(BuildProgress.Step.LINK, shown.get(shown.size() - 1).step());
        assertEquals(12, shown.get(shown.size() - 1).compiled());
    }

    @Test
    void timeLeftGoesByTheSizeOfWhatIsLeft() throws IOException {
        device.cores = 1;
        for (String page : List.of("page_0001.c", "page_0002.c", "page_1001e.c", "xrc_main.c")) {
            Files.write(folder.resolve("bundle/gen/src/" + page), new byte[4_000_000]);
        }
        kit.onCompile = name -> device.now += 60_000;
        build();
        // (after two of the four that count, in two minutes, two minutes are left, and a little for the small ones)
        BuildProgress halfway = shown.stream().filter(p -> p.compiled() == 2 && p.secondsLeft() >= 0).reduce((a, b) -> a).orElseThrow();
        assertTrue(halfway.secondsLeft() >= 110 && halfway.secondsLeft() <= 150, halfway.toString());
        assertTrue(halfway.percent() >= 44 && halfway.percent() <= 50, halfway.toString());
    }

    @Test
    void withLinkTimeOptimizationTheLinkIsMostOfTheWork() throws IOException {
        new BuildRunner(folder, new BuildPlanner(folder, new BuildOptions(2, true), "kit 0", List.of("loader")), kit, device, log::add, shown::add).run();
        BuildProgress link = shown.get(shown.size() - 1);
        assertEquals(BuildProgress.Step.LINK, link.step());
        assertTrue(link.percent() >= 30 && link.percent() <= 40, link.toString());
        assertEquals(link.percent() + " %, putting the game together. This is the longest step.", link.line());
    }

    @Test
    void aBuildThatGoesOnBeginsWhereItWas() throws IOException {
        build();
        Files.delete(folder.resolve("obj/page_0001.o"));
        shown.clear();
        build();
        assertTrue(shown.stream().filter(p -> p.step() == BuildProgress.Step.COMPILE).allMatch(p -> p.compiled() >= 11 && p.percent() > 80), shown.toString());
    }

    // ---- stopped, killed, wrong

    @Test
    void aStopKillsWhatRunsAndTheNextRunGoesOnFromTheObjects() throws IOException {
        device.cores = 1;
        BuildRunner runner = runner();
        kit.onCompile = name -> {
            if (kit.compiled.size() == 5) {
                runner.stop();
                throw new InterruptedException(); // (as a killed program ends for whoever waits for it)
            }
        };
        assertThrows(StoppedException.class, runner::run);
        assertEquals(5, kit.compiled.size());
        assertFalse(Files.exists(folder.resolve("obj/libmain.so")));
        kit.onCompile = name -> {};
        build();
        assertEquals(12, kit.compiled.stream().distinct().count());
        assertEquals(13, kit.compiled.size()); // (only the one cut short was compiled twice)
    }

    @Test
    void aStopBeforeItBeganDoesNothing() {
        BuildRunner runner = runner();
        runner.stop();
        assertThrows(StoppedException.class, runner::run);
        assertEquals(List.of(), kit.commands);
    }

    @Test
    void halfAnObjectIsNeverTakenForOne() throws IOException {
        // (what a power cut leaves: the compiler's output under its own name, not yet the object's)
        Files.createDirectories(folder.resolve("obj"));
        Files.write(folder.resolve("obj/page_0001.o.part"), new byte[] {1});
        Files.write(folder.resolve("obj/page_0002.o-b0c04f9b.part.tmp"), new byte[] {1});
        build();
        assertTrue(kit.compiled.contains("page_0001.c"));
        assertFalse(Files.exists(folder.resolve("obj/page_0001.o.part")));
        assertFalse(Files.exists(folder.resolve("obj/page_0002.o-b0c04f9b.part.tmp")));
    }

    @Test
    void anErrorEndsItWithTheFileAndWhatTheCompilerSaid() {
        kit.saysAbout("page_0002.c", "page_0002.c:7:1: error: unknown type name 'u33'");
        BuildException e = assertThrows(BuildException.class, this::build);
        assertEquals("page_0002.c doesn't compile. The log has what the compiler said.", e.getMessage());
        assertTrue(log.contains("  page_0002.c:7:1: error: unknown type name 'u33'"), log.toString());
        assertFalse(Files.exists(folder.resolve("obj/libmain.so")));
    }

    @Test
    void aCompilerKilledForItsMemoryRunsAgainAloneAfterTheRest() throws IOException {
        kit.killedOnce.add("page_0001.c");
        kit.killedOnce.add("page_0002.c");
        build();
        assertEquals(List.of("page_0001.c", "page_0002.c"), kit.compiled.subList(12, 14).stream().sorted().collect(toList()));
        assertTrue(Files.exists(folder.resolve("obj/page_0001.o")));
    }

    @Test
    void aCompilerThatIsKilledAgainEndsItAndSaysWhatIsLikely() {
        kit.killedAlways = "page_0001.c";
        BuildException e = assertThrows(BuildException.class, this::build);
        assertEquals("The compiler was stopped at page_0001.c, most likely because this device ran out of memory. Close other apps and try again.", e.getMessage());
    }

    @Test
    void aFullStorageIsSaidPlainly() {
        kit.saysAbout("page_0002.c", "error: unable to open output file: No space left on device");
        kit.onCompile = name -> device.free = 1_000_000; // (there was room as it began)
        assertEquals("This device's own storage is full. Make some room and try again.", assertThrows(BuildException.class, this::build).getMessage());
    }

    @Test
    void tooLittleRoomIsSaidBeforeAnythingIsCompiled() {
        device.free = 100_000_000;
        BuildException e = assertThrows(BuildException.class, this::build);
        assertTrue(e.getMessage().startsWith("Not enough room on this device's own storage: "), e.getMessage());
        assertEquals(List.of(), kit.compiled);
    }

    @Test
    void aLinkThatFailsSaysWhatTheLinkerSaid() {
        kit.saysAbout("ld.lld", "ld.lld: error: undefined symbol: xrc_gone");
        BuildException e = assertThrows(BuildException.class, this::build);
        assertEquals("The game can't be put together. The log has what the linker said.", e.getMessage());
        assertTrue(log.contains("  ld.lld: error: undefined symbol: xrc_gone"), log.toString());
    }

    @Test
    void aLinkCommandThatComesWithAnErrorIsNotRun() {
        kit.linkQuestionFails = true;
        assertThrows(BuildException.class, this::build);
        assertTrue(kit.commands.stream().noneMatch(c -> c.startsWith("loader /kit/bin/ld.lld")), kit.commands.toString());
    }

    // ---- the battery

    @Test
    void onALowBatteryWithNoChargerItWaitsAndGoesOnByItself() throws IOException {
        device.cores = 2;
        kit.onCompile = name -> {
            if (kit.compiled.size() == 3) device.batteryLow = true;
        };
        onShown = p -> {
            if (p.paused()) device.batteryLow = false; // (a charger is plugged in)
        };
        build();
        assertEquals(12, kit.compiled.size());
        List<Boolean> paused = shown.stream().map(BuildProgress::paused).collect(toList());
        assertTrue(paused.contains(true), "it never said that it waits");
        assertFalse(paused.get(paused.size() - 1));
    }

    @Test
    void aStopEndsThePauseToo() {
        device.batteryLow = true;
        BuildRunner runner = runner();
        device.onPause = runner::stop;
        assertThrows(StoppedException.class, runner::run);
        assertEquals(List.of(), kit.compiled);
    }
}
