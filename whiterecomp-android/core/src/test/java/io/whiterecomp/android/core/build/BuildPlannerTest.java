// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core): what the App's Build compiles, with which flags and in which order, held to device-checks/game_build.sh, whose own
// flags on-device-build.sh --flags-only holds to Upstream's Odin sources; how many compilers run side by side; and what is compiled again.
package io.whiterecomp.android.core.build;

import static java.util.stream.Collectors.toList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.BuildOptions;
import io.whiterecomp.android.core.build.BuildPlan.Kind;
import io.whiterecomp.android.core.build.BuildPlan.Unit;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildPlannerTest {
    private static final List<String> LOADER = List.of("/system/bin/linker64");

    @TempDir
    Path folder;

    @BeforeEach
    void unpackedBundle() throws IOException {
        BuildFolder.fill(folder);
    }

    private BuildPlan plan(BuildOptions options) throws IOException {
        return new BuildPlanner(folder, options, "kit 0", LOADER).plan(true, 4);
    }

    private BuildPlan plan() throws IOException {
        return plan(new BuildOptions(2, false));
    }

    // ---- held to game_build.sh

    private static List<String> gameBuild(Path in, Map<String, String> env, String... arguments) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>(List.of("sh", Path.of("../device-checks/game_build.sh").toRealPath().toString().replace('\\', '/')));
        command.addAll(List.of(arguments));
        ProcessBuilder b = new ProcessBuilder(command).directory(in.toFile()).redirectErrorStream(true);
        b.environment().putAll(env);
        Process p = b.start();
        List<String> lines = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines().collect(toList());
        assertEquals(0, p.waitFor(), String.join("\n", lines));
        return lines;
    }

    @Test
    void itCompilesTheUnitsOfGameBuildInItsOrder() throws Exception {
        String root = folder.toString().replace('\\', '/');
        List<String> units = plan().units().stream()
                .map(u -> (u.kind().name().toLowerCase(Locale.ROOT) + " " + u.source() + " " + u.object()).replace(root, "."))
                .collect(toList());
        assertEquals(gameBuild(folder, Map.of(), "--print-units", "."), units);
        assertEquals(12, units.size());
    }

    @Test
    void itPassesTheFlagsOfGameBuildForEveryLevelWithAndWithoutLinkTimeOptimization() throws Exception {
        for (BuildOptions options : List.of(new BuildOptions(2, false), new BuildOptions(1, false), new BuildOptions(3, true))) {
            List<String> expected = gameBuild(folder, Map.of("OPT", options.level() + "", "LTO", options.linkTime() ? "1" : "0", "JOBS", "4"), "--print-flags");
            BuildPlan plan = plan(options);
            List<String> ours = new ArrayList<>();
            for (Kind k : List.of(Kind.PAGE, Kind.MATCH, Kind.RUNTIME, Kind.GLUE, Kind.HOOK)) {
                ours.add(k.name().toLowerCase(Locale.ROOT) + " " + String.join(" ", plan.flags(k)));
            }
            ours.add("link " + String.join(" ", plan.linkFlags()) + " " + String.join(" ", plan.linkLibraries()));
            ours.replaceAll(l -> l.replace(folder.toString().replace('\\', '/'), "/ROOT"));
            assertEquals(expected, ours);
        }
    }

    @Test
    void everyProgramOfTheKitStartsThroughAndroidsLoader() throws IOException {
        BuildPlan plan = plan();
        String root = folder.toString().replace('\\', '/');
        Unit page = plan.units().stream().filter(u -> u.kind() == Kind.PAGE).findFirst().orElseThrow();
        List<String> command = plan.compile(page, page.object() + ".part");
        assertEquals(List.of("/system/bin/linker64", root + "/kit/bin/clang", "-no-canonical-prefixes"), command.subList(0, 3));
        assertEquals(List.of("-c", page.source(), "-o", page.object() + ".part"), command.subList(command.size() - 4, command.size()));
        // (the compiler can't start the linker inside an app: it only says how)
        List<String> link = plan.askForLink("/x/link.rsp", "/x/libmain.so");
        assertTrue(link.contains("-###") && link.contains("@/x/link.rsp"), link.toString());
        assertEquals(List.of("/system/bin/linker64", "/k/ld.lld", "-o", "a \"b\" $c\\d", "@/x/link.rsp"),
                plan.link("clang version 21\nInstalledDir: /k\n \"/k/ld.lld\" \"-o\" \"a \\\"b\\\" \\$c\\\\d\" \"@/x/link.rsp\"\n").orElseThrow());
        assertFalse(plan.link("clang: error: no such file\n").isPresent());
    }

    @Test
    void withoutTheProfileNoUnitNamesIt() throws IOException {
        BuildPlan plan = new BuildPlanner(folder, new BuildOptions(2, false), "kit 0", LOADER).plan(false, 4);
        for (Kind k : Kind.values()) {
            assertFalse(String.join(" ", plan.flags(k)).contains("profile"), k.name());
        }
    }

    // ---- parallel jobs

    @Test
    void asManyCompilersRunAsThereAreCoresAndHalfGigabytesFree() {
        long mb = 1 << 20;
        assertEquals(8, BuildPlanner.jobs(8, 4400 * mb));
        assertEquals(6, BuildPlanner.jobs(8, 3500 * mb));
        assertEquals(4, BuildPlanner.jobs(4, 9000 * mb));
        assertEquals(1, BuildPlanner.jobs(8, 100 * mb));
    }

    // ---- what is compiled again

    private static final FileTime EARLIER = FileTime.fromMillis(1_700_000_000_000L);
    private static final FileTime LATER = FileTime.fromMillis(1_700_000_100_000L);
    private static final FileTime LAST = FileTime.fromMillis(1_700_000_200_000L);

    /** Every unit compiled after its source was unpacked. */
    private void allBuilt() throws IOException {
        for (Path p : Folders.walk(folder)) Files.setLastModifiedTime(p, EARLIER);
        for (Unit u : plan().toCompile()) Files.write(Path.of(u.object()), new byte[] {1});
        for (Unit u : plan().units()) Files.setLastModifiedTime(Path.of(u.object()), LATER);
    }

    private List<String> toCompile() throws IOException {
        return plan().toCompile().stream().map(Unit::name).collect(toList());
    }

    @Test
    void withNoObjectsEverythingIsCompiled() throws IOException {
        assertEquals(12, toCompile().size());
    }

    @Test
    void whatIsCompiledAlreadyIsPassedOver() throws IOException {
        allBuilt();
        assertEquals(List.of(), toCompile());
        Files.delete(folder.resolve("obj/page_0001.o"));
        assertEquals(List.of("page_0001.c"), toCompile());
    }

    @Test
    void aNewerSourceIsCompiledAgainAndANewerHeaderWithAllThatReadIt() throws IOException {
        allBuilt();
        Files.setLastModifiedTime(folder.resolve("hooks/dock.c"), LAST);
        assertEquals(List.of("dock.c"), toCompile());
        Files.setLastModifiedTime(folder.resolve("bundle/runtime/xrc_rt.h"), LAST);
        assertEquals(List.of("ovr_game.c", "xrc_table.c", "android_native_app_glue.c", "m1.c", "xrc_android.c", "xrc_rt.c", "dock.c").stream().sorted().collect(toList()),
                toCompile().stream().sorted().collect(toList()));
        Files.setLastModifiedTime(folder.resolve("bundle/include/xrc.h"), LAST);
        assertEquals(11, toCompile().size()); // (all but the other hook, which reads none of the Bundle's headers)
    }

    @Test
    void otherOptionsAnotherKitOrANewerProfileCompileEverythingAgain() throws IOException {
        allBuilt();
        assertEquals(12, plan(new BuildOptions(3, false)).toCompile().size());
        allBuilt();
        assertEquals(12, new BuildPlanner(folder, new BuildOptions(2, false), "kit 1", LOADER).plan(true, 4).toCompile().size());
        allBuilt();
        Files.setLastModifiedTime(folder.resolve("bundle/pgo/ff13.profdata"), LAST);
        assertEquals(12, toCompile().size());
    }

    @Test
    void aBuildWithOtherOptionsThatWasCutShortGoesOnFromTheObjectsItHad() throws IOException {
        allBuilt();
        List<Unit> units = plan(new BuildOptions(3, false)).toCompile();
        Files.write(Path.of(units.get(0).object()), new byte[] {1}); // (compiled now, so newer than its source)
        assertEquals(units.subList(1, units.size()), plan(new BuildOptions(3, false)).toCompile());
    }

    @Test
    void anEmptyObjectIsNone() throws IOException {
        allBuilt();
        Files.write(folder.resolve("obj/page_0002.o"), new byte[0]);
        assertEquals(List.of("page_0002.c"), toCompile());
    }
}
