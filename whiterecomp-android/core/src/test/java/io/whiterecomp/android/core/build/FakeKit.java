// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The Toolchain kit's programs, played: a compile writes an object, {@code -###} answers as Clang 21 does, ld.lld writes a library. */
final class FakeKit implements ProcessRunner {
    interface OnCompile {
        void at(String name) throws InterruptedException;
    }

    static final byte[] LIBRARY = "a game library".getBytes(StandardCharsets.UTF_8);

    /** Every command, its words joined by spaces. */
    final List<String> commands = Collections.synchronizedList(new ArrayList<>());
    /** The sources by name, as their compilers started. */
    final List<String> compiled = Collections.synchronizedList(new ArrayList<>());
    String linked = "";
    final Set<String> killedOnce = Collections.synchronizedSet(new HashSet<>());
    String killedAlways = "";
    boolean linkQuestionFails;
    OnCompile onCompile = name -> {};
    int waitForSideBySide = 1;
    int mostAtOnce;
    private int running;
    private final Map<String, String> errors = new HashMap<>();

    /** That source, or ld.lld, fails with this message. */
    void saysAbout(String name, String error) {
        errors.put(name, error);
    }

    @Override
    public int run(List<String> command, Path output) throws IOException, InterruptedException {
        commands.add(String.join(" ", command));
        Files.write(output, new byte[0]);
        if (command.contains("-###")) {
            String list = command.stream().filter(w -> w.startsWith("@")).findFirst().orElseThrow();
            String library = command.get(command.indexOf("-o") + 1);
            say(output, "clang version 21.1.8\nTarget: aarch64-unknown-linux-android29\nInstalledDir: /kit/bin\n \"/kit/bin/ld.lld\" \"-o\" \"" + library + "\" \"" + list + "\"\n");
            return linkQuestionFails ? 1 : 0;
        }
        if (command.contains("/kit/bin/ld.lld")) {
            if (errors.containsKey("ld.lld")) return fail(output, errors.get("ld.lld"));
            linked = new String(Files.readAllBytes(Path.of(command.get(command.size() - 1).substring(1))), StandardCharsets.UTF_8);
            Files.write(Path.of(command.get(command.indexOf("-o") + 1)), LIBRARY);
            return 0;
        }
        String source = command.get(command.indexOf("-c") + 1);
        String name = source.substring(source.lastIndexOf('/') + 1);
        if (!name.equals("pgo_probe.c")) {
            compiled.add(name);
            sideBySide();
            onCompile.at(name);
        }
        if (errors.containsKey(name)) return fail(output, errors.get(name));
        if (killedOnce.remove(name)) return fail(output, "clang: error: unable to execute command: Killed\nclang: error: clang frontend command failed due to signal (use -v to see invocation)");
        if (killedAlways.equals(name)) return 137;
        Files.write(Path.of(command.get(command.indexOf("-o") + 1)), new byte[] {1});
        return 0;
    }

    private synchronized void sideBySide() throws InterruptedException {
        running++;
        mostAtOnce = Math.max(mostAtOnce, running);
        notifyAll();
        long until = System.currentTimeMillis() + 2000;
        while (mostAtOnce < waitForSideBySide && System.currentTimeMillis() < until) wait(50);
        running--;
    }

    private static int fail(Path output, String error) throws IOException {
        say(output, error + "\n");
        return 1;
    }

    private static void say(Path output, String text) throws IOException {
        Files.write(output, text.getBytes(StandardCharsets.UTF_8));
    }
}
