// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: translation packs added from made-up files, chosen among, removed, and the game's text language that goes with the chosen one.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TranslationsTest {
    @TempDir Path dir;

    private String record = "";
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
    private final Config config = new Config();
    private int stopAfter = Integer.MAX_VALUE;
    private int looks;

    private static final class Config implements OptionsTable.ConfigFile {
        String text = "XRC_AIRSHIP=0\nXRC_LANGUAGE=french\n";
        boolean gameRuns;
        int writes;

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String now) {
            text = now;
            writes++;
        }

        @Override
        public boolean gameRuns() {
            return gameRuns;
        }
    }

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir.resolve("Mods")));
    }

    private Translations translations() {
        return new Translations(folders(), store);
    }

    private Mods mods() {
        return Mods.of(config, folders(), store, change -> "");
    }

    private ModImport imports() {
        return new ModImport(folders(), new ModImport.Device() {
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
        });
    }

    private String add(Map<String, byte[]> files) throws IOException {
        Path picked = MadeUpButtonMod.write(dir.resolve("picked.bin"), MadeUpPack.zip(files));
        try (ModSource source = ModSource.file(Files.newByteChannel(picked))) {
            ModImport.Found found = imports().look(source);
            imports().add(source, found, (done, of) -> {});
            return mods().added(found);
        }
    }

    private String refusal(Map<String, byte[]> files) {
        return assertThrows(ModRefused.class, () -> add(files)).getMessage();
    }

    private List<String> names() throws IOException {
        return translations().packs().stream().map(Translations.Pack::name).collect(Collectors.toList());
    }

    private Translations.Pack pack(String name) throws IOException {
        return translations().packs().stream().filter(p -> p.name().equals(name)).findFirst().get();
    }

    private void play() throws IOException {
        mods().writeLines(config);
    }

    @Test
    void aPackIsToldByItsManifestAndListedWithWhatThatSays() throws IOException {
        add(MadeUpPack.files("My Pack", "German"));
        Translations.Pack pack = pack("My Pack");
        assertEquals("Somebody", pack.author());
        assertEquals("2", pack.version());
        assertEquals("german", pack.base());
        assertEquals("My Pack", translations().chosen().get().name()); // (an import switches it on)
        assertTrue(Files.isRegularFile(pack.dir().resolve("text/resident/system.txt")));
        assertArrayEquals(new byte[] {7, 7, 7}, Files.readAllBytes(pack.dir().resolve("files/scene/other/plain.bin")));
        assertTrue(translations().bytes(pack) > 3);
    }

    @Test
    void aPackInAFolderOfItsArchiveOrPickedAsAFolderIsTaken() throws IOException {
        Map<String, byte[]> nested = new LinkedHashMap<>();
        MadeUpPack.files("Nested", "english").forEach((path, bytes) -> nested.put("A folder/" + path, bytes));
        nested.put("readme.txt", new byte[] {1});
        add(nested);
        assertTrue(Files.isRegularFile(pack("Nested").dir().resolve("translation.txt")));
        assertFalse(Files.exists(pack("Nested").dir().resolve("readme.txt")));

        Path picked = dir.resolve("unpacked");
        for (Map.Entry<String, byte[]> file : MadeUpPack.files("From a folder", "english").entrySet()) {
            Files.createDirectories(picked.resolve(file.getKey()).getParent());
            Files.write(picked.resolve(file.getKey()), file.getValue());
        }
        try (ModSource source = ModSource.folder(picked)) {
            imports().add(source, imports().look(source), (done, of) -> {});
        }
        assertEquals(List.of("From a folder", "Nested"), names());
    }

    @Test
    void aPackForAnotherGameOrWithoutALanguageOrEmptyIsRefusedWithASentence() throws IOException {
        Map<String, byte[]> other = MadeUpPack.files("X", "english");
        other.put("translation.txt", MadeUpPack.utf8("name = X\ngame = FF13-2\nbase = english\n"));
        assertTrue(refusal(other).contains("another game"));
        Map<String, byte[]> noBase = MadeUpPack.files("X", "klingon");
        assertTrue(refusal(noBase).contains("which language"));
        assertTrue(refusal(Map.of("translation.txt", MadeUpPack.utf8(MadeUpPack.manifest("X", "english")))).contains("no text"));
        assertTrue(names().isEmpty());
    }

    @Test
    void severalPacksOneOrNoneOn() throws IOException {
        add(MadeUpPack.files("One", "english"));
        add(MadeUpPack.files("Two", "german"));
        assertEquals(List.of("One", "Two"), names());
        assertEquals("Two", translations().chosen().get().name());
        translations().choose(pack("One").folder());
        assertEquals("One", translations().chosen().get().name());
        translations().choose("");
        assertFalse(translations().chosen().isPresent());
        assertFalse(translations().on());
    }

    @Test
    void namesThatDifferInCaseAloneAreOnePackAndNoNameLeadsOutOfItsFolder() throws IOException {
        add(MadeUpPack.files("Same Name", "english"));
        add(MadeUpPack.files("SAME NAME", "german"));
        assertEquals(List.of("SAME NAME"), names());
        add(MadeUpPack.files("../../..", "english"));
        add(MadeUpPack.files("日本語 パック", "japanese"));
        add(MadeUpPack.files("中文", "tchinese"));
        add(MadeUpPack.files("pack.new", "english"));
        assertEquals(5, translations().packs().size());
        for (Translations.Pack p : translations().packs()) {
            assertTrue(p.folder().matches("translations/[a-z0-9_-]+"), p.folder());
            assertEquals(dir.resolve("Mods").resolve("translations"), p.dir().getParent());
        }
    }

    @Test
    void aLineTheGameCannotShowIsNamedAndTheRestIsTaken() throws IOException {
        Map<String, byte[]> files = MadeUpPack.files("Odd", "english");
        files.put("text/resident/system.txt", MadeUpPack.utf8("$made_1\tfine\n$made_2\tsmile 😀\nno tab here\n$made_3\t{F9\n"));
        String said = add(files);
        assertTrue(said.contains("3 lines"), said);
        List<String> problems = translations().problems(pack("Odd"));
        assertEquals(3, problems.size());
        assertTrue(problems.get(0).contains("resident/system") && problems.get(0).contains("line 2") && problems.get(0).contains("$made_2")
                && problems.get(0).contains("😀"), problems.get(0));
        assertTrue(problems.get(1).contains("line 3"), problems.get(1));
    }

    @Test
    void anImportCutOffAtAnyMomentLeavesNoPackAndKeepsTheOneThatWasThere() throws IOException {
        add(MadeUpPack.files("Kept", "english"));
        for (int moment = 0; moment < 12; moment++) {
            looks = 0;
            stopAfter = moment;
            try {
                add(MadeUpPack.files("Cut", "english"));
            } catch (ModImport.Stopped e) {
                assertEquals(List.of("Kept"), names(), "cut at " + moment);
                looks = 0;
                try {
                    add(MadeUpPack.files("Kept", "german"));
                } catch (ModImport.Stopped again) {
                    assertEquals("english", pack("Kept").base(), "cut at " + moment);
                }
            }
            stopAfter = Integer.MAX_VALUE;
            translations().packs().stream().map(Translations.Pack::folder).collect(Collectors.toList()).forEach(folder -> {
                try {
                    if (!folder.endsWith("kept")) imports().remove(folder);
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            });
            add(MadeUpPack.files("Kept", "english"));
        }
    }

    @Test
    void whatAKilledImportLeftIsNoPackAndGoesWithTheNext() throws IOException {
        add(MadeUpPack.files("Kept", "english"));
        Path packs = dir.resolve("Mods/translations");
        Files.createDirectories(packs.resolve("half.new"));
        Files.write(packs.resolve("half.new/translation.txt"), MadeUpPack.utf8(MadeUpPack.manifest("Half", "english")));
        Files.move(packs.resolve("kept"), packs.resolve("kept.old")); // (killed between the two renames)
        assertTrue(names().isEmpty());
        add(MadeUpPack.files("Other", "english"));
        assertEquals(List.of("Kept", "Other"), names());
        try (Stream<Path> left = Files.list(packs)) {
            assertEquals(2, left.count());
        }
    }

    @Test
    void anArchiveWritesNothingOutsideThePack() throws IOException {
        for (String way : new String[] {"text/../../out.txt", "files/..\\out.bin", "/abs.txt", "files/c:/x"}) {
            Map<String, byte[]> files = MadeUpPack.files("Bad", "english");
            files.put(way, new byte[] {1});
            assertThrows(ModRefused.class, () -> add(files), way);
        }
        assertFalse(Files.exists(dir.resolve("Mods/translations/bad")));
        assertFalse(Files.exists(dir.resolve("Mods/out.txt")));
    }

    // ---- the game's text language

    @Test
    void aPackSwitchesTheTextToItsBaseLanguageAndOffPutsThePlayersChoiceBack() throws IOException {
        for (String before : new String[] {"XRC_AIRSHIP=0\nXRC_LANGUAGE=french\nA=1\n", "XRC_AIRSHIP=0\n", "XRC_LANGUAGE=\n", ""}) {
            config.text = before;
            add(MadeUpPack.files("On", "german"));
            play();
            assertTrue(config.text.contains("XRC_LANGUAGE=german"), config.text);
            add(MadeUpPack.files("Next", "italian")); // (another pack chosen)
            play();
            assertTrue(config.text.contains("XRC_LANGUAGE=italian"), config.text);
            translations().choose("");
            play();
            assertEquals(before, config.text, "switched off");
            translations().choose(pack("On").folder());
            play();
            imports().remove(pack("On").folder());
            play();
            assertEquals(before, config.text, "removed");
            imports().remove(pack("Next").folder());
        }
    }

    @Test
    void playingWithoutThePackPlaysInThePlayersLanguageAndTheNextPlayWithItAgain() throws IOException {
        add(MadeUpPack.files("On", "german"));
        play();
        mods().writeLines(config, java.util.Optional.empty(), java.util.Set.of("Translation packs"));
        assertEquals("XRC_AIRSHIP=0\nXRC_LANGUAGE=french\n", config.text);
        play();
        assertTrue(config.text.contains("XRC_LANGUAGE=german"));
    }

    @Test
    void aPackWhoseStorageIsGoneLeavesThePlayersChoice() throws IOException {
        add(MadeUpPack.files("On", "german"));
        play();
        Mods.of(config, new ModFolders(List.of(dir.resolve("another"))), store, change -> "").writeLines(config);
        assertEquals("XRC_AIRSHIP=0\nXRC_LANGUAGE=french\n", config.text);
        play(); // (and back again, with the choice still made)
        assertTrue(config.text.contains("XRC_LANGUAGE=german"));
    }

    /** The choice is kept in the same file and the same write as the language, so there is no moment with one and not the other. */
    @Test
    void cutOffBetweenTheChoiceAndTheFileNothingIsLost() throws IOException {
        add(MadeUpPack.files("On", "german"));
        // (chosen, and cut off before the file was written: the Player still changes the text)
        config.text = "XRC_LANGUAGE=italian\n";
        play();
        translations().choose("");
        // (switched off, cut off before the file: the next look heals it)
        assertTrue(OptionsTable.textSetByTranslation(config));
        assertTrue(translations().heal(config));
        assertEquals("XRC_LANGUAGE=italian\n", config.text);
        assertFalse(OptionsTable.textSetByTranslation(config));
        int writes = config.writes;
        play();
        translations().heal(config);
        assertEquals(writes, config.writes); // (nothing to write)
    }

    @Test
    void whileAPackIsOnTheTextOptionSaysWhyAndIsNotWritten() throws IOException {
        OptionsTable table = new OptionsTable(1920, 1080, false);
        Option.Value italian = OptionsTable.TEXT_LANGUAGE.values().get(4);
        add(MadeUpPack.files("On", "german"));
        play();
        assertEquals(OptionsTable.SET_BY_TRANSLATION, OptionsTable.locked(OptionsTable.TEXT_LANGUAGE, config));
        String before = config.text;
        table.choose(config, OptionsTable.TEXT_LANGUAGE, italian);
        assertEquals(before, config.text);
        translations().choose("");
        play();
        assertEquals(null, OptionsTable.locked(OptionsTable.TEXT_LANGUAGE, config));
        table.choose(config, OptionsTable.TEXT_LANGUAGE, italian);
        assertTrue(config.text.contains("XRC_LANGUAGE=italian"));
    }

    @Test
    void whileAGameRunsNothingIsHealed() throws IOException {
        add(MadeUpPack.files("On", "german"));
        play();
        translations().choose("");
        config.gameRuns = true;
        String text = config.text;
        assertFalse(translations().heal(config));
        assertEquals(text, config.text);
    }

    /** Ticket 62: a pack on a card that is out is said on the page, and doesn't look as if it had never been added. */
    @Test
    void aPackOnAStorageThatCantBeReachedIsSaidToBeThere() throws IOException {
        Path game = dir.resolve("card/Mods"), other = dir.resolve("phone/Mods");
        ModImport.Found found = new ModImport.Found("made", "translations/made", 1, null, null, 0, "", false, game.resolve("translations/made"), null);
        Files.createDirectories(game.resolve("translations/made"));
        Files.write(game.resolve("translations/made/translation.txt"), MadeUpPack.utf8(MadeUpPack.manifest("Made", "french")));
        Translations in = new Translations(new ModFolders(List.of(game, other)), store);
        Mods.of(config, new ModFolders(List.of(game, other)), store, change -> "").added(found);
        assertTrue(in.chosen().isPresent());
        assertEquals(java.util.Optional.empty(), in.away());

        Translations without = new Translations(new ModFolders(List.of(other)), store);
        assertEquals(java.util.Optional.of("the SD card"), without.away());
        without.choose("");
        assertEquals(java.util.Optional.empty(), without.away());
    }
}
