// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import io.whiterecomp.android.core.CharacterModels;
import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModelsMod;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.Translations;
import io.whiterecomp.android.core.archive.ArchiveList;
import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.archive.Zlib;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The changed set: the files in the folder {@code changed-data} of the App's shared storage that the Runtime reads in place of parts of
 * the game's archives, whose line in ff13.cfg is {@link #KEY}. One set holds the changes of all Mods that are on
 * ({@link ChangeSource}). The game's own files are only read.
 *
 * <p>The Runtime takes, for each archive: {@code xrc_mods.txt} with a line "list archive size" (white_data's paths; "-" for a
 * zone's list, which is itself an entry of the region's main archive), the list of files whole, and {@code archive.xrcext} with
 * the changed entries, which it reads as if they were attached to the archive's end. It takes them only for an archive of that
 * size. The order and the layout are those of Upstream's launcher (mods.odin, mods_make), so that the two can be compared.
 *
 * <p>The set is made in {@code changed-data.new} and renamed once, and the record {@code made.txt} of what it was made from is its last
 * file: a making cut off anywhere leaves no set, and the set that stood there before is removed first, so that a stale one is
 * never in use. It is made again when the record differs from what would be recorded now: the Mods and their choices, the
 * versions of their rules, the archives' sizes and dates, or where they are read from.
 */
public final class ModFiles {
    /** The line of ff13.cfg that names the set's folder. */
    public static final String KEY = "XRC_MOD_DIR";
    /** Its name differs from that of the imports' folder "Mods" in more than case: shared storage takes no notice of that. */
    public static final String FOLDER = "changed-data";
    /** Where it is made, beside it. */
    public static final String MAKING = FOLDER + ".new";
    public static final String MANIFEST = "xrc_mods.txt";
    private static final String RECORD = "made.txt";
    /** The layout of the set and of the record; a change of it makes every set again. */
    private static final int FORMAT = 1;
    private static final long SPARE = 8L << 20;
    private static final Pattern ZONE_LIST = Pattern.compile("zone/filelist_(z\\d{3}[a-z]?[uc])\\.win32\\.bin");
    private static final String[] REGIONS = {"u", "c"};

    public enum State {
        /** Nothing is wanted and nothing is there. */
        NOTHING,
        /** The set is as it would be made now. */
        CURRENT,
        TO_MAKE,
        /** Nothing is wanted, and a set is still there. */
        TO_REMOVE
    }

    /** The game's data as the game opens it: {@code rel} is under white_data. */
    public interface GameData {
        Path file(String rel);
    }

    public interface Space {
        long freeBytes(Path folder);
    }

    public interface Progress {
        /**
         * As the making begins and before each archive is read (both with nothing counted yet), before each entry and once at the
         * end. Throwing ends the making, which leaves nothing.
         */
        void at(int done, int total) throws StoppedException;
    }

    /** A making that ended. */
    public static final class Failed extends IOException {
        private static final long serialVersionUID = 1;
        private final String mod;

        Failed(String mod, String message, Throwable cause) {
            super(message, cause);
            this.mod = mod;
        }

        /** The Mod that it was about; null when it was about the game's files or this device's storage. */
        public String mod() {
            return mod;
        }
    }

    private final Path folder;
    private final GameData game;
    private final List<ChangeSource> sources;
    private final Space space;

    /** @param folder the App's folder on shared storage, which the set's folder is in */
    public ModFiles(Path folder, GameData game, List<ChangeSource> sources, Space space) {
        this.folder = folder;
        this.game = game;
        this.sources = sources;
        this.space = space;
    }

    /**
     * The Mods that change the game's data, in the order they have a claim on an entry: the Randomizer (tables), the
     * translation, the Seventh Ark's fixes, the models. A new one adds its line here.
     */
    public static List<ChangeSource> sources(OptionsTable.ConfigFile config, Mods.Store record, Translations translations, ModFolders folders) {
        // (the models last, Body Sculpting's before HD Models+'s: the first source that names a file has it)
        return Arrays.asList(new Randomizer(() -> RandomizerMod.choices(record)), new TranslationSource(translations), new SeventhArk(config),
                new ModelsSource(new ModelsMod(CharacterModels.Kind.SCULPT, folders, record)),
                new ModelsSource(new ModelsMod(CharacterModels.Kind.HD_MODELS, folders, record)));
    }

    public static GameData in(Path game) {
        return rel -> game.resolve("white_data").resolve(rel);
    }

    /**
     * The same with HD Textures, as the Runtime opens the game's files: a copy of theirs where {@code hd} has one
     * ({@code HdTextures.copy}), else the game's.
     */
    public static GameData in(Path game, Function<String, Optional<Path>> hd) {
        GameData own = in(game);
        return rel -> hd.apply(rel).orElseGet(() -> own.file(rel));
    }

    public Path set() {
        return folder.resolve(FOLDER);
    }

    /** The sources that are on, without those named. */
    private List<ChangeSource> wanted(Set<String> without) throws IOException {
        List<ChangeSource> wanted = new ArrayList<>();
        for (ChangeSource source : sources) {
            if (!without.contains(source.name()) && source.wanted()) wanted.add(source);
        }
        return wanted;
    }

    /** The names of the Mods that are on. */
    public List<String> wantedNames() throws IOException {
        List<String> names = new ArrayList<>();
        for (ChangeSource source : wanted(Collections.emptySet())) names.add(source.name());
        return names;
    }

    /**
     * What the question "play without {@code mod}?" says about it; with null, for a failure that is no one Mod's, what each that is
     * on has to say. One of which it can't be told whether it is on is warned of too.
     */
    public String withoutWords(String mod) {
        List<String> words = new ArrayList<>();
        for (ChangeSource source : sources) {
            boolean left;
            try {
                left = mod == null ? source.wanted() : source.name().equals(mod);
            } catch (IOException e) {
                left = true;
            }
            if (left && !source.withoutIt().isEmpty()) words.add(source.withoutIt());
        }
        return String.join(" ", words);
    }

    /** Nothing is wanted and nothing is there, told from ff13.cfg and two names: what Play asks first. */
    public boolean idle() throws IOException {
        return wanted(Collections.emptySet()).isEmpty() && !Files.exists(set()) && !Files.exists(folder.resolve(MAKING));
    }

    /** Cheap when nothing is wanted: no file of the game's is looked at then. */
    public State state(Set<String> without) throws IOException {
        List<ChangeSource> wanted = wanted(without);
        if (wanted.isEmpty()) return Files.exists(set()) || Files.exists(folder.resolve(MAKING)) ? State.TO_REMOVE : State.NOTHING;
        List<String> record = Files.isRegularFile(set().resolve(RECORD))
                ? Files.readAllLines(set().resolve(RECORD), StandardCharsets.UTF_8) : null;
        return record != null && current(record, wanted) ? State.CURRENT : State.TO_MAKE;
    }

    private boolean current(List<String> record, List<ChangeSource> wanted) throws IOException {
        List<String> source = source(wanted);
        if (record.size() < source.size() || !record.subList(0, source.size()).equals(source)) return false;
        for (String line : record.subList(source.size(), record.size())) {
            if (!line.startsWith("out ")) return false;
            int space = line.lastIndexOf(' ');
            Path file = set().resolve(line.substring(4, space));
            if (!Files.isRegularFile(file) || Files.size(file) != Long.parseLong(line.substring(space + 1))) return false;
        }
        return true;
    }

    /** The folder to name in ff13.cfg; empty when the set isn't current, or has nothing in it. */
    public Optional<Path> usable(Set<String> without) throws IOException {
        return state(without) == State.CURRENT && Files.exists(set().resolve(MANIFEST)) ? Optional.of(set()) : Optional.empty();
    }

    /** The archives the set changes, by white_data's paths, as its manifest names them. */
    public List<String> archives() throws IOException {
        List<String> archives = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(set().resolve(MANIFEST), StandardCharsets.UTF_8)) {
                String[] parts = line.split(" ");
                if (parts.length == 3) archives.add(parts[1]);
            }
        } catch (NoSuchFileException e) {
            // (no set)
        }
        return archives;
    }

    /** The set goes, its manifest first, so that it is no set from then on. */
    public void remove() throws IOException {
        Files.deleteIfExists(set().resolve(MANIFEST));
        Folders.delete(set());
        Folders.delete(folder.resolve(MAKING));
    }

    /** What the set is made from, as lines. */
    private List<String> source(List<ChangeSource> wanted) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("format " + FORMAT);
        for (ChangeSource source : wanted) lines.add("mod " + source.name() + " " + source.madeFrom());
        for (String region : REGIONS) {
            for (String name : new String[] {"filelist", "white_img", "filelist_scr", "white_scr"}) {
                lines.add(look("sys/" + name + region + ".win32.bin"));
            }
        }
        List<String> zones = new ArrayList<>();
        Path dir = game.file("zone");
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                files.map(file -> file.getFileName().toString()).filter(name -> name.startsWith("white_") && name.endsWith("_img.win32.bin"))
                        .filter(name -> wanted.stream().anyMatch(source -> source.changesZone(name.substring(6, name.length() - "_img.win32.bin".length()))))
                        .sorted().forEach(zones::add);
            }
        }
        for (String zone : zones) lines.add(look("zone/" + zone));
        return lines;
    }

    private String look(String rel) throws IOException {
        Path file = game.file(rel);
        if (!Files.isRegularFile(file)) return "game " + rel + " -";
        return "game " + rel + " " + file + " " + Files.size(file) + " " + Files.getLastModifiedTime(file).toMillis();
    }

    /** What the sources said about one archive. */
    private static final class Plan implements ChangeSource.Changes {
        final Map<String, ChangeSource.Change> changes = new LinkedHashMap<>();
        final Map<String, String> who = new LinkedHashMap<>();
        final Map<String, String> points = new LinkedHashMap<>();
        final Map<String, byte[]> whole = new LinkedHashMap<>(); // (kept unpacked: the zones' lists)
        String asking;

        @Override
        public void change(String path, ChangeSource.Change change) {
            ChangeSource.Change first = changes.putIfAbsent(path, change);
            if (first == null) {
                who.put(path, asking);
            } else { // (an earlier source that leaves the entry as it is, after all, gives way)
                changes.put(path, original -> {
                    byte[] made = first.make(original);
                    return made != null ? made : change.make(original);
                });
            }
        }

        @Override
        public void point(String path, String at) {
            points.putIfAbsent(path, at);
        }

        boolean isEmpty() {
            return changes.isEmpty() && points.isEmpty() && whole.isEmpty();
        }
    }

    /** An archive of the game's with what is to be changed in it. */
    private static final class Job {
        final String listRel, dataRel, entry; // (listRel "-" for a zone, whose list is the main archive's entry)
        final byte[] list;
        final Path data;
        final Plan plan = new Plan();

        Job(String listRel, String dataRel, String entry, byte[] list, Path data) {
            this.listRel = listRel;
            this.dataRel = dataRel;
            this.entry = entry;
            this.list = list;
            this.data = data;
        }
    }

    private static final class Region {
        final List<Job> zones = new ArrayList<>();
        Job main, models;
    }

    /**
     * Makes the set for the Mods that are on, without those named. Whatever was there goes first; with nothing wanted that is all.
     * A {@link Failed} or a {@link StoppedException} leaves no set.
     */
    public void make(Set<String> without, Progress progress) throws IOException {
        List<ChangeSource> wanted = wanted(without);
        remove();
        if (wanted.isEmpty()) return;
        String mod = wanted.size() == 1 ? wanted.get(0).name() : null;
        try {
            progress.at(0, 0);
            List<String> source = source(wanted);
            List<Region> regions = plan(wanted, progress);
            long need = SPARE;
            for (ChangeSource s : wanted) need += s.bytes();
            Files.createDirectories(folder);
            if (space.freeBytes(folder) < need) {
                throw new Failed(null, "Not enough free space: your mods need about " + (need >> 20) + " MB.", null);
            }
            Path into = folder.resolve(MAKING);
            Files.createDirectories(into);
            build(into, regions, progress);
            ownFiles(into, wanted);
            // (what it was made from changed meanwhile: nothing failed, and it is made anew)
            if (!source.equals(source(wanted(without)))) throw new StoppedException();
            record(into, source);
            Files.move(into, set(), StandardCopyOption.ATOMIC_MOVE);
        } catch (Failed | StoppedException e) {
            remove();
            throw e;
        } catch (IOException | RuntimeException e) {
            remove();
            throw new Failed(mod, reason(e), e);
        }
    }

    /** The sources' own files beside the changed archives; a name that could leave the set's folder is refused. */
    private static void ownFiles(Path into, List<ChangeSource> wanted) throws IOException {
        for (ChangeSource source : wanted) {
            for (Map.Entry<String, byte[]> file : source.files().entrySet()) {
                if (!file.getKey().matches("[a-z0-9_]+\\.txt") || file.getKey().equals(MANIFEST) || file.getKey().equals(RECORD)) {
                    throw new Failed(source.name(), "It names a file that has no place in the set.", null);
                }
                write(into.resolve(file.getKey()), file.getValue());
            }
        }
    }

    /** A reason as the Player reads it, and what to do about files that can't be read; the question and the page say which Mod it is about. */
    private static String reason(Exception e) {
        return sentence(words(e)) + (e instanceof IOException ? " If this happens again, press \u201cCheck and repair\u201d on the Steam page." : "");
    }

    private static String sentence(String words) {
        return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1) + (words.endsWith(".") ? "" : ".");
    }

    private static String words(Throwable e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }

    private List<Region> plan(List<ChangeSource> wanted, Progress progress) throws IOException {
        List<Region> regions = new ArrayList<>();
        for (String r : REGIONS) {
            Region region = new Region();
            region.main = job("sys/filelist" + r + ".win32.bin", "sys/white_img" + r + ".win32.bin");
            region.models = job("sys/filelist_scr" + r + ".win32.bin", "sys/white_scr" + r + ".win32.bin");
            if (region.main != null) {
                ask(wanted, region.main, new ChangeSource.Archive(ChangeSource.Archive.Kind.MAIN, r, null), progress);
                zones(wanted, region, r, progress);
            }
            if (region.models != null) ask(wanted, region.models, new ChangeSource.Archive(ChangeSource.Archive.Kind.MODELS, r, null), progress);
            regions.add(region);
        }
        return regions;
    }

    private Job job(String listRel, String dataRel) throws IOException {
        Path list = game.file(listRel), data = game.file(dataRel);
        if (!Files.isRegularFile(list) || !Files.isRegularFile(data)) return null; // (a region the game doesn't have)
        return new Job(listRel, dataRel, null, Files.readAllBytes(list), data);
    }

    private void zones(List<ChangeSource> wanted, Region region, String r, Progress progress) throws IOException {
        try (GameArchive main = GameArchive.open(region.main.list, region.main.data)) {
            for (GameArchive.Entry entry : main.entries()) {
                Matcher name = ZONE_LIST.matcher(entry.path());
                if (!name.matches()) continue;
                String zone = name.group(1);
                if (wanted.stream().noneMatch(source -> source.changesZone(zone))) continue;
                String dataRel = "zone/white_" + zone + "_img.win32.bin";
                Path data = game.file(dataRel);
                if (!Files.isRegularFile(data)) continue;
                Job job = new Job("-", dataRel, entry.path(), main.read(entry), data);
                ask(wanted, job, new ChangeSource.Archive(ChangeSource.Archive.Kind.ZONE, r, zone), progress);
                region.zones.add(job);
            }
        }
    }

    private void ask(List<ChangeSource> wanted, Job job, ChangeSource.Archive archive, Progress progress) throws IOException {
        progress.at(0, 0);
        try (GameArchive read = GameArchive.open(job.list, job.data)) {
            for (ChangeSource source : wanted) {
                job.plan.asking = source.name();
                try {
                    source.changes(archive, read, job.plan);
                } catch (RuntimeException e) {
                    throw new Failed(source.name(), reason(e), e);
                }
            }
        }
    }

    private void build(Path into, List<Region> regions, Progress progress) throws IOException {
        int total = 0;
        for (Region region : regions) {
            List<Job> jobs = new ArrayList<>(region.zones);
            jobs.add(region.main);
            jobs.add(region.models);
            for (Job job : jobs) if (job != null) total += job.plan.changes.size() + job.plan.points.size();
        }
        int[] done = {0};
        int of = total;
        Step step = () -> progress.at(done[0]++, of);
        StringBuilder manifest = new StringBuilder();
        for (Region region : regions) {
            for (Job zone : region.zones) {
                byte[] list = apply(into, zone, manifest, step);
                if (list != null) region.main.plan.whole.put(zone.entry, list);
            }
            if (region.main != null) write(into, region.main, apply(into, region.main, manifest, step));
            if (region.models != null) write(into, region.models, apply(into, region.models, manifest, step));
        }
        progress.at(of, of);
        if (manifest.length() > 0) write(into.resolve(MANIFEST), manifest.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The next entry's turn. */
    private interface Step {
        void next() throws StoppedException;
    }

    private static void write(Path into, Job job, byte[] list) throws IOException {
        if (list != null) write(into.resolve(job.listRel), list);
    }

    /**
     * Writes the archive's extension with the changed entries, and its line of the manifest.
     *
     * @return the archive's list with the changes; null when nothing was changed
     */
    private static byte[] apply(Path into, Job job, StringBuilder manifest, Step step) throws IOException {
        if (job.plan.isEmpty()) return null;
        ArchiveList list = ArchiveList.parse(job.list, job.dataRel);
        Map<String, String> originals = new LinkedHashMap<>(); // (where the game has each: what a pointer points at)
        if (!job.plan.points.isEmpty()) for (ArchiveList.Item item : list.items()) originals.put(item.path(), item.name());
        long base = Files.size(job.data);
        Path extension = into.resolve(job.dataRel + ".xrcext");
        int changed = 0;
        try (GameArchive read = GameArchive.open(job.list, job.data); Extension ext = new Extension(extension, base)) {
            for (ArchiveList.Item item : list.items()) {
                String path = item.path();
                ChangeSource.Change change = job.plan.changes.get(path);
                byte[] whole = job.plan.whole.get(path);
                String at = job.plan.points.get(path);
                if (change != null || whole != null) {
                    byte[] content;
                    if (whole != null) {
                        content = whole;
                    } else {
                        step.next();
                        GameArchive.Entry entry = item.entry();
                        try {
                            content = change.make(() -> read.read(entry));
                        } catch (IOException | RuntimeException e) {
                            String who = job.plan.who.get(path);
                            throw new Failed(who, reason(e), e);
                        }
                        if (content == null) continue;
                    }
                    byte[] stored = content;
                    if (whole == null) {
                        byte[] packed = Zlib.compress(content);
                        if (packed.length < content.length) stored = packed;
                    }
                    long place = ext.add(stored);
                    item.rename(String.format("%x:%x:%x:%s", place / 2048, content.length, stored.length, path));
                    changed++;
                } else if (at != null) {
                    step.next();
                    String[] parts = originals.containsKey(at) ? originals.get(at).split(":", 4) : new String[0];
                    if (parts.length != 4) continue;
                    item.rename(parts[0] + ":" + parts[1] + ":" + parts[2] + ":" + path);
                    changed++;
                }
            }
            if (changed > 0) ext.done();
        }
        if (changed == 0) {
            Files.deleteIfExists(extension);
            return null;
        }
        byte[] written = list.write();
        manifest.append(job.listRel).append(' ').append(job.dataRel).append(' ').append(base).append('\n');
        return written;
    }

    /** An extension being written: its head, then the entries, each at a sector of the archive's places. */
    private static final class Extension implements AutoCloseable {
        private final FileOutputStream file;
        private final OutputStream out;
        private final long base;
        private long length; // (after the head)

        Extension(Path path, long base) throws IOException {
            Files.createDirectories(path.getParent());
            this.base = base;
            file = new FileOutputStream(path.toFile());
            out = new java.io.BufferedOutputStream(file, 1 << 16);
            out.write("XRCEXT01".getBytes(StandardCharsets.US_ASCII));
            out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(base).array());
        }

        /** @return the archive's place the entry is read from */
        long add(byte[] stored) throws IOException {
            while ((base + length) % 2048 != 0) {
                out.write(0);
                length++;
            }
            long at = base + length;
            out.write(stored);
            length += stored.length;
            return at;
        }

        void done() throws IOException {
            out.flush();
            file.getFD().sync();
        }

        @Override
        public void close() throws IOException {
            out.close();
        }
    }

    /** The record of what the set was made from and what is in it: its last file. */
    private static void record(Path into, List<String> source) throws IOException {
        List<String> lines = new ArrayList<>(source);
        try (Stream<Path> files = Files.walk(into)) {
            for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile).sorted()::iterator) {
                lines.add("out " + into.relativize(file).toString().replace('\\', '/') + " " + Files.size(file));
            }
        }
        write(into.resolve(RECORD), (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static void write(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        try (FileOutputStream out = new FileOutputStream(file.toFile())) {
            out.write(bytes);
            out.getFD().sync();
        }
    }
}
