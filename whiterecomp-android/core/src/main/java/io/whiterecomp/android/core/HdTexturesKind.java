// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.archive.ArchiveList;
import io.whiterecomp.android.core.archive.GameArchive;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The folder that Upstream's launcher makes HD Textures into (its hd.odin), told by the marker it writes last, {@code whiterecomp_hd.txt}:
 * the archives of one voice language, {@code sys/} and {@code zone/}, and maybe HD Fonts and GUI's {@code hd_textures/} beside them.
 *
 * <p>It is taken only whole and only for this game. The marker says which language and how many areas' archives; the sizes it doesn't
 * say come from the folder's own lists of files: an archive must end where the last entry of its lists ends, rounded up to a sector at
 * most. And each list must name the same files as the game's own, which is only read.
 */
final class HdTexturesKind implements ModKind {
    private static final int SECTOR = 2048;
    private static final int MOST_LIST = 1 << 23; // (the game's largest has 260 kB)

    /** The marker, read: the voices' letter and how many areas and models it names. */
    private record Made(String region, int zones, int models) {}

    /** What of the picked folder is this Mod's, each file by its path from the marker's folder, in lower case. */
    private record Folder(Made made, Map<String, ModSource.Item> files) {}

    private static ModRefused unfinished() {
        return new ModRefused("That folder of HD Textures isn't finished, or a file of it is missing or cut short. Make them again on the PC, "
                + "or copy the folder again.");
    }

    @Override
    public ModImport.Found look(ModSource source) throws IOException {
        Folder folder = folder(source);
        if (folder == null) return null;
        Map<ModSource.Item, String> wanted = wanted(folder, source);
        long textures = 0, fonts = 0;
        for (Map.Entry<ModSource.Item, String> file : wanted.entrySet()) {
            if (file.getKey().bytes() < 0) throw unfinished();
            if (file.getValue().startsWith(HdFonts.NAME + "/")) fonts += file.getKey().bytes();
            else textures += file.getKey().bytes();
        }
        long bytes = textures + fonts + info(folder.made, textures, fonts > 0).length + (fonts > 0 ? fontsMarker(fonts).length : 0);
        return new ModImport.Found("HD Textures", HdTextures.FOLDER, bytes, this,
                ModStaging.version(wanted), 0);
    }

    private static Folder folder(ModSource source) throws IOException {
        Optional<ModSource.Item> marker = source.items().stream().filter(i -> i.named(HdTextures.MARKER))
                .min(Comparator.comparingInt(i -> i.path().length()));
        if (!marker.isPresent()) return null;
        String top = marker.get().lower().substring(0, marker.get().path().length() - HdTextures.MARKER.length());
        Map<String, ModSource.Item> files = new LinkedHashMap<>();
        for (ModSource.Item item : source.items()) {
            if (item.lower().startsWith(top)) files.put(item.lower().substring(top.length()), item);
        }
        RuntimeConfig text = new RuntimeConfig(new String(read(source, marker.get()), StandardCharsets.UTF_8));
        String region = text.get("region");
        if (region == null || !(region.trim().equals("u") || region.trim().equals("c"))) throw unfinished();
        Made made = new Made(region.trim(), number(text.get("zones")), number(text.get("models")));
        if (made.zones == 0 && made.models == 0) throw unfinished();
        return new Folder(made, files);
    }

    private static int number(String value) throws ModRefused {
        try {
            int n = Integer.parseInt(value == null ? "" : value.trim());
            if (n >= 0) return n;
        } catch (NumberFormatException e) {
            // (below)
        }
        throw unfinished();
    }

    private static String list(String name, String region) {
        return "sys/" + name + region + ".win32.bin";
    }

    /** The areas' archives of the voices: the names, by the area's name such as "z002u". */
    private static Map<String, String> zones(Folder folder) {
        Pattern archive = Pattern.compile("zone/white_(z\\d{3}[a-z]?" + folder.made.region + ")_img\\.win32\\.bin");
        Map<String, String> zones = new LinkedHashMap<>();
        for (String name : folder.files.keySet()) {
            Matcher match = archive.matcher(name);
            if (match.matches()) zones.put(match.group(1), name);
        }
        return zones;
    }

    private static Map<ModSource.Item, String> wanted(Folder folder, ModSource source) throws IOException {
        String r = folder.made.region;
        Map<ModSource.Item, String> wanted = new LinkedHashMap<>();
        for (String[] pair : new String[][] {{"filelist", "white_img", "" + folder.made.zones}, {"filelist_scr", "white_scr", "" + folder.made.models}}) {
            String list = list(pair[0], r), data = list(pair[1], r);
            boolean there = folder.files.containsKey(list) || folder.files.containsKey(data);
            if (!there && pair[2].equals("0")) continue;
            if (!folder.files.containsKey(list) || !folder.files.containsKey(data)) throw unfinished();
            wanted.put(folder.files.get(list), list);
            wanted.put(folder.files.get(data), data);
        }
        Map<String, String> zones = zones(folder);
        if (zones.size() != folder.made.zones) throw unfinished();
        for (String name : zones.values()) wanted.put(folder.files.get(name), name);
        HdFontsKind.wanted(source).forEach((item, name) -> wanted.put(item, HdFonts.NAME + "/" + name));
        Set<String> names = new HashSet<>();
        for (String name : wanted.values()) {
            if (!ModSource.safe(name) || !names.add(name.toLowerCase(Locale.ROOT))) {
                throw new ModRefused("That folder has names that can't be kept apart on this device. It was left alone.");
            }
        }
        return wanted;
    }

    @Override
    public void check(ModSource source, ModImport.Device device) throws IOException {
        Folder folder = folder(source);
        wanted(folder, source);
        Path game = device.game();
        if (game == null) throw new ModRefused("Add the game first: HD Textures are checked against its files.");
        Path white = game.resolve("white_data");
        String r = folder.made.region;
        if (!Files.isRegularFile(white.resolve(list("white_img", r)))) {
            throw new ModRefused("Those HD Textures were made for " + (r.equals("u") ? "English" : "Japanese")
                    + " voices, and the game here has no files for them.");
        }
        Map<String, String> zones = zones(folder);
        // (the areas' lists are files of the main archive; a folder with areas has one of its own)
        List<GameArchive.Entry> zoneLists = new ArrayList<>();
        Map<String, Long> ends = new HashMap<>();
        for (String[] pair : new String[][] {{"filelist", "white_img"}, {"filelist_scr", "white_scr"}}) {
            String list = list(pair[0], r), data = list(pair[1], r);
            if (!folder.files.containsKey(data)) continue;
            List<GameArchive.Entry> entries = entries(read(source, folder.files.get(list)), list);
            same(entries, entries(Files.readAllBytes(white.resolve(list)), list));
            long end = 0;
            for (GameArchive.Entry entry : entries) {
                end = Math.max(end, entry.offset() + entry.packedSize());
                Matcher zone = Pattern.compile("zone/filelist_(z\\d{3}[a-z]?" + r + ")\\.win32\\.bin").matcher(entry.path());
                if (pair[0].equals("filelist") && zone.matches() && zones.containsKey(zone.group(1))) zoneLists.add(entry);
            }
            size(folder.files.get(data), end);
        }
        if (zoneLists.size() != zones.size()) throw unfinished();
        if (zones.isEmpty()) return;
        Map<String, byte[]> gameLists = gameLists(white, r, zoneLists);
        for (Map.Entry<String, byte[]> list : read(source, folder.files.get(list("white_img", r)), zoneLists).entrySet()) {
            String zone = list.getKey().substring("zone/filelist_".length(), list.getKey().length() - ".win32.bin".length());
            String archive = zones.get(zone);
            List<GameArchive.Entry> entries = entries(list.getValue(), list.getKey());
            byte[] original = gameLists.get(list.getKey());
            if (original == null || !Files.isRegularFile(white.resolve(archive))) throw otherGame();
            same(entries, entries(original, list.getKey()));
            long end = 0;
            for (GameArchive.Entry entry : entries) end = Math.max(end, entry.offset() + entry.packedSize());
            size(folder.files.get(archive), end);
        }
    }

    private static ModRefused otherGame() {
        return new ModRefused("Those HD Textures were made from another version of the game than the one here.");
    }

    private static void size(ModSource.Item data, long end) throws ModRefused {
        if (data.bytes() < end || data.bytes() > (end + SECTOR - 1) / SECTOR * SECTOR) throw unfinished();
    }

    private static List<GameArchive.Entry> entries(byte[] list, String what) throws IOException {
        try {
            List<GameArchive.Entry> entries = new ArrayList<>();
            for (ArchiveList.Item item : ArchiveList.parse(list, what).items()) entries.add(item.entry());
            return entries;
        } catch (IOException | RuntimeException e) {
            throw unfinished();
        }
    }

    private static void same(List<GameArchive.Entry> ours, List<GameArchive.Entry> games) throws ModRefused {
        Set<String> a = new HashSet<>(), b = new HashSet<>();
        for (GameArchive.Entry entry : ours) a.add(entry.path());
        for (GameArchive.Entry entry : games) b.add(entry.path());
        if (!a.equals(b)) throw otherGame();
    }

    private static Map<String, byte[]> gameLists(Path white, String r, List<GameArchive.Entry> wanted) throws IOException {
        Set<String> paths = new HashSet<>();
        for (GameArchive.Entry entry : wanted) paths.add(entry.path());
        Map<String, byte[]> lists = new HashMap<>();
        try (GameArchive main = GameArchive.open(white.resolve(list("filelist", r)), white.resolve(list("white_img", r)))) {
            for (GameArchive.Entry entry : main.entries()) {
                if (paths.contains(entry.path())) lists.put(entry.path(), main.read(entry));
            }
        }
        return lists;
    }

    /** A small file, whole. */
    private static byte[] read(ModSource source, ModSource.Item item) throws IOException {
        if (item.bytes() < 0 || item.bytes() > MOST_LIST) throw unfinished();
        byte[] bytes = new byte[(int) item.bytes()];
        try (InputStream in = source.open(item)) {
            fill(in, bytes);
        }
        return bytes;
    }

    /** Entries of the folder's main archive, unpacked, by their paths: read in one go, the rest passed over. */
    private static Map<String, byte[]> read(ModSource source, ModSource.Item data, List<GameArchive.Entry> wanted) throws IOException {
        List<GameArchive.Entry> inOrder = new ArrayList<>(wanted);
        inOrder.sort(Comparator.comparingLong(GameArchive.Entry::offset));
        Map<String, byte[]> read = new LinkedHashMap<>();
        try (InputStream in = source.open(data)) {
            long at = 0;
            for (GameArchive.Entry entry : inOrder) {
                if (entry.offset() < at || entry.packedSize() < 0 || entry.packedSize() > MOST_LIST || entry.size() < 0 || entry.size() > MOST_LIST) {
                    throw unfinished();
                }
                ModStaging.skip(in, entry.offset() - at);
                byte[] stored = new byte[entry.packedSize()];
                fill(in, stored);
                at = entry.offset() + entry.packedSize();
                try {
                    read.put(entry.path(), GameArchive.unpacked(stored, entry));
                } catch (IOException e) {
                    throw unfinished();
                }
            }
        }
        return read;
    }

    private static void fill(InputStream in, byte[] into) throws IOException {
        for (int at = 0, n; at < into.length; at += n) {
            n = in.read(into, at, into.length - at);
            if (n < 0) throw unfinished();
        }
    }

    private static byte[] info(Made made, long textures, boolean fonts) {
        return ("region=" + made.region + "\nzones=" + made.zones + "\nmodels=" + made.models + "\nbytes=" + textures + "\nfonts="
                + (fonts ? 1 : 0) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] fontsMarker(long bytes) {
        return ("bytes=" + bytes + "\n").getBytes(StandardCharsets.UTF_8);
    }

    /** What a folder of the launcher's may hold beside what is taken, and be moved with it. */
    private static final List<String> BESIDE = Arrays.asList(HdTextures.MARKER, "whiterecomp_hd_gui.txt", "discarded.txt", "hd_import.log",
            HdTextures.INFO, ModImport.MARKER, HdFonts.NAME + "/" + ModImport.MARKER);

    @Override
    public Path movable(ModSource source) throws IOException {
        if (source.folderPath() == null) return null;
        Folder folder = folder(source);
        Map<ModSource.Item, String> wanted = wanted(folder, source);
        ModSource.Item marker = folder.files.get(HdTextures.MARKER);
        String top = marker.path().substring(0, marker.path().length() - HdTextures.MARKER.length());
        for (ModSource.Item item : folder.files.values()) {
            String name = item.path().substring(top.length()), as = wanted.get(item);
            // (the Runtime looks for the names as they are spelled here)
            if (as != null ? !as.equals(name) : !BESIDE.contains(name)) return null;
        }
        return top.isEmpty() ? source.folderPath() : source.folderPath().resolve(top);
    }

    @Override
    public List<String> records() {
        return Arrays.asList(HdTextures.INFO, ModImport.MARKER, HdFonts.NAME + "/" + ModImport.MARKER);
    }

    @Override
    public void record(ModSource source, Path into) throws IOException {
        Folder folder = folder(source);
        long textures = 0, fonts = 0;
        for (Map.Entry<ModSource.Item, String> file : wanted(folder, source).entrySet()) {
            if (file.getValue().startsWith(HdFonts.NAME + "/")) fonts += file.getKey().bytes();
            else textures += file.getKey().bytes();
        }
        Files.write(into.resolve(HdTextures.INFO), info(folder.made, textures, fonts > 0));
        if (fonts > 0) Files.write(into.resolve(HdFonts.NAME).resolve(ModImport.MARKER), fontsMarker(fonts));
    }

    @Override
    public List<String> replaces(ModSource source) throws IOException {
        return HdFontsKind.wanted(source).isEmpty() ? Collections.emptyList() : Arrays.asList(HdFonts.FOLDER, HdFonts.FOLDER + ".aside");
    }

    @Override
    public void gather(ModFolders folders) throws IOException {
        HdTextures.gather(folders);
    }

    @Override
    public void unpack(ModSource source, ModStaging into) throws IOException {
        Folder folder = folder(source);
        Map<ModSource.Item, String> wanted = wanted(folder, source);
        into.copy(source, wanted);
        long textures = 0, fonts = 0;
        for (Map.Entry<ModSource.Item, String> file : wanted.entrySet()) {
            if (file.getValue().startsWith(HdFonts.NAME + "/")) fonts += file.getKey().bytes();
            else textures += file.getKey().bytes();
        }
        into.write(HdTextures.INFO, info(folder.made, textures, fonts > 0));
        if (fonts > 0) into.write(HdFonts.NAME + "/" + ModImport.MARKER, fontsMarker(fonts));
    }
}
