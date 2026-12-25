// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the changed set of the game's data, on a made-up game (MadeUpArchives), read back as the Runtime reads it.
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.Translations;
import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.archive.Ztr;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModFilesTest {
    private static final Set<String> ALL = Collections.emptySet();
    private static final ModFiles.Progress QUIET = (done, total) -> {};

    @TempDir Path temp;
    private Path game, app;
    private final Config config = new Config("XRC_AIRSHIP=1\nXRC_HARD=1,1,1,0,0,0,0,0\n");
    private long free = 1L << 30;

    private static final class Config implements OptionsTable.ConfigFile {
        String text;

        Config(String text) {
            this.text = text;
        }

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String now) {
            text = now;
        }

        @Override
        public boolean gameRuns() {
            return false;
        }
    }

    /** No Mod that is added from a file is chosen. */
    private static final class NoChoices implements Mods.Store {
        @Override
        public String read() {
            return "";
        }

        @Override
        public void write(String text) {}
    }

    @BeforeEach
    void aGame() throws IOException {
        game = MadeUpArchives.game(temp.resolve("card"), "u", "c");
        app = temp.resolve("app");
    }

    private ModFiles files() {
        return files(ModFiles.sources(config, new NoChoices(), new Translations(new ModFolders(List.of()), new NoChoices()), new ModFolders(List.of())));
    }

    private ModFiles files(List<ChangeSource> sources) {
        return new ModFiles(app, ModFiles.in(game), sources, folder -> free);
    }

    /** Every file under a folder with its bytes' sum and date. */
    private static Map<String, String> sums(Path folder) throws IOException, NoSuchAlgorithmException {
        Map<String, String> sums = new TreeMap<>();
        for (Path file : Folders.walk(folder)) {
            if (!Files.isRegularFile(file)) continue;
            StringBuilder sum = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(file))) sum.append(String.format("%02x", b));
            sums.put(folder.relativize(file).toString(), sum + " " + Files.getLastModifiedTime(file));
        }
        return sums;
    }

    /** An entry of an archive as the Runtime would read it with the set: through the set's list and extension. */
    private byte[] read(String list, String data, String path) throws IOException {
        Path set = app.resolve("changed-data");
        try (GameArchive archive = GameArchive.open(Files.readAllBytes(set.resolve(list)), game.resolve("white_data").resolve(data),
                set.resolve(data + ".xrcext"))) {
            return archive.read(archive.entries().stream().filter(e -> e.path().equals(path)).findFirst().orElseThrow());
        }
    }

    /** The zone's list as the set has it: an entry of the main archive. */
    private byte[] readZone(String r, String path) throws IOException {
        byte[] list = read("sys/filelist" + r + ".win32.bin", "sys/white_img" + r + ".win32.bin", "zone/filelist_z105" + r + ".win32.bin");
        try (GameArchive archive = GameArchive.open(list, game.resolve("white_data/zone/white_z105" + r + "_img.win32.bin"),
                app.resolve("changed-data/zone/white_z105" + r + "_img.win32.bin.xrcext"))) {
            return archive.read(archive.entries().stream().filter(e -> e.path().equals(path)).findFirst().orElseThrow());
        }
    }

    @Test
    void theArkOnGivesASetForBothRegionsThatReadsBack() throws Exception {
        ModFiles files = files();
        assertEquals(ModFiles.State.TO_MAKE, files.state(ALL));
        assertFalse(files.usable(ALL).isPresent());

        files.make(ALL, QUIET);

        assertEquals(ModFiles.State.CURRENT, files.state(ALL));
        assertEquals(Optional.of(app.resolve("changed-data")), files.usable(ALL));
        List<String> manifest = Files.readAllLines(app.resolve("changed-data/xrc_mods.txt"));
        assertEquals(4, manifest.size());
        assertEquals("- zone/white_z105u_img.win32.bin " + Files.size(game.resolve("white_data/zone/white_z105u_img.win32.bin")), manifest.get(0));
        assertEquals("sys/filelistu.win32.bin sys/white_imgu.win32.bin " + Files.size(game.resolve("white_data/sys/white_imgu.win32.bin")),
                manifest.get(1));
        assertTrue(manifest.get(3).startsWith("sys/filelistc.win32.bin sys/white_imgc.win32.bin "));
        assertEquals(List.of("zone/white_z105u_img.win32.bin", "sys/white_imgu.win32.bin", "zone/white_z105c_img.win32.bin",
                "sys/white_imgc.win32.bin"), files.archives());
        for (String r : new String[] {"u", "c"}) {
            Ztr text = Ztr.decode(readZone(r, MadeUpArchives.TEXT));
            assertArrayEquals(Ztr.line("WARP\u0000".substring(0, 4)), java.util.Arrays.copyOf(text.lines().get(0), 4));
            assertArrayEquals(new byte[] {'W', 'A', 'R', 'P', 0, 1}, text.lines().get(0));
            assertArrayEquals(Ztr.line("Stays"), text.lines().get(2));
            byte[] tile = readZone(r, MadeUpArchives.TILE);
            assertEquals(512 * 512 / 2, tile.length);
            assertFalse(java.util.Arrays.equals(tile, MadeUpArchives.tile(512)), "the tile was redrawn");
            assertArrayEquals(new byte[] {1, 2, 3}, readZone(r, MadeUpArchives.PLAIN));
            assertArrayEquals("first entry of the main archive".getBytes(StandardCharsets.US_ASCII),
                    read("sys/filelist" + r + ".win32.bin", "sys/white_img" + r + ".win32.bin", "db/first.bin"));
        }
    }

    @Test
    void theGamesFilesAreOnlyRead() throws Exception {
        Map<String, String> before = sums(game);
        for (Path file : Folders.walk(game)) if (Files.isRegularFile(file)) assertTrue(file.toFile().setReadOnly());
        files().make(ALL, QUIET);
        files().remove();
        assertEquals(before, sums(game));
        for (Path file : Folders.walk(game)) if (Files.isRegularFile(file)) assertTrue(file.toFile().setWritable(true));
    }

    @Test
    void withNothingWantedNoFileOfTheGameIsLookedAtAndNothingIsMade() throws IOException {
        config.text = "XRC_AIRSHIP=0\n";
        ModFiles files = new ModFiles(app, rel -> {
            throw new AssertionError("looked at " + rel);
        }, ModFiles.sources(config, new NoChoices(), new Translations(new ModFolders(List.of()), new NoChoices()), new ModFolders(List.of())), folder -> free);
        assertEquals(ModFiles.State.NOTHING, files.state(ALL));
        files.make(ALL, QUIET);
        assertFalse(Files.exists(app.resolve("changed-data")));
    }

    @Test
    void switchedOffTheSetGoesAndTheSettingsAreAsBefore() throws IOException {
        String off = "XRC_HARD=1,1,1,0,0,0,0,0\n# mine\n";
        config.text = off;
        Mods mods = Mods.of(config, new ModFolders(List.of()), new NoChoices(), change -> "");
        mods.writeLines(config, files().usable(ALL));
        assertEquals(off, config.text);

        config.text = off + "XRC_AIRSHIP=1\n";
        files().make(ALL, QUIET);
        mods.writeLines(config, files().usable(ALL));
        assertEquals(off + "XRC_AIRSHIP=1\nXRC_MOD_DIR=" + app.resolve("changed-data") + "\n", config.text);

        config.text = config.text.replace("XRC_AIRSHIP=1\n", "");
        assertEquals(ModFiles.State.TO_REMOVE, files().state(ALL));
        files().make(ALL, QUIET);
        mods.writeLines(config, files().usable(ALL));
        assertEquals(off, config.text);
        assertFalse(Files.exists(app.resolve("changed-data")));
        assertEquals(ModFiles.State.NOTHING, files().state(ALL));
    }

    @Test
    void aSetCutOffAtAnyEntryIsNeverInUseAndNeverLooksWhole() throws IOException {
        for (int stopAt = 0; ; stopAt++) {
            int[] steps = {0};
            int at = stopAt;
            boolean[] stopped = {false};
            try {
                files().make(ALL, (done, total) -> {
                    if (steps[0]++ == at) {
                        stopped[0] = true;
                        throw new StoppedException();
                    }
                });
            } catch (StoppedException e) {
                // (as a Build beginning would end it)
            }
            if (!stopped[0]) break;
            assertEquals(ModFiles.State.TO_MAKE, files().state(ALL), "stopped at " + stopAt);
            assertFalse(files().usable(ALL).isPresent());
            assertFalse(Files.exists(app.resolve("changed-data")));
            assertFalse(Files.exists(app.resolve("changed-data.new")));
        }
        assertEquals(ModFiles.State.CURRENT, files().state(ALL));
    }

    @Test
    void whatAKillLeftBehindDoesNotCount() throws IOException {
        // killed while the set was being written: the folder beside it, with files and no record
        Path half = Files.createDirectories(app.resolve("changed-data.new/sys"));
        Files.write(half.resolve("filelistu.win32.bin"), new byte[10]);
        Files.write(app.resolve("changed-data.new/xrc_mods.txt"), "x".getBytes(StandardCharsets.US_ASCII));
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        assertFalse(files().usable(ALL).isPresent());
        files().make(ALL, QUIET);
        assertFalse(Files.exists(app.resolve("changed-data.new")));
        assertEquals(ModFiles.State.CURRENT, files().state(ALL));
        // a file of a finished set cut short or gone, as by a full card
        Path ext = app.resolve("changed-data/sys/white_imgu.win32.bin.xrcext");
        byte[] whole = Files.readAllBytes(ext);
        Files.write(ext, java.util.Arrays.copyOf(whole, whole.length - 1));
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        Files.delete(ext);
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        // the record gone
        files().make(ALL, QUIET);
        Files.delete(app.resolve("changed-data/made.txt"));
        assertFalse(files().usable(ALL).isPresent());
    }

    @Test
    void itIsMadeAgainWhenSomethingItWasMadeFromChangedAndOnlyThen() throws IOException {
        files().make(ALL, QUIET);
        Path made = app.resolve("changed-data/made.txt");
        FileTime first = Files.getLastModifiedTime(made);
        // nothing changed, also an option that is none of its business
        config.text += "XRC_BOOST=1\n";
        assertEquals(ModFiles.State.CURRENT, files().state(ALL));
        // a date of an archive (a repair), a size, the zone's archive, another place of the game
        for (String rel : new String[] {"sys/white_imgu.win32.bin", "sys/filelistc.win32.bin", "zone/white_z105u_img.win32.bin",
                "sys/white_scrc.win32.bin"}) {
            files().make(ALL, QUIET);
            Path file = game.resolve("white_data").resolve(rel);
            Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 5000));
            assertEquals(ModFiles.State.TO_MAKE, files().state(ALL), rel);
        }
        files().make(ALL, QUIET);
        Path moved = temp.resolve("moved");
        Files.createDirectories(moved);
        Files.move(game, moved.resolve(game.getFileName()));
        game = moved.resolve("FINAL FANTASY XIII");
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        files().make(ALL, QUIET);
        assertNotEquals(first, null);
        // a new version of a Mod's rules
        assertEquals(ModFiles.State.TO_MAKE, files(List.of(new Renamed(new SeventhArk(config), "rules=2"))).state(ALL));
    }

    /** A source that says it was made from something else, or wants nothing, or fails. */
    private static final class Renamed implements ChangeSource {
        private final ChangeSource of;
        private final String madeFrom;

        Renamed(ChangeSource of, String madeFrom) {
            this.of = of;
            this.madeFrom = madeFrom;
        }

        @Override
        public String name() {
            return of.name();
        }

        @Override
        public boolean wanted() throws IOException {
            return of.wanted();
        }

        @Override
        public String madeFrom() {
            return madeFrom;
        }

        @Override
        public long bytes() throws IOException {
            return of.bytes();
        }

        @Override
        public boolean changesZone(String zone) {
            return of.changesZone(zone);
        }

        @Override
        public void changes(Archive archive, GameArchive read, Changes changes) throws IOException {
            of.changes(archive, read, changes);
        }
    }

    /** A Mod on the main archive: it rewrites one entry, takes another from a file, and points a third at the first. */
    private static class Made implements ChangeSource {
        private final String name;
        private final String first;
        boolean fails;
        int asked; // (how many archives it was asked about)

        Made(String name, String first) {
            this.name = name;
            this.first = first;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean wanted() {
            return true;
        }

        @Override
        public String madeFrom() {
            return first;
        }

        @Override
        public long bytes() {
            return 1000;
        }

        @Override
        public void changes(Archive archive, GameArchive read, Changes changes) {
            asked++;
            if (archive.kind() != Archive.Kind.MAIN) return;
            changes.change("db/first.bin", original -> {
                if (fails) throw new IOException("no table");
                return (first + " over " + original.read().length).getBytes(StandardCharsets.US_ASCII);
            });
            changes.point("db/first.bin", "db/last.bin"); // (gives way to the change)
            changes.point("db/last.bin", "db/first.bin");
        }
    }

    @Test
    void theFirstModThatChangesAnEntryHasItAndAPointerGivesWay() throws IOException {
        files(List.of(new Made("one", "from one"), new Made("two", "from two"))).make(ALL, QUIET);
        String first = new String(read("sys/filelistu.win32.bin", "sys/white_imgu.win32.bin", "db/first.bin"), StandardCharsets.US_ASCII);
        assertEquals("from one over 31", first);
        // the pointer reads the original's bytes where the game has them
        assertArrayEquals("first entry of the main archive".getBytes(StandardCharsets.US_ASCII),
                read("sys/filelistu.win32.bin", "sys/white_imgu.win32.bin", "db/last.bin"));
    }

    /** Claim 4: nothing is made beside a game or a Build, also one that begins while the archives are still being read. */
    @Test
    void whatBeginsWhileTheArchivesAreReadEndsTheMakingThen() {
        Made one = new Made("one", "from one");
        assertThrows(StoppedException.class, () -> files(List.of(one)).make(ALL, (done, total) -> {
            if (one.asked > 0) throw new StoppedException();
        }));
        assertEquals(1, one.asked, "no archive was read after it");
        assertFalse(Files.exists(app.resolve("changed-data")));
    }

    /** A choice changed during a making ends it like any stop: Play, or the next look, makes it anew, and nothing is said to have failed. */
    @Test
    void choicesThatChangeMeanwhileAreNoFailure() {
        Made one = new Made("one", "from one") {
            private int looks;

            @Override
            public String madeFrom() {
                return "look " + looks++;
            }
        };
        assertThrows(StoppedException.class, () -> files(List.of(one)).make(ALL, QUIET));
        assertFalse(Files.exists(app.resolve("changed-data")));
    }

    @Test
    void aModThatFailsIsNamedAndCanBeLeftOut() throws IOException {
        Made bad = new Made("bad", "x");
        bad.fails = true;
        List<ChangeSource> sources = List.of(bad, new Made("good", "from good"));
        ModFiles.Failed failed = assertThrows(ModFiles.Failed.class, () -> files(sources).make(ALL, QUIET));
        assertEquals("bad", failed.mod());
        assertFalse(Files.exists(app.resolve("changed-data")));
        assertFalse(files(sources).usable(ALL).isPresent());

        files(sources).make(Set.of("bad"), QUIET);
        assertEquals("from good over 31", new String(read("sys/filelistu.win32.bin", "sys/white_imgu.win32.bin", "db/first.bin"),
                StandardCharsets.US_ASCII));
        assertTrue(files(sources).usable(Set.of("bad")).isPresent());
        assertFalse(files(sources).usable(ALL).isPresent(), "with it wanted again the set is made anew");
    }

    @Test
    void tooLittleSpaceMakesNothing() {
        free = 1 << 20;
        ModFiles.Failed failed = assertThrows(ModFiles.Failed.class, () -> files().make(ALL, QUIET));
        assertTrue(failed.getMessage().contains("free space"), failed.getMessage());
        assertFalse(Files.exists(app.resolve("changed-data")));
    }

    @Test
    void aBrokenListOfTheGameIsSaidAndMakesNothing() throws IOException {
        Files.write(game.resolve("white_data/sys/filelistu.win32.bin"), new byte[40]);
        ModFiles.Failed failed = assertThrows(ModFiles.Failed.class, () -> files().make(ALL, QUIET));
        assertTrue(failed.getMessage().contains("Not a list of files"), failed.getMessage());
        assertFalse(Files.exists(app.resolve("changed-data")));
    }

    @Test
    void aZoneListCannotLeadAWriteOutOfTheSetsFolder() throws IOException {
        // a made-up entry whose name looks like a zone list but leads away: it is not taken for one
        Map<String, byte[]> main = new java.util.LinkedHashMap<>();
        main.put("zone/filelist_../../x.win32.bin", new byte[] {1});
        main.put("zone/filelist_z105u/../../x.win32.bin", new byte[] {1});
        MadeUpArchives.Archive archive = MadeUpArchives.archive(main, 2);
        Files.write(game.resolve("white_data/sys/filelistu.win32.bin"), archive.list());
        Files.write(game.resolve("white_data/sys/white_imgu.win32.bin"), archive.data());
        List<Path> before = Folders.walk(temp);
        files().make(ALL, QUIET);
        List<Path> after = new ArrayList<>(Folders.walk(temp));
        after.removeAll(before);
        for (Path made : after) assertTrue(made.startsWith(app), made.toString());
    }

    @Test
    void theComparisonFindsTheSameAndFindsADifference() throws IOException {
        files().make(ALL, QUIET);
        Path other = temp.resolve("other");
        new ModFiles(other, ModFiles.in(game), ModFiles.sources(config, new NoChoices(), new Translations(new ModFolders(List.of()), new NoChoices()), new ModFolders(List.of())), folder -> free).make(ALL, QUIET);
        SetComparison.Report same = SetComparison.of(app.resolve("changed-data"), other.resolve("changed-data"), game);
        assertEquals(List.of(), same.differences());
        assertTrue(same.lines().contains("zone/white_z105u_img.win32.bin: 2 changed by us, 2 by them, 2 the same bytes"), same.lines().toString());

        // another line in one entry, and another set of changed entries
        Path third = temp.resolve("third");
        new ModFiles(third, ModFiles.in(game), List.of(new Made("one", "from one")), folder -> free).make(ALL, QUIET);
        assertFalse(SetComparison.of(app.resolve("changed-data"), third.resolve("changed-data"), game).differences().isEmpty());
        Path fourth = temp.resolve("fourth");
        new ModFiles(fourth, ModFiles.in(game), List.of(new Made("one", "from two")), folder -> free).make(ALL, QUIET);
        assertTrue(SetComparison.of(third.resolve("changed-data"), fourth.resolve("changed-data"), game).differences().stream()
                .anyMatch(d -> d.endsWith("db/first.bin differs")));
    }

    @Test
    void makingAndRemovingTheSetLeaveAnImportedModInItsPlace() throws IOException {
        Path imported = Files.createDirectories(app.resolve("Mods/button_icons")).resolve("button_ps.dds");
        Files.write(imported, new byte[] {1, 2, 3});
        files().make(ALL, QUIET);
        assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(imported));
        files().remove();
        assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(imported));
        config.text = "";
        assertTrue(files().idle(), "an import is no set");
        files().make(ALL, QUIET);
        assertTrue(Files.exists(imported));
    }

    /** A source with a file of its own for the set, named {@code name}. */
    private static final class Listing implements ChangeSource {
        private final String name;

        Listing(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return "Listing";
        }

        @Override
        public boolean wanted() {
            return true;
        }

        @Override
        public String madeFrom() {
            return name;
        }

        @Override
        public long bytes() {
            return 100;
        }

        @Override
        public void changes(Archive archive, GameArchive read, Changes changes) {
            if (archive.kind() == Archive.Kind.MAIN) changes.change("db/first.bin", original -> new byte[] {1});
        }

        @Override
        public Map<String, byte[]> files() {
            return Map.of(name, new byte[] {4, 2});
        }
    }

    @Test
    void aSourcesOwnFileIsPartOfTheSet() throws IOException {
        files(List.of(new Listing("a_list.txt"))).make(ALL, QUIET);
        assertArrayEquals(new byte[] {4, 2}, Files.readAllBytes(app.resolve("changed-data/a_list.txt")));
        Files.delete(app.resolve("changed-data/a_list.txt"));
        assertEquals(ModFiles.State.TO_MAKE, files(List.of(new Listing("a_list.txt"))).state(ALL), "made with it, gone with it");
        files(List.of(new Listing("a_list.txt"))).remove();
        assertFalse(Files.exists(app.resolve("changed-data")));
    }

    @Test
    void aSourcesFileCannotLeadOutOfTheSet() {
        for (String name : new String[] {"../out.txt", "xrc_mods.txt", "made.txt", "a/b.txt", "A.txt"}) {
            ModFiles.Failed failed = assertThrows(ModFiles.Failed.class, () -> files(List.of(new Listing(name))).make(ALL, QUIET), name);
            assertEquals("Listing", failed.mod());
            assertFalse(Files.exists(app.resolve("changed-data")));
            assertFalse(Files.exists(app.resolve("out.txt")));
        }
    }

    @Test
    void progressCountsEveryEntry() throws IOException {
        List<String> said = new ArrayList<>();
        files().make(ALL, (done, total) -> said.add(done + "/" + total));
        // (two entries of each region's zone, and each region's zone list in the main archive is not counted)
        said.removeIf("0/0"::equals); // (the looks while the archives are read, before there is a count)
        assertEquals(List.of("0/4", "1/4", "2/4", "3/4", "4/4"), said);
    }
}
