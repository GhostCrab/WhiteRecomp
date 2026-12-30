// SPDX-License-Identifier: GPL-3.0-or-later
// What ModCutTest and ModCutModelsTest share, two classes so that they run side by side: a device with Mods, and an act on them that is ended at
// three moments.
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
import org.junit.jupiter.api.io.TempDir;

abstract class ModCutRig {
    @TempDir Path dir;

    /** The process is gone: nothing after it touches the storage. */
    static final class Killed extends Error {
        private static final long serialVersionUID = 1L;
    }

    @AfterEach
    void unhook() {
        Folders.before = () -> {};
    }

    interface Act {
        void on(World w) throws Exception;
    }

    /** One device with its storages, as fresh as after an install of the App. */
    static final class World implements ModImport.Device {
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

    static String sum(Path file) throws IOException {
        return Files.isRegularFile(file) ? Arrays.hashCode(Files.readAllBytes(file)) + " " + Files.size(file) : "MISSING";
    }

    static String sums(Path folder) throws IOException {
        Map<String, String> sums = new TreeMap<>();
        for (Path file : Folders.walk(folder)) {
            String name = folder.relativize(file).toString().replace('\\', '/');
            if (Files.isRegularFile(file) && !name.startsWith(".")) sums.put(name, sum(file));
        }
        return sums.toString();
    }

    /** What each Mod is to the Player and the game: its files and whether it is on; no entry for one that isn't installed. */
    static Map<String, String> state(World w) throws IOException {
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

    static List<String> leftOvers(World w) throws IOException {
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
    static void takesNoRoom(World w, Map<String, String> state, String at) throws IOException {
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

    static final Map<String, byte[]> OTHER = MadeUpPack.files("Other", "german");

    int worlds;

    World world(Act setup) throws Exception {
        World w = new World(dir.resolve("w" + worlds++));
        setup.on(w);
        w.look();
        return w;
    }

    /**
     * Where a cut can cost something: before the new one gets its name (the old one is aside by then), before the step after that
     * (its record), and once the first file of the old one is gone. A switch and a removal have fewer.
     */
    static Set<Integer> moments(List<String> operations) {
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
    void cuts(Act setup, Act act, Map<String, byte[]> again) throws Exception {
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

    static Map<String, byte[]> textures(int size, boolean fonts) throws IOException {
        Map<String, byte[]> files = MadeUpHd.folder(size);
        if (fonts) files.putAll(fonts(size));
        return files;
    }

    static Map<String, byte[]> fonts(int version) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("hd_textures/hash_database.txt", ("0000000000000001 a\n# " + version + "\n").getBytes(StandardCharsets.UTF_8));
        files.put("hd_textures/a.dds", new byte[version]);
        files.put("hd_textures/b.dds", new byte[version + 1]);
        return files;
    }

    static Map<String, byte[]> models(String from) {
        MadeUpModels.Folder folder = new MadeUpModels.Folder(from);
        folder.marker("lightning.txt", "Ultimate").models("c201", "c001");
        return folder.files;
    }

    static Map<String, byte[]> bodies(String from) {
        MadeUpModels.Folder folder = new MadeUpModels.Folder(from);
        folder.marker("c201.txt", "55479555H").models("c201", "c001");
        return folder.files;
    }

    static Map<String, byte[]> both(String from) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        models(from).forEach((name, bytes) -> files.put("hdmodels/" + name, bytes));
        bodies(from).forEach((name, bytes) -> files.put("sculpt/" + name, bytes));
        return files;
    }

    static Map<String, byte[]> pack(int version) {
        Map<String, byte[]> files = MadeUpPack.files("Made", "french");
        files.put("files/scene/other/plain.bin", new byte[] {(byte) version});
        return files;
    }
}
