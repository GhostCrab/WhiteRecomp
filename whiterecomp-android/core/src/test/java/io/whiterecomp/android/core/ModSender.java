// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** The PC's program (mod-sender/), built with the compiler that comes with Windows and run without its window. */
final class ModSender {
    private ModSender() {}

    record Ran(int code, String said) {}

    private static final Map<String, byte[]> BUILT = new HashMap<>();

    private interface Compiler {
        void into(Path file) throws Exception;
    }

    /** Compiled once in each of the tests' processes: the compiler takes longer than most tests. */
    private static synchronized Path once(String name, Path file, Compiler compiler) throws Exception {
        if (!BUILT.containsKey(name)) {
            compiler.into(file);
            BUILT.put(name, Files.readAllBytes(file));
        }
        return Files.write(file, BUILT.get(name));
    }

    /** The tests that need it are skipped on a PC without that compiler. */
    static Path build(Path into) throws Exception {
        String windows = System.getenv("WINDIR");
        assumeTrue(windows != null && Files.exists(Paths.get(windows, "Microsoft.NET/Framework64/v4.0.30319/csc.exe")), "no C# compiler here");
        return once("sender", into.resolve("WhiteRecompModSender.exe"), exe -> buildNow(into));
    }

    private static void buildNow(Path into) throws Exception {
        Path script = Paths.get(System.getProperty("modSender"), "build.cmd");
        Process build = new ProcessBuilder("cmd", "/c", script.toString(), into.toString()).redirectErrorStream(true).start();
        String said = new String(build.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, build.waitFor(), said);
    }

    /** One of the tests' own programs, from the resources of mod-sender. */
    static Path compile(String source, Path into) throws Exception {
        return once(source, into, exe -> compileNow(source, exe));
    }

    private static void compileNow(String source, Path into) throws Exception {
        Path csc = Paths.get(System.getenv("WINDIR"), "Microsoft.NET/Framework64/v4.0.30319/csc.exe");
        Path from = Paths.get(ModSender.class.getResource("/mod-sender/" + source).toURI());
        Process build = new ProcessBuilder(csc.toString(), "/nologo", "/warnaserror", "/target:exe", "/out:" + into, from.toString()).redirectErrorStream(true).start();
        String said = new String(build.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, build.waitFor(), said);
    }

    static Process start(Path exe, Map<String, String> environment, String... args) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(exe.toString());
        command.addAll(Arrays.asList(args));
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().remove("RECOMPLAUNCHER_DATA");
        builder.environment().putAll(environment);
        return builder.start();
    }

    static Ran run(Path exe, Map<String, String> environment, String... args) throws Exception {
        Process process = start(exe, environment, args);
        String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), said);
        return new Ran(process.exitValue(), said);
    }

    /**
     * Windows may hold a program's file for a moment after the program ended, and JUnit, which then can't delete the temporary folder,
     * fails the test that passed (CI, 2026-12-25). So what was run is deleted here first, as soon as Windows lets go of it.
     */
    static void deleteOnceFree(Path exe) throws Exception {
        long end = System.currentTimeMillis() + 30_000;
        while (true) {
            try {
                Files.deleteIfExists(exe);
                return;
            } catch (AccessDeniedException held) {
                if (System.currentTimeMillis() > end) throw held;
                Thread.sleep(20);
            }
        }
    }
}
