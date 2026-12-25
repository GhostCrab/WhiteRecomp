// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Two changed sets of the same game held against each other, the App's and Upstream's launcher's, archive by archive: which
 * entries each changes, and each changed entry's bytes once unpacked. An entry is changed when the set's list has it at
 * another place or size than the game's. Then the sets' files themselves are held against each other byte for byte, which
 * says more than the entries need. For the PC command ModFilesCommand; the App never calls it.
 */
public final class SetComparison {
    /** What was found: a line for each archive, and the differences. */
    public record Report(List<String> lines, List<String> differences) {}

    private static final Pattern ZONE = Pattern.compile("zone/white_(.+)_img\\.win32\\.bin");

    private final ModFiles.GameData game;
    private final List<String> lines = new ArrayList<>();
    private final List<String> differences = new ArrayList<>();

    private SetComparison(ModFiles.GameData game) {
        this.game = game;
    }

    /** @param game the folder "FINAL FANTASY XIII" that both were made from */
    public static Report of(Path ours, Path theirs, Path game) throws IOException {
        return of(ours, theirs, ModFiles.in(game));
    }

    /** The same for sets made from the game's files as they are opened, HD Textures' copies where there are some. */
    public static Report of(Path ours, Path theirs, ModFiles.GameData game) throws IOException {
        SetComparison comparison = new SetComparison(game);
        comparison.compare(ours, theirs);
        return new Report(comparison.lines, comparison.differences);
    }

    /** One line of a manifest. */
    private record Pair(String list, String archive, String size) {}

    private static Map<String, Pair> manifest(Path set) throws IOException {
        Map<String, Pair> pairs = new LinkedHashMap<>();
        if (!Files.exists(set.resolve(ModFiles.MANIFEST))) return pairs;
        for (String line : Files.readAllLines(set.resolve(ModFiles.MANIFEST))) {
            String[] parts = line.trim().split(" ");
            if (parts.length == 3) pairs.put(parts[1], new Pair(parts[0], parts[1], parts[2]));
        }
        return pairs;
    }

    private void compare(Path ours, Path theirs) throws IOException {
        Map<String, Pair> mine = manifest(ours), other = manifest(theirs);
        Set<String> archives = new LinkedHashSet<>(mine.keySet());
        archives.addAll(other.keySet());
        for (String archive : archives) {
            Pair a = mine.get(archive), b = other.get(archive);
            if (a == null || b == null) {
                differences.add(archive + " is in " + (a == null ? "theirs" : "ours") + " alone");
                continue;
            }
            if (!a.equals(b)) differences.add(archive + ": the manifests' lines differ: " + a + " and " + b);
            entries(ours, theirs, a);
        }
        files(ours, theirs);
    }

    /** The list of an archive as a set has it: its own file, the game's, or for a zone an entry of the region's main archive. */
    private byte[] list(Path set, String archive, boolean original) throws IOException {
        Matcher zone = ZONE.matcher(archive);
        if (!zone.matches()) {
            // (sys/white_img<r> and sys/white_scr<r> have their lists in sys/filelist<r> and sys/filelist_scr<r>)
            String list = archive.replace("white_img", "filelist").replace("white_scr", "filelist_scr");
            Path own = set.resolve(list);
            return Files.readAllBytes(!original && Files.exists(own) ? own : game.file(list));
        }
        String name = zone.group(1);
        String region = name.substring(name.length() - 1);
        String main = "sys/white_img" + region + ".win32.bin";
        try (GameArchive all = open(set, main, original)) {
            String path = "zone/filelist_" + name + ".win32.bin";
            for (GameArchive.Entry entry : all.entries()) {
                if (entry.path().equals(path)) return all.read(entry);
            }
        }
        throw new IOException(main + " has no list for " + archive);
    }

    /** The archive as the Runtime reads it with the set, or as the game has it. */
    private GameArchive open(Path set, String archive, boolean original) throws IOException {
        byte[] list = list(set, archive, original);
        Path extension = set.resolve(archive + ".xrcext");
        return !original && Files.exists(extension) ? GameArchive.open(list, game.file(archive), extension)
                : GameArchive.open(list, game.file(archive));
    }

    private static Map<String, GameArchive.Entry> byPath(GameArchive archive) {
        Map<String, GameArchive.Entry> entries = new LinkedHashMap<>();
        for (GameArchive.Entry entry : archive.entries()) entries.put(entry.path(), entry);
        return entries;
    }

    private void entries(Path ours, Path theirs, Pair pair) throws IOException {
        String name = pair.archive();
        try (GameArchive plain = open(ours, name, true); GameArchive a = open(ours, name, false); GameArchive b = open(theirs, name, false)) {
            Map<String, GameArchive.Entry> original = byPath(plain), mine = byPath(a), other = byPath(b);
            Set<String> changedByUs = changed(original, mine), changedByThem = changed(original, other);
            if (!mine.keySet().equals(other.keySet())) differences.add(name + ": the lists don't name the same entries");
            if (!changedByUs.equals(changedByThem)) {
                Set<String> onlyUs = new LinkedHashSet<>(changedByUs);
                onlyUs.removeAll(changedByThem);
                Set<String> onlyThem = new LinkedHashSet<>(changedByThem);
                onlyThem.removeAll(changedByUs);
                differences.add(name + ": changed by us alone " + onlyUs + ", by them alone " + onlyThem);
            }
            int same = 0;
            for (String path : changedByUs) {
                if (!changedByThem.contains(path)) continue;
                if (Arrays.equals(a.read(mine.get(path)), b.read(other.get(path)))) same++;
                else differences.add(name + ": " + path + " differs");
            }
            lines.add(name + ": " + changedByUs.size() + " changed by us, " + changedByThem.size() + " by them, " + same + " the same bytes");
        }
    }

    private static Set<String> changed(Map<String, GameArchive.Entry> original, Map<String, GameArchive.Entry> now) {
        Set<String> changed = new LinkedHashSet<>();
        now.forEach((path, entry) -> {
            GameArchive.Entry was = original.get(path);
            if (was == null || was.offset() != entry.offset() || was.size() != entry.size() || was.packedSize() != entry.packedSize()) {
                changed.add(path);
            }
        });
        return changed;
    }

    /** Byte for byte, a piece at a time: a set with models has files of a hundred MB and more. */
    private static boolean same(Path a, Path b) throws IOException {
        if (Files.size(a) != Files.size(b)) return false;
        try (InputStream x = new BufferedInputStream(Files.newInputStream(a), 1 << 16);
                InputStream y = new BufferedInputStream(Files.newInputStream(b), 1 << 16)) {
            for (int n; (n = x.read()) >= 0; ) {
                if (n != y.read()) return false;
            }
        }
        return true;
    }

    /** The files the Runtime reads: the manifest, the lists and the extensions; and the Randomizer's list of what moved. */
    private void files(Path ours, Path theirs) throws IOException {
        Set<String> names = new LinkedHashSet<>();
        for (Path set : new Path[] {ours, theirs}) {
            for (String sub : new String[] {"sys", "zone"}) {
                for (Path file : Folders.walk(set.resolve(sub))) {
                    if (Files.isRegularFile(file)) names.add(set.relativize(file).toString().replace('\\', '/'));
                }
            }
            if (Files.exists(set.resolve(ModFiles.MANIFEST))) names.add(ModFiles.MANIFEST);
            if (Files.exists(set.resolve(Randomizer.LIST))) names.add(Randomizer.LIST);
        }
        int same = 0;
        for (String name : names) {
            Path a = ours.resolve(name), b = theirs.resolve(name);
            if (!Files.exists(a) || !Files.exists(b)) {
                differences.add("the file " + name + " is in " + (Files.exists(a) ? "ours" : "theirs") + " alone");
            } else if (name.equals(ModFiles.MANIFEST) ? Files.readAllLines(a).equals(Files.readAllLines(b))
                    : same(a, b)) {
                same++;
            } else {
                differences.add("the file " + name + " differs");
            }
        }
        lines.add("files: " + same + " of " + names.size() + " the same byte for byte");
    }
}
