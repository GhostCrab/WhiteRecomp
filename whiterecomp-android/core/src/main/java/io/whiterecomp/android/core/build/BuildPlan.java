// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * What one **Build** does (BuildPlanner.java makes it): its units, the command that compiles each, which of them are compiled
 * already, and the two steps of the link. BuildRunner carries it out.
 */
final class BuildPlan {
    /** The units' kinds, each compiled with flags of its own. */
    enum Kind { PAGE, MATCH, RUNTIME, GLUE, HOOK }

    /**
     * One C file and its object, by their absolute paths.
     *
     * @param bytes the source's size
     */
    record Unit(Kind kind, String source, String object, long bytes) {
        /** The source's own name, which no other unit of the Bundle has. */
        String name() {
            return source.substring(source.lastIndexOf('/') + 1);
        }
    }

    private final Path folder;
    private final String madeBy;
    private final List<String> compiler;
    private final List<String> launch;
    private final List<Unit> units;
    private final Map<Kind, List<String>> flags;
    private final List<String> linkFlags;
    private final List<String> linkLibraries;

    /**
     * @param folder the Build's own, whose {@code obj} has the objects
     * @param madeBy what else than the flags decides how an object comes out: the kit, the profile
     * @param compiler how Clang is started, {@code launch} how any program of the kit is
     */
    BuildPlan(Path folder, String madeBy, List<String> compiler, List<String> launch, List<Unit> units, Map<Kind, List<String>> flags, List<String> linkFlags,
            List<String> linkLibraries) {
        this.folder = folder;
        this.madeBy = madeBy;
        this.compiler = compiler;
        this.launch = launch;
        this.units = units;
        this.flags = new EnumMap<>(flags);
        this.linkFlags = linkFlags;
        this.linkLibraries = linkLibraries;
    }

    /** All of them, in the order they are linked in. */
    List<Unit> units() {
        return units;
    }

    List<String> flags(Kind kind) {
        return flags.get(kind);
    }

    List<String> linkFlags() {
        return linkFlags;
    }

    List<String> linkLibraries() {
        return linkLibraries;
    }

    /** The command that compiles {@code unit} into {@code object}. */
    List<String> compile(Unit unit, String object) {
        return command(compiler, flags.get(unit.kind()), "-c", unit.source(), "-o", object);
    }

    // ---- what is compiled already

    /**
     * The units whose object isn't there, or is older than its source or the headers that it may read. An object that other
     * flags, another kit or another profile made is deleted first, and what this Build's are made with written down at once:
     * so a Build cut short goes on from the objects it had (game_build.sh, "stamp").
     */
    List<Unit> toCompile() throws IOException {
        for (Kind kind : Kind.values()) {
            Path stamp = objects().resolve(kind.name().toLowerCase(Locale.ROOT) + ".stamp");
            byte[] now = (madeBy + "\n" + String.join("\n", compiler) + "\n" + String.join("\n", flags.get(kind)) + "\n").getBytes(StandardCharsets.UTF_8);
            if (Files.exists(stamp) && Arrays.equals(Files.readAllBytes(stamp), now)) continue;
            Files.createDirectories(objects());
            for (Unit u : units) {
                if (u.kind() == kind) Files.deleteIfExists(Paths.get(u.object()));
            }
            Files.write(stamp, now);
        }
        long pageHeader = changed(folder.resolve("bundle/include/xrc.h"));
        long runtimeHeader = pageHeader;
        for (Path p : Folders.list(folder.resolve("bundle/runtime"), ".h")) runtimeHeader = Math.max(runtimeHeader, changed(p));
        List<Unit> left = new ArrayList<>();
        for (Unit u : units) {
            long header = u.kind() == Kind.PAGE ? pageHeader : u.kind() == Kind.HOOK ? 0 : runtimeHeader; // (a hook reads none of the Bundle's)
            if (!compiled(u, header)) left.add(u);
        }
        return left;
    }

    private static boolean compiled(Unit u, long header) throws IOException {
        Path object = Paths.get(u.object());
        if (!Files.exists(object) || Files.size(object) == 0) return false;
        long made = changed(object);
        return made > changed(Paths.get(u.source())) && made > header;
    }

    /** In nanoseconds: a small unit takes less than a millisecond's worth of a coarser clock. */
    private static long changed(Path file) throws IOException {
        return Files.getLastModifiedTime(file).to(TimeUnit.NANOSECONDS);
    }

    Path objects() {
        return folder.resolve("obj");
    }

    // ---- the link

    /** The objects as the linker takes them out of a file: more than a command line holds. */
    String linkList() {
        StringBuilder all = new StringBuilder();
        for (Unit u : units) all.append('"').append(u.object()).append("\"\n");
        return all.toString();
    }

    /** The command that has Clang say how it would link: it can't start the linker itself inside an app (docs/android-constraints.md). */
    List<String> askForLink(String list, String library) {
        List<String> command = new ArrayList<>(compiler);
        command.add("-###");
        command.addAll(linkFlags);
        command.add("-o");
        command.add(library);
        command.add("@" + list);
        command.addAll(linkLibraries);
        return command;
    }

    /** The linker's own command, out of what Clang said: its one line that begins with a space and a quote, each word quoted as for a shell. */
    Optional<List<String>> link(String said) {
        for (String line : said.split("\n")) {
            if (!line.startsWith(" \"")) continue;
            List<String> command = new ArrayList<>(launch);
            StringBuilder word = null;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '"') {
                    if (word != null) command.add(word.toString());
                    word = word == null ? new StringBuilder() : null;
                } else if (word != null) {
                    word.append(c == '\\' && i + 1 < line.length() ? line.charAt(++i) : c);
                }
            }
            return Optional.of(command);
        }
        return Optional.empty();
    }

    private static List<String> command(List<String> program, Collection<String> flags, String... rest) {
        List<String> command = new ArrayList<>(program);
        command.addAll(flags);
        command.addAll(Arrays.asList(rest));
        return command;
    }
}
