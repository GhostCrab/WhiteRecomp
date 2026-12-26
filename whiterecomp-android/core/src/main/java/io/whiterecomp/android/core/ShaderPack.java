// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The **Shader pack** of one graphics driver: what is compiled for it, and the App's note of what that is. Each driver has a folder of its own in
 * {@code shaders/} in the App's private folder, and what lies in it, and how large that is, is this class's business alone: everyone else asks
 * it for the settings that make the game compile into it ({@link #gameSettings}), and for its standing and size.
 *
 * <p>In a driver's folder is one folder for each version of the driver that there is a pack of: the compiled shaders, and the note of what went
 * into them ({@code pack.txt}, {@code KEY=value} lines, and {@code made.bin}, a list in the Runtime's format). The pack of an earlier version
 * stays beside the new one until that is done ({@link #finished}), for a Player who goes back to the earlier version.
 *
 * <p>With Turnip the compiled shaders are a folder of the driver's own disk cache (Mesa's, {@code disk/}), which it reads as each is needed and
 * adds to by itself, also in play: the note says what a preparing made, not all that is there. The device's own driver keeps the Runtime's one
 * cache file ({@code vk_pipelines.bin}). A Turnip cache file from before the packs can't become that folder: it stays where it was, and the game
 * reads it beside the folder, which has what the file lacks, until Turnip's pack is made ({@link #takeOver}).
 *
 * <p>What counts as made is only what the game's library says is on the storage, noted a batch at a time: with the device's own driver it writes
 * its cache file as often as keeps that under a tenth of the time (every 5 s at least), so a batch there is some seconds of work, and what was
 * compiled after the last writing is made again.
 *
 * <p>The lists of combinations (ShaderList) are no part of a pack: nothing here touches them.
 */
public final class ShaderPack {
    /** Its place in the App's private folder. */
    public static final String FOLDER = "shaders";
    /** The drivers there are, by the option's values (OptionsTable), which are their folders' names. */
    public static final String TURNIP = "turnip", SYSTEM = "system";
    public static final List<String> DRIVERS = Collections.unmodifiableList(Arrays.asList(TURNIP, SYSTEM));

    /** The Runtime's cache, in a pack and, where the App before the packs left it, beside the Runtime's own files. */
    public static final String CACHE = "vk_pipelines.bin";
    /** Turnip's disk cache in a pack. */
    private static final String DISK = "disk";
    /** What was taken over, so that it is done once: {@code turnip_old=PATH} while Turnip's cache file from before the packs is there. */
    private static final String TAKEN = "taken.txt";
    /** A combination's share of a pack: measured 18.5 KB in a cache file (ticket 69) and 11.4 KB in the disk cache, in blocks of 4 KB. */
    private static final long FILE_BYTES_EACH = 20_000, DISK_BYTES_EACH = 15_000, BLOCK = 4096;
    /** Behind a folder's name once it is being deleted, so that what is cut off in the middle is never taken for a pack. */
    private static final String GONE = ".gone";

    /**
     * One version of a driver.
     *
     * @param id the same exactly as long as the driver is
     * @param label what the Player reads about it
     */
    public record Version(String id, String label) {
        /** The release whose packs carry no release in their id: they were made before a release was part of it. */
        static final String UNNAMED = "v0.0.43";

        /**
         * This driver under a game Built from {@code release}. What is compiled is the driver's work on what the Runtime makes of the game's
         * shaders, and a release can make something else of them with the same driver file (v0.0.44 did, on every Snapdragon): a pack made
         * before would look whole and be of no use. So each release's Build has packs of its own.
         *
         * @param release the tag the game was Built from; "?" when that isn't known, which is taken as it was
         */
        public Version under(String release) {
            return release.equals(UNNAMED) || release.equals("?") ? this : new Version(id + "@" + release, label);
        }
    }

    private final Path driverFolder;
    private final boolean disk; // (Turnip's: a folder of the driver's disk cache)
    private final Path folder; // (this version's)
    private String version;
    private String label;
    private String cache = ""; // (the driver's own word on its version: the cache's header)
    private long cacheBytes;
    private long madeAt;
    private int refused;
    private int strikes;
    private final Set<String> options = new LinkedHashSet<>(); // (the values of anti-aliasing that a preparing was done for)
    private final Set<Long> made = new HashSet<>(); // (a mark of each record in made.bin: the records of a whole game's take tens of MB)
    private boolean appendable; // (made.bin is a list: a batch is added at its end)
    private final Set<Long> leftOut = new LinkedHashSet<>(); // (pixel shaders that ended the process)
    private final Set<Long> leftOutVertex = new LinkedHashSet<>(); // (vertex shaders that did, with all their combinations)
    private final Set<Long> absent = new LinkedHashSet<>(); // (shaders the lists name that aren't in the game's files)
    private String absentFor = ""; // (and which files those were)
    private final Set<Long> retried = new LinkedHashSet<>(); // (pixel shaders of a batch of which less was made than listed)
    private final Set<Long> deferred = new LinkedHashSet<>(); // (pixel shaders that ended the process for memory: tried after the rest)
    private long probe; // (the vertex shader that the first of the suspects is tried with alone, else 0)
    private final List<List<Long>> suspects = new ArrayList<>(); // (pixel shaders of a batch that ended the process, halved)

    private ShaderPack(Path driverFolder, Path folder, Version version) {
        this.driverFolder = driverFolder;
        this.disk = driverFolder.getFileName().toString().equals(TURNIP);
        this.folder = folder;
        this.version = version.id();
        this.label = version.label();
    }

    /**
     * The pack of that driver and version; an empty one when there is none, or none that can be read, which only means making it again.
     * Nothing is written.
     *
     * @param shaders the folder {@link #FOLDER}
     */
    public static ShaderPack open(Path shaders, String driver, Version version) {
        Path driverFolder = shaders.resolve(driver);
        return openAt(driverFolder, driverFolder.resolve(folderName(version.id())), version);
    }

    private static ShaderPack openAt(Path driverFolder, Path folder, Version version) {
        ShaderPack pack = new ShaderPack(driverFolder, folder, version);
        try {
            pack.read();
        } catch (IOException e) {
            return new ShaderPack(driverFolder, folder, version);
        }
        return pack;
    }

    private static String folderName(String version) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(version.getBytes(StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder();
            for (int i = 0; i < 8; i++) name.append(String.format("%02x", digest[i] & 0xff));
            return name.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e); // (every Java has it)
        }
    }

    /** What changes with every change to the note of that version's pack, without reading it (ShaderTurn). */
    static String stamp(Path shaders, String driver, Version version) {
        try {
            java.nio.file.attribute.BasicFileAttributes note = Files.readAttributes(shaders.resolve(driver).resolve(folderName(version.id())).resolve("pack.txt"),
                    java.nio.file.attribute.BasicFileAttributes.class);
            return note.size() + "@" + note.lastModifiedTime().toMillis();
        } catch (IOException e) {
            return "none";
        }
    }

    private void read() throws IOException {
        RuntimeConfig text = new RuntimeConfig(new String(bytes(folder.resolve("pack.txt")), StandardCharsets.UTF_8));
        cache = word(text, "cache");
        cacheBytes = number(text, "cache_bytes");
        madeAt = number(text, "made_at");
        refused = (int) number(text, "refused");
        strikes = (int) number(text, "strikes");
        if (!word(text, "label").isEmpty()) label = word(text, "label");
        for (String option : word(text, "options").split(",")) {
            if (!option.isEmpty()) options.add(option);
        }
        leftOut.addAll(hashes(word(text, "left_out")));
        leftOutVertex.addAll(hashes(word(text, "left_out_vertex")));
        absent.addAll(hashes(word(text, "absent")));
        absentFor = word(text, "absent_for");
        retried.addAll(hashes(word(text, "retried")));
        deferred.addAll(hashes(word(text, "deferred")));
        for (long hash : hashes(word(text, "probe"))) probe = hash;
        for (String group : word(text, "suspects").split(";")) {
            if (!group.isEmpty()) suspects.add(new ArrayList<>(hashes(group)));
        }
        try (InputStream in = new BufferedInputStream(Files.newInputStream(folder.resolve("made.bin")), 1 << 16)) {
            appendable = ShaderList.each(in, record -> made.add(mark(record)));
        } catch (NoSuchFileException e) {
            appendable = false;
        }
    }

    /** 64 bits of a record, by which it is known again. */
    private static long mark(ByteBuffer record) {
        long h = 0x84222325cbf29ce4L;
        for (int at = 0; at < record.capacity(); at += 8) {
            h = (h ^ record.getLong(at)) * 0x9e3779b97f4a7c15L;
            h ^= h >>> 31;
        }
        return h;
    }

    /**
     * What makes the game compile into this pack, as settings of the game's (the Runtime's and Mesa's environment). The folders are made, for
     * they are written into.
     */
    public Map<String, String> gameSettings() throws IOException {
        Files.createDirectories(disk ? folder.resolve(DISK) : folder);
        if (!disk) return Collections.singletonMap("XRC_VK_PCACHE", cacheFile().toString());
        Map<String, String> settings = diskCache();
        // (none of the Runtime's own, which would hold all of it in memory, but for the file from before the packs until this one is made)
        settings.put("XRC_VK_PCACHE", usesOldCache() ? oldCache().toString() : "-");
        return settings;
    }

    /** What turns Mesa's disk cache on in this pack's folder. */
    private Map<String, String> diskCache() {
        Map<String, String> settings = new LinkedHashMap<>();
        settings.put("MESA_SHADER_CACHE_DIR", folder.resolve(DISK).toString());
        settings.put("MESA_SHADER_CACHE_DISABLE", "false"); // (Android's builds of Mesa leave it off)
        settings.put("MESA_SHADER_CACHE_MAX_SIZE", "4G"); // (1 GB without it, past which it drops the oldest)
        return settings;
    }

    /** The lines of the request to the game's library (game-hooks/prepare.c) that make it compile into this pack. */
    public Map<String, String> preparing() throws IOException {
        Map<String, String> lines = new LinkedHashMap<>();
        Files.createDirectories(disk ? folder.resolve(DISK) : folder);
        if (disk) {
            lines.put("disk", folder.resolve(DISK).toString());
            diskCache().forEach((key, value) -> lines.put("env." + key, value));
        }
        lines.put("cache", disk ? "-" : cacheFile().toString());
        return lines;
    }

    /** The file of the device's driver. */
    Path cacheFile() {
        return folder.resolve(CACHE);
    }

    /** Turnip's cache file from before the packs, while it is there; else null. */
    private Path oldCache() throws IOException {
        if (!disk) return null;
        String named = word(new RuntimeConfig(new String(bytes(driverFolder.resolveSibling(TAKEN)), StandardCharsets.UTF_8)), "turnip_old");
        if (named.isEmpty()) return null;
        Path old = folder.getFileSystem().getPath(named);
        return Files.exists(old) ? old : null;
    }

    /** Whether a cache file from before the packs is in use in this pack's place, until it is made. */
    public boolean usesOldCache() throws IOException {
        return options.isEmpty() && oldCache() != null;
    }

    private void deleteOldCache() throws IOException {
        Path old = oldCache();
        if (old != null) Files.delete(old);
    }

    /**
     * Looks at the cache as it is now, and forgets what no longer holds: a cache of another driver or version of it forgets all, a cache that
     * is gone or smaller than it was noted forgets what was made. It is forgotten on the storage too.
     */
    public void see() throws IOException {
        if (!look()) return;
        Files.deleteIfExists(folder.resolve("made.bin"));
        appendable = false;
        save();
    }

    /**
     * The same without touching the storage, for the page.
     *
     * @return whether anything was forgotten
     */
    public boolean look() {
        String header = disk ? "" : version(head(cacheFile()));
        boolean otherDriver = !cache.isEmpty() && !header.isEmpty() && !cache.equals(header);
        boolean cacheLost = made.size() > 0 && (disk ? !hasFiles(folder.resolve(DISK)) : header.isEmpty() || writtenBytes() < cacheBytes - cacheBytes / 10);
        if (!otherDriver && !cacheLost) return false;
        if (otherDriver) {
            leftOut.clear();
            leftOutVertex.clear();
            deferred.clear();
            retried.clear();
            probe = 0;
            suspects.clear();
            strikes = 0;
        }
        made.clear();
        options.clear();
        appendable = false;
        refused = 0;
        madeAt = 0;
        cacheBytes = 0;
        cache = "";
        return true;
    }

    /** The bytes of the cache file as it is; 0 for a disk cache, which is never written whole. */
    long writtenBytes() {
        if (disk) return 0;
        try {
            return Files.size(cacheFile());
        } catch (IOException e) {
            return 0;
        }
    }

    /** The space that making so many combinations needs free: a cache file is written anew beside the one that is there. */
    long roomFor(int combinations) {
        return writtenBytes() + combinations * (disk ? DISK_BYTES_EACH : FILE_BYTES_EACH);
    }

    private static boolean hasFiles(Path folder) {
        try (Stream<Path> all = Files.list(folder)) {
            return all.findAny().isPresent();
        } catch (IOException e) {
            return false;
        }
    }

    private static byte[] head(Path cache) {
        try (InputStream in = Files.newInputStream(cache)) {
            byte[] head = new byte[32];
            int n = 0;
            for (int read; n < head.length && (read = in.read(head, n, head.length - n)) >= 0;) n += read;
            return n == head.length ? head : new byte[0];
        } catch (IOException e) {
            return new byte[0];
        }
    }

    // ---- the whole of a driver's folder

    /**
     * The space that the driver's packs take on the storage, this version's and any earlier one's, and a cache from before the packs. A disk
     * cache is tens of thousands of files: not to be asked on the screen's thread.
     */
    public long size() throws IOException {
        Path old = oldCache();
        return sizeOf(driverFolder) + (old == null ? 0 : sizeOf(old));
    }

    /** The newest pack of another version of this driver; empty when there is none. */
    public Optional<ShaderPack> earlier() throws IOException {
        ShaderPack newest = null;
        for (Path other : otherVersions()) {
            ShaderPack pack = openAt(driverFolder, other, new Version("", ""));
            if (newest == null || pack.madeAt > newest.madeAt) newest = pack;
        }
        return Optional.ofNullable(newest);
    }

    /**
     * A preparing is done: all that the options need is in this version's cache. The options are noted, and the packs of earlier versions go,
     * as does a cache from before the packs.
     *
     * @param antiAliasing the option's value
     */
    public void finished(String antiAliasing) throws IOException {
        if (options.add(antiAliasing)) save();
        // (a library that says it compiled and wrote nothing takes nothing away)
        if (disk && !hasFiles(folder.resolve(DISK))) return;
        deleteOldCache();
        for (Path other : otherVersions()) gone(driverFolder.getParent(), other);
        sweep(driverFolder.getParent());
    }

    private List<Path> otherVersions() throws IOException {
        if (!Files.isDirectory(driverFolder)) return new ArrayList<>();
        try (Stream<Path> all = Files.list(driverFolder)) {
            return all.filter(p -> Files.isDirectory(p) && !p.equals(folder)).collect(Collectors.toList());
        }
    }

    /**
     * Takes the driver's packs, of every version, out of the way, at once; {@link #sweep} then deletes them, which takes a while for a disk
     * cache. The other driver's and the lists stay.
     *
     * @return the bytes of a cache from before the packs, which is deleted here
     */
    public static long purge(Path shaders, String driver) throws IOException {
        if (!DRIVERS.contains(driver)) throw new IllegalArgumentException(driver);
        ShaderPack pack = open(shaders, driver, new Version("", ""));
        Files.deleteIfExists(shaders.resolve(ShaderTurn.FILE)); // (a skip ends with a purge, also a rebuild's)
        Path old = pack.oldCache();
        long size = old == null ? 0 : sizeOf(old);
        pack.deleteOldCache();
        Path packs = shaders.resolve(driver);
        if (Files.isDirectory(packs)) gone(shaders, packs);
        return size;
    }

    /** Renames a folder in one step, so that what is cut off in the deleting is never taken for a pack. */
    private static void gone(Path shaders, Path folder) throws IOException {
        Path name;
        int n = 0;
        do name = shaders.resolve(folder.getFileName() + GONE + n++); while (Files.exists(name));
        Files.move(folder, name, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * Deletes what was taken out of the way, also what an earlier deleting was cut off in.
     *
     * @return the bytes that this gave
     */
    public static long sweep(Path shaders) throws IOException {
        if (!Files.isDirectory(shaders)) return 0;
        List<Path> gone;
        try (Stream<Path> all = Files.list(shaders)) {
            gone = all.filter(p -> p.getFileName().toString().contains(GONE)).collect(Collectors.toList());
        }
        long given = 0;
        for (Path folder : gone) {
            try {
                given += sizeOf(folder);
                delete(folder);
            } catch (NoSuchFileException e) {
                // (another sweep has it)
            }
        }
        return given;
    }

    private static long sizeOf(Path folder) throws IOException {
        if (!Files.exists(folder)) return 0;
        long all = 0;
        try (Stream<Path> below = Files.walk(folder)) {
            for (Path p : below.collect(Collectors.toList())) {
                try {
                    if (Files.isRegularFile(p)) all += (Files.size(p) + BLOCK - 1) / BLOCK * BLOCK;
                } catch (NoSuchFileException e) {
                    // (a game or a preparing renamed it meanwhile)
                }
            }
        }
        return all;
    }

    private static void delete(Path folder) throws IOException {
        List<Path> below;
        try (Stream<Path> all = Files.walk(folder)) {
            below = all.collect(Collectors.toList());
        }
        Collections.reverse(below); // (what is in a folder before the folder)
        for (Path p : below) Files.deleteIfExists(p);
    }

    // ---- taking over what the App before the packs left

    /**
     * Takes over what a device has from before the packs: the cache beside the Runtime's own files, and the one note of a preparing in
     * {@code shaders/}. A cache of the device's driver moves into its pack. A Turnip cache stays where it is, in use until Turnip's pack is made,
     * since it can't become a disk cache; its note, which claims what that cache holds, goes. What is cut off in the middle is done again the
     * next time: a cache is copied beside its place and renamed into it before the old one goes, and the old note goes last. The cache is looked
     * at once: what an older App writes later is left to it.
     *
     * @param oldCache where the cache was
     * @param playedWith the driver of the last game, as far as anything says: a cache is its, unless the note's header is the cache's
     * @param now the present version of a driver
     * @param oldName how the note named the present version of a driver
     */
    public static void takeOver(Path shaders, Path oldCache, String playedWith, Function<String, Version> now, Function<String, String> oldName) throws IOException {
        Path note = shaders.resolve("pack.txt");
        RuntimeConfig text = new RuntimeConfig(new String(bytes(note), StandardCharsets.UTF_8));
        String named = word(text, "driver");
        String noteDriver = named.split("@", 2)[0];
        boolean noted = DRIVERS.contains(noteDriver);
        Version noteVersion = !noted ? null : named.equals(oldName.apply(noteDriver)) ? now.apply(noteDriver)
                : new Version(named, "an earlier version");

        if (!Files.exists(shaders.resolve(TAKEN))) {
            String taken = "done=1\n";
            if (Files.exists(oldCache)) {
                boolean notes = noted && version(head(oldCache)).equals(word(text, "cache"));
                if ((notes ? noteDriver : playedWith).equals(SYSTEM)) {
                    ShaderPack pack = open(shaders, SYSTEM, notes ? noteVersion : now.apply(SYSTEM));
                    if (!Files.exists(pack.cacheFile())) {
                        Files.createDirectories(pack.folder);
                        Path taking = pack.folder.resolve(CACHE + ".taking");
                        Files.copy(oldCache, taking, StandardCopyOption.REPLACE_EXISTING);
                        try (FileChannel written = FileChannel.open(taking, StandardOpenOption.WRITE)) {
                            written.force(true);
                        }
                        Files.move(taking, pack.cacheFile(), StandardCopyOption.ATOMIC_MOVE);
                    }
                    Files.delete(oldCache);
                } else {
                    taken = "turnip_old=" + oldCache.toAbsolutePath() + "\n";
                }
            }
            Files.createDirectories(shaders);
            write(shaders.resolve(TAKEN), taken.getBytes(StandardCharsets.UTF_8));
        }
        if (!noted) return;
        if (noteDriver.equals(SYSTEM)) {
            ShaderPack pack = open(shaders, SYSTEM, noteVersion);
            if (!Files.exists(pack.folder.resolve("pack.txt"))) {
                Files.createDirectories(pack.folder);
                Path made = shaders.resolve("made.bin");
                if (Files.exists(made)) Files.move(made, pack.folder.resolve("made.bin"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                String kept = new String(bytes(note), StandardCharsets.UTF_8) + "label=" + noteVersion.label() + "\n";
                write(pack.folder.resolve("pack.txt"), kept.getBytes(StandardCharsets.UTF_8));
            }
        }
        Files.deleteIfExists(shaders.resolve("made.bin"));
        Files.delete(note);
    }

    /** A file for what a preparing reads, which is no part of any pack and goes when the preparing ends. */
    Path scratch() throws IOException {
        Path shaders = driverFolder.getParent();
        Files.createDirectories(shaders);
        return shaders.resolve("code.tmp");
    }

    /** A batch is in the cache, which is written: note it. */
    public void made(ShaderList batch, int refusedNow, long now) throws IOException {
        List<ShaderList.Combination> fresh = batch.combinations().stream().filter(c -> made.add(mark(c.record()))).collect(Collectors.toList());
        refused += refusedNow;
        cache = disk ? "" : version(head(cacheFile()));
        cacheBytes = writtenBytes();
        madeAt = now;
        Files.createDirectories(folder);
        if (appendable) {
            try (RandomAccessFile file = new RandomAccessFile(folder.resolve("made.bin").toFile(), "rw")) {
                file.seek(ShaderList.wholeLength(file.length())); // (over a record that was cut short in the writing)
                file.write(ShaderList.of(fresh).recordBytes());
                file.setLength(file.getFilePointer());
                file.getFD().sync();
            }
        } else {
            write(folder.resolve("made.bin"), ShaderList.of(fresh).bytes());
            appendable = true;
        }
        save();
    }

    /** The batches to try alone before the rest, the next one first. */
    public List<List<Long>> suspects() {
        return suspects;
    }

    public int strikes() {
        return strikes;
    }

    /** Keeps what is being halved, so that it goes on after the App was ended. */
    public void halving(List<List<Long>> groups, int strikesNow) throws IOException {
        List<List<Long>> copy = groups.stream().map(ArrayList::new).collect(Collectors.toList());
        suspects.clear();
        suspects.addAll(copy);
        strikes = strikesNow;
        save();
    }

    public void leaveOut(long pixel) throws IOException {
        leftOut.add(pixel);
        save();
    }

    public void absent(Collection<Long> shaders) throws IOException {
        absent.addAll(shaders);
        save();
    }

    public Set<Long> leftOut() {
        return leftOut;
    }

    public Set<Long> leftOutVertex() {
        return leftOutVertex;
    }

    public void leaveOutVertex(long vertex) throws IOException {
        leftOutVertex.add(vertex);
        save();
    }

    /**
     * The shaders that weren't in the game's files are those of the files as they were: with others they are looked for again.
     *
     * @param stamp what changes with the files; empty when it isn't known
     */
    public void files(String stamp) {
        if (stamp.isEmpty() || stamp.equals(absentFor)) return;
        absent.clear();
        absentFor = stamp;
    }

    public Set<Long> retried() {
        return retried;
    }

    /** Less was made of a batch with these than listed: they are tried once more. */
    public void retry(Collection<Long> pixels) throws IOException {
        retried.addAll(pixels);
        save();
    }

    public Set<Long> deferred() {
        return deferred;
    }

    public void defer(long pixel) throws IOException {
        deferred.add(pixel);
        save();
    }

    public long probe() {
        return probe;
    }

    /** Kept with the next {@link #halving}. */
    public void probe(long vertex) {
        probe = vertex;
    }

    /** Whether it is noted as made. */
    public boolean isMade(ShaderList.Combination combination) {
        return made.contains(mark(combination.record()));
    }

    public Set<Long> absent() {
        return absent;
    }

    /** How many combinations are noted as made. */
    public int madeCount() {
        return made.size();
    }

    public long madeAt() {
        return madeAt;
    }

    /** The driver's version of this pack, as the Player reads it. */
    public String label() {
        return label;
    }

    /** The values of anti-aliasing that a preparing was done for. */
    public Set<String> options() {
        return options;
    }

    /** How many combinations the driver refused: tried, and not tried again with the same version. */
    public int refused() {
        return refused;
    }

    /**
     * How things stand against the list of what the options need.
     *
     * @param ready made and taken by the driver
     * @param known all there are to make: those whose shaders are in the game's files
     * @param leftOut those left out with their shader, and {@code missing} those still to make
     */
    public record Standing(int ready, int known, int leftOut, int refused, ShaderList missing) {}

    public Standing standing(List<ShaderList.Combination> needed) {
        List<ShaderList.Combination> there = needed.stream().filter(c -> !absent.contains(c.vertex()) && !absent.contains(c.pixel())).collect(Collectors.toList());
        Predicate<ShaderList.Combination> isLeftOut = c -> leftOut.contains(c.pixel()) || leftOutVertex.contains(c.vertex());
        List<ShaderList.Combination> out = there.stream().filter(isLeftOut).collect(Collectors.toList());
        List<ShaderList.Combination> missing = there.stream().filter(c -> !isLeftOut.test(c) && !isMade(c)).collect(Collectors.toList());
        int done = there.size() - out.size() - missing.size();
        return new Standing(Math.max(0, done - refused), there.size(), out.size(), Math.min(refused, done), ShaderList.of(missing));
    }

    private void save() throws IOException {
        Files.createDirectories(folder);
        String text = "version=" + version + "\nlabel=" + label + "\noptions=" + String.join(",", options) + "\ncache=" + cache + "\ncache_bytes=" + cacheBytes + "\nmade_at=" + madeAt + "\nrefused=" + refused
                + "\nstrikes=" + strikes + "\nleft_out=" + words(leftOut) + "\nleft_out_vertex=" + words(leftOutVertex) + "\nabsent=" + words(absent)
                + "\nabsent_for=" + absentFor + "\nretried=" + words(retried) + "\ndeferred=" + words(deferred) + "\nprobe="
                + (probe == 0 ? "" : hex(probe)) + "\nsuspects="
                + suspects.stream().map(ShaderPack::words).collect(Collectors.joining(";")) + "\n";
        write(folder.resolve("pack.txt"), text.getBytes(StandardCharsets.UTF_8));
    }

    /** The driver's version as a Vulkan pipeline cache has it in its header: vendor, device and the cache's UUID. Empty for no such header. */
    static String version(byte[] head) {
        if (head.length < 32 || head[0] != 32 || head[4] != 1) return "";
        StringBuilder hex = new StringBuilder();
        for (byte b : Arrays.copyOfRange(head, 8, 32)) hex.append(String.format("%02x", b & 0xff));
        return hex.toString();
    }

    public static String hex(long hash) {
        return String.format("%016x", hash);
    }

    private static String words(Collection<Long> hashes) {
        return hashes.stream().map(ShaderPack::hex).collect(Collectors.joining(","));
    }

    private static List<Long> hashes(String words) {
        List<Long> all = new ArrayList<>();
        for (String word : words.split(",")) {
            try {
                if (!word.isEmpty()) all.add(Long.parseUnsignedLong(word, 16));
            } catch (NumberFormatException e) {
                // (cut short: it is found again)
            }
        }
        return all;
    }

    private static String word(RuntimeConfig text, String key) {
        String value = text.get(key);
        return value == null ? "" : value;
    }

    private static long number(RuntimeConfig text, String key) {
        try {
            return Long.parseLong(word(text, key));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static byte[] bytes(Path file) throws IOException {
        try {
            return Files.readAllBytes(file);
        } catch (NoSuchFileException e) {
            return new byte[0];
        }
    }

    /** Whole or not at all, and on the storage before its name is given: a battery that runs out costs nothing noted before. */
    private static void write(Path file, byte[] bytes) throws IOException {
        Path whole = file.resolveSibling(file.getFileName() + ".new");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(whole.toFile())) {
            out.write(bytes);
            out.getFD().sync();
        }
        Files.move(whole, file, StandardCopyOption.ATOMIC_MOVE);
    }
}
