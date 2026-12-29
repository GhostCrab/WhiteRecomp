// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the game's files moved between two folders, on real files in a temporary folder: whole, cut short anywhere, taken
// back, and with one of the two places gone. "Cut short" is the App's process ending: the next run knows only the files and
// the record.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GameMoveTest {
    /** The App's process ended. */
    private static final class Killed extends RuntimeException {}

    /** The device round the files. The record and the chosen folder outlive a killed run, as they do on the device. */
    private final class Device implements GameMove.Device {
        String record = "";
        Path chosen;
        boolean oneVolume;
        long free = Long.MAX_VALUE;
        long room = -1; // (when set, what fits into the new folder: free is what its files leave of that)
        boolean flushed;
        int gameRunsFor; // (how many more looks find the game running)
        boolean gameStartsOnceSwitched;
        boolean gameWasRunning;
        int stopAfter = -1; // (steps until the Player's Stop, or Android's)
        int killAfter = -1; // (steps until the process ends)
        int steps;

        private void step() {
            steps++;
            if (killAfter >= 0 && steps > killAfter) throw new Killed();
        }

        @Override
        public String record() {
            return record;
        }

        @Override
        public void record(String text) {
            step();
            record = text;
        }

        @Override
        public void choose(String folder) {
            step();
            if (!folder.equals(from.toString())) assertTrue(flushed, "switched to copies that a power cut could still lose");
            flushed = false;
            chosen = Path.of(folder);
            if (gameStartsOnceSwitched) gameRunsFor = Integer.MAX_VALUE;
        }

        @Override
        public String chosen() {
            return chosen.toString();
        }

        @Override
        public boolean rename(Path from, Path to) throws IOException {
            step();
            if (!oneVolume) return false;
            Files.move(from, to);
            step();
            return true;
        }

        @Override
        public long freeBytes(Path folder) {
            if (room < 0) return free;
            try (Stream<Path> all = Files.exists(folder) ? Files.walk(folder) : Stream.empty()) {
                return room - all.filter(Files::isRegularFile).mapToLong(p -> p.toFile().length()).sum();
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }

        @Override
        public void flush() {
            step();
            flushed = true;
        }

        @Override
        public boolean gameRuns() {
            gameWasRunning = gameRunsFor > 0;
            return gameRunsFor-- > 0;
        }

        @Override
        public void pause() {
            step();
        }

        @Override
        public boolean stopped() {
            step();
            return stopAfter >= 0 && steps > stopAfter;
        }
    }

    @TempDir
    Path temp;
    private Path from;
    private Path to;
    private final Device device = new Device();
    private Map<String, String> game;

    @BeforeEach
    void theGameIsInOnePlace() throws IOException {
        from = temp.resolve("app/FINAL FANTASY XIII");
        to = temp.resolve("card/FINAL FANTASY XIII");
        device.chosen = from;
        write(from, "white_data/prog/win/bin/ffxiiiimg.exe", "the program");
        write(from, "white_data/sys/white_imgu.win32.bin", "a big file");
        write(from, "white_data/movie/z000.win32.wmp", "a movie");
        write(from, "white_data/movie/empty.txt", "");
        write(from, "steam_appid.txt", "292120");
        Files.createDirectories(temp.resolve("card"));
        game = filesIn(from);
    }

    // ---- the smaller cutscenes, their record and their index

    private static final SmallerCutscenes.Cutscene CUTSCENE = SmallerCutscenes.of(Cutscenes.ALL.get(0)).get(0);

    private void aSmallerCutscene() throws IOException {
        write(from, "white_data/movie/z000_us.win32.wmp", "x".repeat(4096));
        CutsceneIndex.put(from, CUTSCENE.file());
        Path made = Files.write(CUTSCENE.made(from, SmallerLevel.GOOD), MadeUpMp4.of(CUTSCENE.scene()));
        SmallerCutscenes.put(from, CUTSCENE, made, SmallerCutscenes.check(CUTSCENE, made, "good", n -> {}));
    }

    /** Where the game is by now it is whole, by its content too, and what is known of it is known. */
    private void isWholeWhereTheGameIs(String when) throws IOException {
        Path game = device.chosen;
        Cutscenes there = Cutscenes.look(game);
        assertEquals(Cutscenes.State.SMALLER, there.there().get(CUTSCENE.file()), when);
        assertTrue(there.smaller().has(CUTSCENE, SmallerLevel.GOOD), when);
        assertFalse(there.smaller().damaged(CUTSCENE, n -> {}), when);
        assertEquals(CutsceneIndex.text(CUTSCENE.file()), Files.readString(CutsceneIndex.path(CUTSCENE.file().in(game))), when);
    }

    /** Moved by a rename and by copies, ended at every step; and gone on with, or taken back. */
    @Test
    void theSmallerCutscenesGoAlongAndStayWholeWhenItIsCancelled() throws IOException {
        for (boolean oneVolume : new boolean[] {true, false}) {
            for (boolean cancelled : new boolean[] {true, false}) {
                int ends = 0;
                for (int at = 0; ; at++, ends++) {
                    String when = (oneVolume ? "a rename" : "copies") + (cancelled ? ", taken back" : "") + ", ended at " + at;
                    io.whiterecomp.android.core.files.Folders.delete(from);
                    io.whiterecomp.android.core.files.Folders.delete(to);
                    device.record = "";
                    device.steps = 0;
                    device.killAfter = -1;
                    device.oneVolume = oneVolume;
                    theGameIsInOnePlace();
                    aSmallerCutscene();
                    GameMove.begin(device, from.toString(), to.toString());
                    device.steps = 0;
                    device.killAfter = at;
                    boolean killed = false;
                    try {
                        GameMove.run(device, (done, total) -> {});
                    } catch (Killed e) {
                        killed = true;
                    }
                    device.killAfter = -1;
                    boolean renamedAndNotNoted = oneVolume && !Files.exists(from) && device.chosen.equals(from); // (no game starts then)
                    if (!renamedAndNotNoted) isWholeWhereTheGameIs(when);
                    device.flushed |= oneVolume; // (a rename has no copy that could be lost)
                    if (cancelled) GameMove.cancel(device);
                    else GameMove.run(device, (done, total) -> {});
                    isWholeWhereTheGameIs(when + ", and then");
                    assertEquals(java.util.Optional.empty(), GameMove.unfinished(device), when);
                    if (!cancelled) assertEquals(to, device.chosen, when);
                    if (!killed) break;
                }
                assertTrue(ends >= 5, "ended only " + ends + " times");
            }
        }
    }

    private static void write(Path folder, String path, String text) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> filesIn(Path folder) throws IOException {
        Map<String, String> files = new TreeMap<>();
        if (!Files.exists(folder)) return files;
        try (Stream<Path> all = Files.walk(folder)) {
            for (Path p : (Iterable<Path>) all.filter(Files::isRegularFile)::iterator) {
                files.put(folder.relativize(p).toString().replace('\\', '/'), Files.readString(p));
            }
        }
        return files;
    }

    private void begin() throws IOException {
        GameMove.begin(device, from.toString(), to.toString());
    }

    private GameMove.Outcome run() throws IOException {
        return GameMove.run(device, (done, total) -> {});
    }

    private void assertMoved() throws IOException {
        assertEquals(game, filesIn(to));
        assertEquals(to, device.chosen);
        assertFalse(Files.exists(from), "the old folder is still there");
        assertEquals("", device.record);
    }

    /** What the Player has at any moment: the place the game starts from holds every file. */
    private void assertTheGameIsWhole(String when) throws IOException {
        assertEquals(game, filesIn(device.chosen), when);
    }

    @Test
    void toAnotherVolumeItCopiesThenSwitchesThenDeletes() throws IOException {
        begin();
        assertTheGameIsWhole("before");
        assertEquals(GameMove.Outcome.MOVED, run());
        assertMoved();
    }

    @Test
    void onOneVolumeItRenames() throws IOException {
        device.oneVolume = true;
        device.free = 0;
        Files.createDirectories(to); // (setup makes the empty folder)
        begin();
        assertEquals(GameMove.Outcome.MOVED, run());
        assertMoved();
    }

    @Test
    void cutShortAnywhereItLosesNothingAndGoesOn() throws IOException {
        cutShortEverywhere(false);
    }

    @Test
    void aRenameCutShortAnywhereLosesNothing() throws IOException {
        cutShortEverywhere(true);
    }

    private void cutShortEverywhere(boolean oneVolume) throws IOException {
        int cuts = 0;
        for (int at = 0; ; at++) {
            theGameIsInOnePlace();
            device.oneVolume = oneVolume;
            begin();
            device.room = game.values().stream().mapToLong(String::length).sum() + StorageChoice.MARGIN_BYTES; // (not a byte more than it takes)
            device.steps = 0;
            device.killAfter = at;
            boolean killed = false;
            try {
                run();
            } catch (Killed e) {
                killed = true;
            }
            device.killAfter = -1;
            // (a renamed folder is under one name or the other, and only the next run can say so)
            if (killed) assertTrue(filesIn(from).equals(game) || filesIn(to).equals(game), "no whole copy after a cut at step " + at);
            if (killed && !oneVolume) assertTheGameIsWhole("cut at step " + at);
            if (killed) run();
            assertMoved();
            if (!killed) break;
            cuts++;
            try (Stream<Path> all = Files.walk(to)) {
                for (Path p : (Iterable<Path>) all.sorted(java.util.Comparator.reverseOrder())::iterator) Files.delete(p);
            }
            device.chosen = from;
        }
        assertTrue(cuts > (oneVolume ? 3 : 10), "only " + cuts + " cuts tried");
    }

    @Test
    void stoppedItKeepsTheGameWhereItWasAndGoesOnLater() throws IOException {
        begin();
        device.stopAfter = 7;
        assertEquals(GameMove.Outcome.STOPPED, run());
        assertEquals(from, device.chosen);
        assertTheGameIsWhole("stopped");
        device.stopAfter = -1;
        assertEquals(GameMove.Outcome.MOVED, run());
        assertMoved();
    }

    @Test
    void takenBackItDeletesOnlyItsOwnCopies() throws IOException {
        begin();
        device.stopAfter = 7;
        run();
        assertFalse(filesIn(to).isEmpty(), "nothing was copied yet");
        write(to, "the player's own.txt", "mine");
        GameMove.cancel(device);
        assertEquals(Map.of("the player's own.txt", "mine"), filesIn(to));
        assertTheGameIsWhole("taken back");
        assertEquals("", device.record);
        assertEquals(GameMove.Outcome.NOTHING_TO_DO, run());
    }

    @Test
    void aGameThatRunsKeepsItsFilesUntilItEnds() throws IOException {
        begin();
        device.gameStartsOnceSwitched = true;
        device.stopAfter = 60;
        assertEquals(GameMove.Outcome.STOPPED, run());
        assertEquals(game, filesIn(from));
        assertTrue(GameMove.unfinished(device).orElseThrow().switched(device.chosen()));
        device.gameRunsFor = 5;
        device.stopAfter = -1;
        assertEquals(GameMove.Outcome.MOVED, run());
        assertFalse(device.gameWasRunning);
        assertMoved();
    }

    @Test
    void aRunningGameIsNeverRenamedAway() throws IOException {
        device.oneVolume = true;
        begin();
        device.gameRunsFor = Integer.MAX_VALUE;
        device.stopAfter = 20;
        assertEquals(GameMove.Outcome.STOPPED, run());
        assertEquals(game, filesIn(from));
    }

    @Test
    void theGamesProgramComesLastAndGoesFirst() throws IOException {
        // (Home takes a folder with the program for the whole game, so a part of one never has it)
        String program = "white_data/prog/win/bin/ffxiiiimg.exe";
        for (int at = 0; at < 60; at++) {
            theGameIsInOnePlace();
            device.record = "";
            deleteAll(to);
            device.chosen = from;
            begin();
            device.steps = 0;
            device.killAfter = at;
            try {
                run();
            } catch (Killed e) {
                // (looked at as it was left)
            }
            device.killAfter = -1;
            for (Path place : new Path[] {from, to}) {
                Map<String, String> files = filesIn(place);
                if (files.containsKey(program)) assertEquals(game, files, "a part with the program after a cut at step " + at + " in " + place);
            }
        }
    }

    private static void deleteAll(Path folder) throws IOException {
        if (!Files.exists(folder)) return;
        try (Stream<Path> all = Files.walk(folder)) {
            for (Path p : (Iterable<Path>) all.sorted(java.util.Comparator.reverseOrder())::iterator) Files.delete(p);
        }
    }

    @Test
    void aWayBackCutShortAnywhereIsStillTheWayBack() throws IOException {
        int wentOn = 0;
        for (int at = 0; ; at++) {
            deleteAll(to);
            device.record = "";
            begin();
            device.stopAfter = device.steps + 9;
            run();
            assertFalse(filesIn(to).isEmpty(), "nothing was copied yet");
            device.stopAfter = -1;
            device.steps = 0;
            device.killAfter = at;
            boolean killed = false;
            try {
                GameMove.cancel(device);
            } catch (Killed e) {
                killed = true;
            }
            device.killAfter = -1;
            assertTheGameIsWhole("a way back cut at step " + at);
            if (killed && at > 0) {
                assertEquals(GameMove.Outcome.TAKEN_BACK, run());
                wentOn++;
            }
            if (at > 0) assertTrue(filesIn(to).isEmpty(), "copies are left after a cut at step " + at);
            assertEquals(from, device.chosen);
            if (!killed) break;
        }
        assertTrue(wentOn > 0, "no way back was cut short after it had begun");
    }

    @Test
    void withTheNewPlaceDeadAfterTheSwitchTheOldOneCanBeUsedAgain() throws IOException {
        begin();
        device.gameStartsOnceSwitched = true; // (the old files still wait for the game to end)
        device.stopAfter = 60;
        assertEquals(GameMove.Outcome.STOPPED, run());
        assertEquals(to, device.chosen);
        Files.move(to, temp.resolve("a dead card"));
        device.gameRunsFor = 0;
        device.stopAfter = -1;
        assertThrows(IOException.class, this::run);
        GameMove.cancel(device);
        assertEquals(from, device.chosen);
        assertTheGameIsWhole("back in the old place");
        assertEquals("", device.record);
    }

    @Test
    void withTheOldFilesPartlyDeletedTheNewPlaceStays() throws IOException {
        begin();
        device.gameStartsOnceSwitched = true;
        device.stopAfter = 60;
        run();
        Files.delete(from.resolve("white_data/prog/win/bin/ffxiiiimg.exe"));
        device.gameRunsFor = 0;
        GameMove.cancel(device);
        assertEquals(to, device.chosen);
        assertTheGameIsWhole("the new place");
        assertEquals("", device.record);
    }

    // ---- places that went away

    @Test
    void withTheOldPlaceGoneAmidTheCopyItNeverSwitchesToAPart() throws IOException {
        begin();
        device.stopAfter = 7;
        run();
        assertFalse(filesIn(to).isEmpty(), "nothing was copied yet");
        device.stopAfter = -1;
        Path out = temp.resolve("card that is out");
        Files.move(from, out);
        assertThrows(IOException.class, this::run);
        assertEquals(from, device.chosen);
        Files.move(out, from);
        assertEquals(GameMove.Outcome.MOVED, run());
        assertMoved();
    }

    @Test
    void withTheNewPlaceGoneItKeepsTheOldFiles() throws IOException {
        begin();
        device.gameStartsOnceSwitched = true; // (the old files then wait for the game to end)
        device.stopAfter = 200;
        assertEquals(GameMove.Outcome.STOPPED, run());
        assertEquals(to, device.chosen);
        Path out = temp.resolve("card that is out");
        Files.move(to, out);
        device.gameRunsFor = 0;
        device.gameStartsOnceSwitched = false;
        device.stopAfter = -1;
        assertThrows(IOException.class, this::run);
        assertEquals(game, filesIn(from));
        Files.move(out, to);
        assertEquals(GameMove.Outcome.MOVED, run());
        assertMoved();
    }

    @Test
    void takenBackWithTheOldPlaceGoneItDeletesNothing() throws IOException {
        begin();
        device.stopAfter = 7;
        run();
        Map<String, String> part = filesIn(to);
        assertFalse(part.isEmpty(), "nothing was copied yet");
        Files.move(from, temp.resolve("card that is out"));
        GameMove.cancel(device);
        assertEquals(part, filesIn(to));
        assertEquals("", device.record);
    }

    // ---- what it refuses

    @Test
    void aFolderWithFilesInItIsRefused() throws IOException {
        write(to, "something.txt", "of the Player's");
        IOException e = assertThrows(IOException.class, this::begin);
        assertEquals("There are other files in " + to + ". Choose another folder.", e.getMessage());
        assertEquals("", device.record);
    }

    @Test
    void aFolderInsideTheGamesOwnIsRefused() {
        assertThrows(IOException.class, () -> GameMove.begin(device, from.toString(), from.resolve("deeper").toString()));
        assertThrows(IOException.class, () -> GameMove.begin(device, from.toString(), from.toString()));
    }

    @Test
    void withTooLittleRoomItSaysHowMuchItNeeds() throws IOException {
        begin();
        device.free = 100_000_000L;
        IOException e = assertThrows(IOException.class, this::run);
        assertEquals("Not enough room there: 0.3 GB needed, 0.1 GB free.", e.getMessage());
        assertTheGameIsWhole("no room");
    }

    @Test
    void theProgressReachesTheWhole() throws IOException {
        begin();
        long[] last = new long[2];
        GameMove.run(device, (done, total) -> {
            assertTrue(done >= last[0], "it went back");
            last[0] = done;
            last[1] = total;
        });
        long bytes = game.values().stream().mapToLong(String::length).sum();
        assertEquals(bytes, last[0]);
        assertEquals(bytes, last[1]);
    }

    @Test
    void aFolderSaysHowMuchThereIsToMove() throws IOException {
        assertEquals(game.values().stream().mapToLong(String::length).sum(), GameMove.bytesIn(from.toString()));
        assertEquals(0, GameMove.bytesIn(to.toString()));
    }

    @Test
    void anUnfinishedMoveIsKnownByItsPlaces() throws IOException {
        assertEquals(java.util.Optional.empty(), GameMove.unfinished(device));
        begin();
        GameMove move = GameMove.unfinished(device).orElseThrow();
        assertEquals(from.toString(), move.from());
        assertEquals(to.toString(), move.to());
        assertFalse(move.switched(device.chosen()));
        run();
        assertEquals(java.util.Optional.empty(), GameMove.unfinished(device));
    }
}
