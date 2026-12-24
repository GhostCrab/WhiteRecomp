// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * What has been prepared for the driver: which combinations are in its cache, which shaders are left out, and when. The cache itself is the
 * Runtime's {@code vk_pipelines.bin}; this is the App's note of what went into it, in a folder of its own ({@code pack.txt}, {@code KEY=value}
 * lines, and {@code made.bin}, a list in the Runtime's format).
 *
 * <p>The note holds for one driver and one version of it alone ({@link #see}). A note that no longer fits the cache is forgotten, so that
 * what it claimed is made again.
 */
public final class ShaderPack {
    /** Its place in the App's private folder. */
    public static final String FOLDER = "shaders";

    private final Path folder;
    private String driver = "";
    private String cache = ""; // (the driver's version: the cache's own header)
    private long cacheBytes;
    private long madeAt;
    private int refused;
    private int strikes;
    private ShaderList made = new ShaderList();
    private boolean appendable; // (made.bin is there and whole: a batch is added at its end)
    private final Set<Long> leftOut = new LinkedHashSet<>(); // (pixel shaders that ended the process)
    private final Set<Long> absent = new LinkedHashSet<>(); // (shaders the lists name that aren't in the game's files)
    private final List<List<Long>> suspects = new ArrayList<>(); // (pixel shaders of a batch that ended the process, halved)

    private ShaderPack(Path folder) {
        this.folder = folder;
    }

    /** What the folder has; an empty one for what can't be read, which only means making it again. */
    public static ShaderPack open(Path folder) {
        ShaderPack pack = new ShaderPack(folder);
        try {
            pack.read();
        } catch (IOException e) {
            return new ShaderPack(folder);
        }
        return pack;
    }

    private void read() throws IOException {
        RuntimeConfig text = new RuntimeConfig(new String(bytes(folder.resolve("pack.txt")), StandardCharsets.UTF_8));
        driver = word(text, "driver");
        cache = word(text, "cache");
        cacheBytes = number(text, "cache_bytes");
        madeAt = number(text, "made_at");
        refused = (int) number(text, "refused");
        strikes = (int) number(text, "strikes");
        leftOut.addAll(hashes(word(text, "left_out")));
        absent.addAll(hashes(word(text, "absent")));
        for (String group : word(text, "suspects").split(";")) {
            if (!group.isEmpty()) suspects.add(new ArrayList<>(hashes(group)));
        }
        Optional<ShaderList> noted = ShaderList.read(bytes(folder.resolve("made.bin")));
        appendable = noted.isPresent() && noted.get().broken() == 0; // (else cut short in the middle: written whole the next time)
        made = noted.orElseGet(ShaderList::new);
    }

    /**
     * Looks at the driver and its cache as they are now, and forgets what no longer holds: another driver or version of it forgets all, a cache
     * that is gone or smaller than it was noted forgets what was made. It is forgotten on the storage too.
     *
     * @param driverNow the driver the game is set to, with its version as far as the App knows one
     * @param cacheHead the first bytes of the cache file; empty when there is none
     * @param cacheSize the cache file's size; 0 when there is none
     */
    public void see(String driverNow, byte[] cacheHead, long cacheSize) throws IOException {
        if (!look(driverNow, cacheHead, cacheSize)) return;
        Files.deleteIfExists(folder.resolve("made.bin"));
        appendable = false;
        save();
    }

    /**
     * The same without touching the storage, for the page: a driver that is picked and put back costs nothing.
     *
     * @return whether anything was forgotten
     */
    public boolean look(String driverNow, byte[] cacheHead, long cacheSize) {
        String version = version(cacheHead);
        boolean otherDriver = !driver.equals(driverNow) || !cache.isEmpty() && !version.isEmpty() && !cache.equals(version);
        boolean cacheLost = made.size() > 0 && (version.isEmpty() || cacheSize < cacheBytes - cacheBytes / 10);
        if (!otherDriver && !cacheLost) return false;
        if (otherDriver) {
            leftOut.clear();
            suspects.clear();
            strikes = 0;
        }
        made = new ShaderList();
        appendable = false;
        refused = 0;
        madeAt = 0;
        cacheBytes = 0;
        cache = "";
        driver = driverNow;
        return true;
    }

    public Path folder() {
        return folder;
    }

    /** A batch is in the cache, which is written: note it. */
    public void made(ShaderList batch, int refusedNow, byte[] cacheHead, long cacheSize, long now) throws IOException {
        List<ShaderList.Combination> fresh = batch.combinations().stream().filter(c -> !made.contains(c)).collect(Collectors.toList());
        made.add(batch);
        refused += refusedNow;
        cache = version(cacheHead);
        cacheBytes = cacheSize;
        madeAt = now;
        Files.createDirectories(folder);
        if (appendable) {
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(folder.resolve("made.bin").toFile(), true)) {
                out.write(ShaderList.of(fresh).recordBytes());
                out.getFD().sync();
            }
        } else {
            write(folder.resolve("made.bin"), made.bytes());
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

    public Set<Long> absent() {
        return absent;
    }

    public ShaderList made() {
        return made;
    }

    public long madeAt() {
        return madeAt;
    }

    public long cacheBytes() {
        return cacheBytes;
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
        List<ShaderList.Combination> out = there.stream().filter(c -> leftOut.contains(c.pixel())).collect(Collectors.toList());
        List<ShaderList.Combination> missing = there.stream().filter(c -> !leftOut.contains(c.pixel()) && !made.contains(c)).collect(Collectors.toList());
        int done = there.size() - out.size() - missing.size();
        return new Standing(Math.max(0, done - refused), there.size(), out.size(), Math.min(refused, done), ShaderList.of(missing));
    }

    private void save() throws IOException {
        Files.createDirectories(folder);
        String text = "driver=" + driver + "\ncache=" + cache + "\ncache_bytes=" + cacheBytes + "\nmade_at=" + madeAt + "\nrefused=" + refused
                + "\nstrikes=" + strikes + "\nleft_out=" + words(leftOut) + "\nabsent=" + words(absent) + "\nsuspects="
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
