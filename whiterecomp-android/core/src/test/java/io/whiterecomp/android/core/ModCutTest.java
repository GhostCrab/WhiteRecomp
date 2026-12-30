// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the process ends at three moments of an add, a replace, a removal, a switch, a moving in or a receiving (moments,
// Folders.before), the Mods page is opened, another Mod is added, and the same is added again and cancelled. What a Mod is after
// the cut is what it was before or what it would have been, never a part of either (tickets 58 to 60, 65, 66: "a set or an import
// that is cut off at any moment is never in use, and never looks whole").
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModCutTest {
    @TempDir Path dir;

    /** The process is gone: nothing after it touches the storage. */
    private static final class Killed extends Error {
        private static final long serialVersionUID = 1L;
    }

    @AfterEach
    void unhook() {
        Folders.before = () -> {};
    }

    private interface Act {
        void on(World w) throws Exception;
    }

    /** One device with its storages, as fresh as after an install of the App. */
    private static final class World implements ModImport.Device {
        final Path top;
        final List<Path> places = new ArrayList<>();
        final ModsTest.FakeStore store = new ModsTest.FakeStore();
        final FakeConfig config = new FakeConfig("A=1\n");
        boolean moves;
        int stopAfter = Integer.MAX_VALUE, looks;

        World(Path top) throws IOException {
            this.top = top;
            places.add(top.resolve("mods"));
            Files.createDirectories(top);
            MadeUpHd.game(top.resolve("card"));
        }

        @Override
        public String busy() {
            return null;
        }

        @Override
        public long freeBytes(Path folder) {
            return 1L << 40;
        }

        @Override
        public boolean stopped() {
            return ++looks > stopAfter;
        }

        @Override
        public boolean batteryLow() {
            return false;
        }

        @Override
        public void pause() {}

        @Override
        public Path game() {
            return top.resolve("card/FINAL FANTASY XIII");
        }

        @Override
        public boolean moves() {
            return moves;
        }

        ModFolders folders() {
            return new ModFolders(places);
        }

        Mods mods() {
            return Mods.of(config, folders(), store, change -> "");
        }

        ModImport imports() {
            return new ModImport(folders(), this);
        }

        @SuppressWarnings("unchecked")
        <T extends Mod> T mod(Class<T> type) {
            return (T) mods().all().stream().filter(type::isInstance).findFirst().orElseThrow();
        }

        /** The picked folder: a copy of its own each time, since an import may move it. */
        Path picked(Map<String, byte[]> files) throws IOException {
            Path at = Files.createTempDirectory(top, "picked");
            return MadeUpHd.write(at, files);
        }

        void add(Map<String, byte[]> files) throws IOException {
            try (ModSource source = ModSource.folder(picked(files))) {
                ModImport imports = imports();
                ModImport.Found found = imports.look(source);
                found = imports.add(source, found, (done, of) -> {});
                mods().added(found, false);
                mods().writeLines(config);
            }
        }

        void remove(String folder) throws IOException {
            imports().remove(folder);
            mods().removed(folder);
            mods().writeLines(config);
        }

        /** The Mods page is opened, and then Play pressed. */
        void look() throws IOException {
            imports().sweep();
            mods().writeLines(config);
        }
    }

    private static String sum(Path file) throws IOException {
        return Files.isRegularFile(file) ? Arrays.hashCode(Files.readAllBytes(file)) + " " + Files.size(file) : "MISSING";
    }

    private static String sums(Path folder) throws IOException {
        Map<String, String> sums = new TreeMap<>();
        for (Path file : Folders.walk(folder)) {
            String name = folder.relativize(file).toString().replace('\\', '/');
            if (Files.isRegularFile(file) && !name.startsWith(".")) sums.put(name, sum(file));
        }
        return sums.toString();
    }

    /** What each Mod is to the Player and the game: its files and whether it is on; no entry for one that isn't installed. */
    private static Map<String, String> state(World w) throws IOException {
        Map<String, String> state = new TreeMap<>();
        HdTextures hd = w.mod(HdTextures.class);
        if (hd.installed()) {
            Map<String, String> files = new TreeMap<>();
            for (String rel : MadeUpHd.folder(100).keySet()) {
                if (!rel.startsWith("sys/") && !rel.startsWith("zone/")) continue;
                files.put(rel, sum(hd.on() ? hd.copy(rel).orElse(w.top.resolve("none"))
                        : w.folders().find(HdTextures.FOLDER).get().resolve(rel)));
            }
            state.put("textures", "on=" + hd.on() + " " + files);
        }
        HdFonts fonts = w.mod(HdFonts.class);
        if (fonts.installed()) {
            Path at = w.folders().find(HdFonts.FOLDER).orElseGet(() -> w.folders().find(HdFonts.FOLDER + ".aside").get());
            state.put("fonts", "on=" + fonts.on() + " " + sums(at));
        }
        for (Mod mod : w.mods().all()) {
            if (!(mod instanceof ModelsMod) || !((ModelsMod) mod).installed()) continue;
            Map<String, String> files = new TreeMap<>();
            for (Map.Entry<String, Path> file : ((ModelsMod) mod).files().entrySet()) files.put(file.getKey(), sum(file.getValue()));
            state.put(mod.name(), "on=" + mod.on() + " " + files);
        }
        Translations packs = w.mod(Translations.class);
        for (Translations.Pack pack : packs.packs()) {
            state.put("pack " + pack.folder(), "on=" + packs.chosen().map(Translations.Pack::folder).filter(pack.folder()::equals).isPresent()
                    + " " + sums(pack.dir()));
        }
        return state;
    }

    private static List<String> leftOvers(World w) throws IOException {
        List<String> left = new ArrayList<>();
        for (Path place : w.places) {
            for (Path path : Folders.walk(place)) {
                String name = path.getFileName().toString();
                if (name.endsWith(".old") || name.endsWith(".gone")) left.add(place.relativize(path).toString().replace('\\', '/'));
            }
        }
        return left;
    }

    /** A Mod that isn't installed, and whose page offers no "Remove" (it has no part), takes no room. */
    private static void takesNoRoom(World w, Map<String, String> state, String at) throws IOException {
        Map<String, String> folders = new LinkedHashMap<>();
        folders.put("textures", HdTextures.FOLDER);
        folders.put("fonts", HdFonts.FOLDER);
        folders.put("HD Models+", "hd_models");
        folders.put("Body Sculpting", "sculpt");
        for (Map.Entry<String, String> mod : folders.entrySet()) {
            if (state.containsKey(mod.getKey()) || w.folders().part(mod.getValue()) > 0) continue;
            for (Path place : w.places) {
                Path folder = place.resolve(mod.getValue());
                assertEquals("[]", Folders.walk(folder).stream().filter(Files::isRegularFile)
                        .filter(f -> !f.startsWith(folder.resolve("sculpt.brought"))).map(f -> place.relativize(f).toString())
                        .collect(Collectors.toList()).toString(), at + ": " + mod.getKey() + " takes room");
            }
        }
        if (!state.containsKey("textures") && w.folders().part(HdTextures.FOLDER) == 0) {
            for (Path place : w.places) {
                for (String part : new String[] {"hd/sys", "hd/zone"}) assertEquals(false, Files.exists(place.resolve(part)), at + ": " + part);
            }
        }
    }

    private static final Map<String, byte[]> OTHER = MadeUpPack.files("Other", "german");

    private int worlds;

    private World world(Act setup) throws Exception {
        World w = new World(dir.resolve("w" + worlds++));
        setup.on(w);
        w.look();
        return w;
    }

    /**
     * Where a cut can cost something: before the new one gets its name (the old one is aside by then), before the step after that
     * (its record), and once the first file of the old one is gone. A switch and a removal have fewer.
     */
    private static Set<Integer> moments(List<String> operations) {
        int named = -1, last = -1;
        for (int i = 0; i < operations.size(); i++) {
            String operation = operations.get(i);
            if (operation.equals("move in added") || operation.equals("move in moveIn")) named = i;
            if (operation.startsWith("move ")) last = i;
        }
        if (named < 0) named = last;
        int first = operations.indexOf(operations.stream().filter(o -> o.startsWith("delete ")).findFirst().orElse(""));
        Set<Integer> moments = new TreeSet<>(Arrays.asList(named, Math.min(named + 1, operations.size() - 1),
                first < 0 ? operations.size() - 1 : Math.min(first + 1, operations.size() - 1)));
        assertTrue(named >= 0, "no rename in " + operations);
        return moments;
    }

    /**
     * @param again what is added once more and cancelled, after the first cut
     */
    private void cuts(Act setup, Act act, Map<String, byte[]> again) throws Exception {
        boolean wentOn = false;
        World reference = world(setup);
        Map<String, String> before = state(reference);
        List<String> operations = new ArrayList<>();
        Folders.before = () -> operations.add(StackWalker.getInstance()
                .walk(frames -> frames.skip(1).limit(2).map(StackWalker.StackFrame::getMethodName).collect(Collectors.joining(" in "))));
        act.on(reference);
        Folders.before = () -> {};
        reference.look();
        Map<String, String> after = state(reference);
        for (int cut : moments(operations)) {
            World w = world(setup);
            int[] steps = {0};
            Folders.before = () -> {
                if (steps[0]++ >= cut) throw new Killed();
            };
            assertThrows(Killed.class, () -> act.on(w));
            Folders.before = () -> {};
            String where = "cut before operation " + cut + ", " + operations.get(cut);
            w.look();
            Map<String, String> found = state(w);
            Set<String> mods = new LinkedHashSet<>(before.keySet());
            mods.addAll(after.keySet());
            mods.addAll(found.keySet());
            for (String mod : mods) {
                String now = found.get(mod);
                if (!Objects.equals(now, before.get(mod)) && !Objects.equals(now, after.get(mod))) {
                    fail(where + ": " + mod + " is " + now + ", was " + before.get(mod) + ", would be " + after.get(mod));
                }
            }
            assertEquals("[]", leftOvers(w).toString(), where);
            takesNoRoom(w, found, where);
            if (wentOn) continue;
            wentOn = true;

            w.add(OTHER);
            w.look();
            Map<String, String> other = state(w);
            other.keySet().removeIf(name -> name.startsWith("pack translations/other"));
            Map<String, String> earlier = new TreeMap<>(found);
            earlier.keySet().removeIf(name -> name.startsWith("pack translations/other"));
            earlier.replaceAll((name, is) -> name.startsWith("pack ") ? is.replace("on=true", "on=false") : is);
            assertEquals(earlier, other, where + ", another Mod added");

            Map<String, String> withOther = state(w);
            w.looks = 0;
            w.stopAfter = 1;
            try {
                w.add(again);
                w.stopAfter = Integer.MAX_VALUE; // (it was done before it could be cancelled)
            } catch (ModImport.Stopped e) {
                w.stopAfter = Integer.MAX_VALUE;
                w.look();
                assertEquals(withOther, state(w), where + ", added again and cancelled");
                assertEquals("[]", leftOvers(w).toString(), where + ", added again and cancelled");
                takesNoRoom(w, state(w), where + ", added again and cancelled");
            }
        }
    }

    // ---- what is picked

    private static Map<String, byte[]> textures(int size, boolean fonts) throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(size);
        if (fonts) files.putAll(fonts(size));
        return files;
    }

    private static Map<String, byte[]> fonts(int version) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("hd_textures/hash_database.txt", ("0000000000000001 a\n# " + version + "\n").getBytes(StandardCharsets.UTF_8));
        files.put("hd_textures/a.dds", new byte[version]);
        files.put("hd_textures/b.dds", new byte[version + 1]);
        return files;
    }

    private static Map<String, byte[]> models(String from) {
        MadeUpModels.Folder folder = new MadeUpModels.Folder(from);
        folder.marker("lightning.txt", "Ultimate").models("c201", "c001");
        return folder.files;
    }

    private static Map<String, byte[]> bodies(String from) {
        MadeUpModels.Folder folder = new MadeUpModels.Folder(from);
        folder.marker("c201.txt", "55479555H").models("c201", "c001");
        return folder.files;
    }

    private static Map<String, byte[]> both(String from) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        models(from).forEach((name, bytes) -> files.put("hdmodels/" + name, bytes));
        bodies(from).forEach((name, bytes) -> files.put("sculpt/" + name, bytes));
        return files;
    }

    private static Map<String, byte[]> pack(int version) {
        Map<String, byte[]> files = MadeUpPack.files("Made", "french");
        files.put("files/scene/other/plain.bin", new byte[] {(byte) version});
        return files;
    }

    // ---- the cuts

    @Test
    void addingHdTexturesWithTheirFonts() throws Exception {
        cuts(w -> {}, w -> w.add(textures(100, true)), textures(100, true));
    }

    @Test
    void replacingHdTexturesAndTheirFonts() throws Exception {
        cuts(w -> w.add(textures(100, true)), w -> w.add(textures(160, true)), textures(160, true));
    }

    @Test
    void replacingHdFontsBesideHdTextures() throws Exception {
        cuts(w -> {
            w.add(textures(100, false));
            w.add(fonts(10));
        }, w -> w.add(fonts(20)), fonts(20));
    }

    @Test
    void removingHdTextures() throws Exception {
        cuts(w -> w.add(textures(100, true)), w -> w.remove(HdTextures.FOLDER), textures(100, true));
    }

    @Test
    void removingHdFontsThatAreOffBesideHdTextures() throws Exception {
        cuts(w -> {
            w.add(textures(100, true));
            w.mod(HdFonts.class).setOn(false);
        }, w -> w.remove(HdFonts.FOLDER), fonts(100));
    }

    @Test
    void switchingHdTexturesAndHdFontsOffAndOn() throws Exception {
        Act both = w -> w.add(textures(100, true));
        cuts(both, w -> w.mod(HdTextures.class).setOn(false), textures(100, true));
        cuts(both, w -> w.mod(HdFonts.class).setOn(false), textures(100, true));
        cuts(w -> {
            both.on(w);
            w.mod(HdTextures.class).setOn(false);
        }, w -> w.mod(HdTextures.class).setOn(true), textures(100, true));
        cuts(w -> {
            both.on(w);
            w.mod(HdFonts.class).setOn(false);
        }, w -> w.mod(HdFonts.class).setOn(true), textures(100, true));
    }

    @Test
    void movingHdTexturesIn() throws Exception {
        cuts(w -> {
            w.add(textures(100, false));
            w.moves = true;
        }, w -> w.add(textures(160, true)), textures(160, true));
    }

    @Test
    void addingAndReplacingModels() throws Exception {
        cuts(w -> {}, w -> w.add(both("first")), both("first"));
        cuts(w -> w.add(both("first")), w -> w.add(both("second")), both("second"));
    }

    @Test
    void removingModels() throws Exception {
        cuts(w -> w.add(both("first")), w -> w.remove("hd_models"), models("first"));
        cuts(w -> w.add(both("first")), w -> w.remove("sculpt"), bodies("first"));
    }

    @Test
    void addingReplacingAndRemovingAPack() throws Exception {
        cuts(w -> {}, w -> w.add(pack(1)), pack(1));
        cuts(w -> w.add(pack(1)), w -> w.add(pack(2)), pack(2));
        cuts(w -> w.add(pack(1)), w -> w.remove("translations/made"), pack(1));
    }

    @Test
    void anOlderCopyOnTheOtherStorage() throws Exception {
        Act both = w -> {
            w.places.add(w.top.resolve("card-mods"));
            w.places.add(0, w.places.remove(1)); // (the game was there once: the Mod was added to it)
            w.add(models("older"));
            Path older = w.places.get(0).resolve("hd_models");
            w.places.add(0, w.places.remove(1));
            w.add(models("first"));
            MadeUpHd.write(older, models("older")); // (and its copy was left there)
            Files.write(older.resolve(".whiterecomp"), "bytes=1\n".getBytes(StandardCharsets.UTF_8));
            Files.write(older.resolve("info.txt"), Files.readAllBytes(w.places.get(0).resolve("hd_models/info.txt")));
        };
        cuts(both, w -> w.remove("hd_models"), models("first"));
    }

    @Test
    void receivingModelsFromAPc() throws Exception {
        Act receive = w -> {
            PcInbox inbox = PcInbox.of(w.folders(), PcMod.HD_MODELS);
            List<PcInbox.Offered> offered = new ArrayList<>();
            Map<String, byte[]> files = models("first");
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                offered.add(new PcInbox.Offered(file.getKey(), file.getValue().length, PcInbox.hex(PcClient.sha(file.getValue()))));
            }
            long[] have = inbox.reconcile(offered);
            for (int i = 0; i < offered.size(); i++) {
                if (have[i] == offered.get(i).size()) continue;
                byte[] content = files.get(offered.get(i).name());
                try (PcInbox.Arriving arriving = inbox.arriving(offered.get(i), have[i])) {
                    arriving.write(Arrays.copyOfRange(content, (int) have[i], content.length));
                    assertEquals(true, arriving.finish());
                }
            }
            try (ModSource source = ModSource.folder(inbox.files())) {
                ModImport imports = w.imports();
                ModImport.Found found = imports.add(source, imports.look(source), (done, of) -> {});
                w.mods().added(found, true);
                w.mods().writeLines(w.config);
            }
            inbox.clear();
        };
        cuts(w -> {}, receive, models("first"));
        // (the transfer goes on after each cut as well)
        cuts(receive, receive, models("first"));
    }
}
