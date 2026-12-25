// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the changed set with a translation pack, on a made-up game with made-up lines, read back as the Runtime reads it.
package io.whiterecomp.android.core.mods;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.Translations;
import io.whiterecomp.android.core.archive.GameArchive;
import io.whiterecomp.android.core.archive.Ztr;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TranslationSetTest {
    private static final Set<String> ALL = Collections.emptySet();
    private static final ModFiles.Progress QUIET = (done, total) -> {};
    private static final String RESIDENT = "txtres/resident/system/txtres_us.ztr";
    private static final String SUBTITLE = "txtres/event/ev_made/txtres_us.ztr";
    private static final String UNTOUCHED = "txtres/resident/other/txtres_us.ztr";
    private static final String WHOLE = "scene/whole.bin";
    private static final String BROKEN = "txtres/event/ev_broken/txtres_us.ztr";

    @TempDir Path temp;
    private Path game, app;
    private String record = "";
    private String cfg = "";

    private final Mods.Store store = new Mods.Store() {
        @Override
        public String read() {
            return record;
        }

        @Override
        public void write(String text) {
            record = text;
        }
    };
    private final OptionsTable.ConfigFile config = new OptionsTable.ConfigFile() {
        @Override
        public String read() {
            return cfg;
        }

        @Override
        public void write(String text) {
            cfg = text;
        }

        @Override
        public boolean gameRuns() {
            return false;
        }
    };

    private static byte[] text(String... idsAndLines) throws IOException {
        List<String> ids = new ArrayList<>();
        List<byte[]> lines = new ArrayList<>();
        for (int i = 0; i < idsAndLines.length; i += 2) {
            ids.add(idsAndLines[i]);
            lines.add(Ztr.line(idsAndLines[i + 1]));
        }
        return new Ztr(ids, lines).encode();
    }

    /** MadeUpArchives' game, with text and a plain file in the main archive and in the Ark's zone. */
    @BeforeEach
    void aGame() throws IOException {
        game = MadeUpArchives.game(temp.resolve("card"), "u", "c");
        app = temp.resolve("app");
        for (String r : new String[] {"u", "c"}) {
            Map<String, byte[]> zone = new LinkedHashMap<>();
            zone.put(MadeUpArchives.TEXT, MadeUpArchives.arkText());
            zone.put(SUBTITLE, text("$s1", "Before one", "$s2", "Before two {00 01}"));
            zone.put(BROKEN, new byte[] {1, 2, 3, 4});
            zone.put(MadeUpArchives.TILE, MadeUpArchives.tile(512));
            MadeUpArchives.Archive z = MadeUpArchives.archive(zone, 2);
            Files.write(game.resolve("white_data/zone/white_z105" + r + "_img.win32.bin"), z.data());
            Map<String, byte[]> main = new LinkedHashMap<>();
            main.put(RESIDENT, text("$r1", "Before r1", "$r2", "Before r2", "$r3", "Before r3"));
            main.put(UNTOUCHED, text("$u1", "Untouched"));
            main.put("zone/filelist_z105" + r + ".win32.bin", z.list());
            main.put(WHOLE, new byte[] {5, 5, 5});
            MadeUpArchives.Archive m = MadeUpArchives.archive(main, 2);
            Files.write(game.resolve("white_data/sys/filelist" + r + ".win32.bin"), m.list());
            Files.write(game.resolve("white_data/sys/white_img" + r + ".win32.bin"), m.data());
        }
    }

    private Path pack(String folder, String base, String... pathsAndContents) throws IOException {
        Path dir = temp.resolve("Mods/translations/" + folder);
        Files.createDirectories(dir);
        Files.write(dir.resolve("translation.txt"), ("name = " + folder + "\nbase = " + base + "\n").getBytes(StandardCharsets.UTF_8));
        for (int i = 0; i < pathsAndContents.length; i += 2) {
            Path file = dir.resolve(pathsAndContents[i]);
            Files.createDirectories(file.getParent());
            Files.write(file, pathsAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
        }
        return dir;
    }

    private Translations translations() {
        return new Translations(new ModFolders(List.of(temp.resolve("Mods"))), store);
    }

    private ModFiles files() {
        return new ModFiles(app, ModFiles.in(game), ModFiles.sources(config, new NoRecord(), translations(), new ModFolders(List.of())), folder -> 1L << 30);
    }

    private ModFiles made() throws IOException {
        ModFiles files = files();
        files.make(ALL, QUIET);
        return files;
    }

    /** An entry as the Runtime reads it with the set. */
    private byte[] main(String r, String path) throws IOException {
        Path set = app.resolve("changed-data");
        Path sys = game.resolve("white_data/sys");
        Path list = set.resolve("sys/filelist" + r + ".win32.bin"), extension = set.resolve("sys/white_img" + r + ".win32.bin.xrcext");
        if (!Files.exists(extension)) {
            try (GameArchive archive = GameArchive.open(Files.readAllBytes(sys.resolve("filelist" + r + ".win32.bin")), sys.resolve("white_img" + r + ".win32.bin"))) {
                return entry(archive, path);
            }
        }
        try (GameArchive archive = GameArchive.open(Files.readAllBytes(list), sys.resolve("white_img" + r + ".win32.bin"), extension)) {
            return entry(archive, path);
        }
    }

    private static byte[] entry(GameArchive archive, String path) throws IOException {
        return archive.read(archive.entries().stream().filter(e -> e.path().equals(path)).findFirst().orElseThrow());
    }

    private byte[] zone(String r, String path) throws IOException {
        Path data = game.resolve("white_data/zone/white_z105" + r + "_img.win32.bin");
        Path extension = app.resolve("changed-data/zone/white_z105" + r + "_img.win32.bin.xrcext");
        byte[] list = main(r, "zone/filelist_z105" + r + ".win32.bin");
        try (GameArchive archive = Files.exists(extension) ? GameArchive.open(list, data, extension) : GameArchive.open(list, data)) {
            return entry(archive, path);
        }
    }

    private static List<String> lines(byte[] ztr) throws IOException {
        List<String> lines = new ArrayList<>();
        for (byte[] line : Ztr.decode(ztr).lines()) lines.add(new String(line, StandardCharsets.ISO_8859_1));
        return lines;
    }

    private static String bytes(String text) {
        return new String(Ztr.line(text), StandardCharsets.ISO_8859_1);
    }

    @Test
    void textSubtitlesAndWholeFilesOfThePackAreInTheSetAndTheRestIsTheGames() throws IOException {
        pack("p", "english",
                "text/resident/system.txt", "$r1\tAprès é ? 日本 {F9 41}x{F9 40}\n$r3\t\n$unknown\tnothing\n",
                "text/event/ev_made.txt", "$s2\tAfter two{00 01}\n",
                "files/" + WHOLE, "new whole",
                "files/" + "nowhere/at/all.bin", "ignored");
        translations().choose("translations/p");
        made();
        for (String r : new String[] {"u", "c"}) {
            assertEquals(List.of(bytes("Après é ? 日本 {F9 41}x{F9 40}"), "Before r2", ""), lines(main(r, RESIDENT)));
            assertEquals(List.of("Before one", bytes("After two{00 01}")), lines(zone(r, SUBTITLE)));
            assertArrayEquals("new whole".getBytes(StandardCharsets.UTF_8), main(r, WHOLE));
            assertEquals(List.of("Untouched"), lines(main(r, UNTOUCHED)));
            assertArrayEquals(new byte[] {1, 2, 3, 4}, zone(r, BROKEN));
        }
    }

    @Test
    void aPackOfAnotherBaseLanguageChangesThatLanguagesFilesAlone() throws IOException {
        pack("p", "german", "text/resident/system.txt", "$r1\tnein\n");
        translations().choose("translations/p");
        made(); // (the made-up game has no German files)
        assertFalse(Files.exists(app.resolve("changed-data/xrc_mods.txt")));
    }

    @Test
    void aPackWithOnlyMissingLinesChangesNothing() throws IOException {
        pack("p", "english", "text/resident/system.txt", "$missing\tx\n", "text/resident/none.txt", "$r1\tx\n",
                "text/event/ev_broken.txt", "$a\tx\n");
        translations().choose("translations/p");
        ModFiles files = made();
        assertFalse(Files.exists(app.resolve("changed-data/xrc_mods.txt")));
        assertEquals(ModFiles.State.CURRENT, files.state(ALL));
    }

    @Test
    void thePacksOwnFileInTheArksZoneWinsAndOtherwiseTheArksDoes() throws IOException {
        cfg = "XRC_AIRSHIP=1\n";
        pack("p", "english", "text/zone/z105.txt", "$other\tTheirs\n");
        translations().choose("translations/p");
        made();
        Ztr with = Ztr.decode(zone("u", MadeUpArchives.TEXT));
        assertArrayEquals(Ztr.line("Theirs"), with.lines().get(2));
        assertArrayEquals(new byte[] {0, 1}, with.lines().get(0)); // (the game's empty line: the pack's file, not the Ark's)
        assertFalse(Arrays.equals(MadeUpArchives.tile(512), zone("u", MadeUpArchives.TILE))); // (the Ark's tile all the same)

        pack("p", "english", "text/zone/z105.txt", "$missing\tx\n");
        made();
        assertArrayEquals(new byte[] {'W', 'A', 'R', 'P', 0, 1}, Ztr.decode(zone("u", MadeUpArchives.TEXT)).lines().get(0));

        pack("p", "english", "files/" + MadeUpArchives.TILE, "their tile");
        made();
        assertArrayEquals("their tile".getBytes(StandardCharsets.UTF_8), zone("u", MadeUpArchives.TILE));
    }

    @Test
    void theSetIsMadeAgainWhenThePackChangedAndOnlyThen() throws IOException {
        Path dir = pack("p", "english", "text/resident/system.txt", "$r1\tone\n");
        pack("q", "english", "text/resident/system.txt", "$r1\ttwo\n");
        translations().choose("translations/p");
        ModFiles files = made();
        assertEquals(ModFiles.State.CURRENT, files.state(ALL));
        assertEquals(ModFiles.State.CURRENT, files().state(ALL));
        Path other = temp.resolve("Mods/translations/q/text/resident/system.txt");
        Files.write(other, "$r1\tthree, not the chosen one\n".getBytes(StandardCharsets.UTF_8));
        assertEquals(ModFiles.State.CURRENT, files().state(ALL));
        Files.setLastModifiedTime(dir.resolve("text/resident/system.txt"), FileTime.fromMillis(1000));
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        made();
        Files.write(dir.resolve("text/resident/new.txt"), new byte[0]);
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        made();
        translations().choose("translations/q");
        assertEquals(ModFiles.State.TO_MAKE, files().state(ALL));
        made();
        translations().choose("");
        assertEquals(ModFiles.State.TO_REMOVE, files().state(ALL));
        made();
        assertEquals(ModFiles.State.NOTHING, files().state(ALL));
    }

    /** The Randomizer is chosen nowhere here. */
    private static final class NoRecord implements io.whiterecomp.android.core.Mods.Store {
        @Override
        public String read() {
            return "";
        }

        @Override
        public void write(String text) {}
    }
}
