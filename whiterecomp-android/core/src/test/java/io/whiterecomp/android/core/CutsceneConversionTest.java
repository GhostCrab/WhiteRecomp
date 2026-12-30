// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the English cutscenes made smaller (CutsceneConversion, SmallerCutscenes) over real files, with made-up originals of one and of several
// cutscenes and a stand-in for the converter. ("an original is never gone before every cutscene of its file is there, checked and noted,
// whatever is cut off when", "nothing half made is taken for whole", "nothing is deleted or converted while the game runs, and Play works at
// once", "an update deletes nothing without a press", "Repair fetches no original of a good smaller cutscene")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CutsceneConversion.Stage;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.ScriptedSteam;
import io.whiterecomp.android.core.steam.SteamAccount;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.EnumSource;

@ParameterizedClass(name = "{0}")
@EnumSource(Language.class)
@Timeout(120)
class CutsceneConversionTest extends InEachLanguage {
    private final CutsceneChoice ENGLISH = CutsceneChoice.original(language), SMALLER = ENGLISH.made(language, SmallerLevel.GOOD);
    /** One cutscene, three and five. */
    private final Original SHORT = file("020"), THREE = file("010"), FIVE = file("015");

    @TempDir Path temp;

    CutsceneConversionTest(Language language) {
        super(language);
    }

    @AfterEach
    void unhook() {
        Folders.before = () -> {};
    }

    private World world(Original... originals) throws IOException {
        return new World(temp, language, originals);
    }

    /** What the converter does with a cutscene. */
    enum Does { MAKES, SAYS_WHY, ENDS_BY_ITSELF, MAKES_TOO_FEW, HANGS, CANT_START }

    /** One device with a game of a few originals, stand-ins for the rest, a converter, and a Steam. */
    static class World implements CutsceneConversion.Device, CutsceneConversion.Converter {
        final Path game;
        final DownloadDevice files; // (its folder and the download's record)
        String record = "";
        final ScriptedSteam steam = new ScriptedSteam();
        String accountText = "account=cid\ntoken=secret-token\n";
        final SteamAccount account = new SteamAccount(new SteamAccount.Store() {
            @Override
            public String read() {
                return accountText;
            }

            @Override
            public void write(String text) {
                accountText = text;
            }
        });
        volatile boolean metered;
        /** Of the run that is under way. */
        volatile MeteredQuestion question;
        volatile String busy;
        volatile boolean batteryLow;
        volatile boolean stopped;
        volatile long free = Long.MAX_VALUE;
        volatile long now;
        String cant;
        int told;
        volatile Runnable before = () -> {};
        private final Thread maker = Thread.currentThread(); // (what waits on another one is the download)
        volatile Runnable whileDownloadWaits = () -> {};
        /** Run whenever it is looked how far a converter is: what happens meanwhile. */
        Runnable whileMaking = () -> {};
        Runnable whilePaused = () -> {};
        /** What it does with the MP4 of that name, each time in turn; it makes it once nothing is listed. */
        final java.util.Map<String, List<Does>> does = new java.util.HashMap<>();
        final List<String> started = new ArrayList<>();
        final List<CutsceneConversion.Progress> shown = new ArrayList<>();
        volatile boolean alive;

        private final Path temp;
        final Language language; // (of the cutscenes that are asked for)

        World(Path temp, Language language, Original... originals) throws IOException {
            this.temp = temp;
            this.language = language;
            Path top = Files.createTempDirectory(temp, "device");
            game = Files.createDirectory(top.resolve("FINAL FANTASY XIII"));
            files = new DownloadDevice(top);
            MadeUpCutscenes.standIns(game, Language.values());
            for (Original original : originals) MadeUpCutscenes.original(original.in(game));
            Files.createDirectories(game.resolve(GameFiles.PROGRAM).getParent());
            Files.write(game.resolve(GameFiles.PROGRAM), new byte[9]);
            files.record = "cutscenes=yes\nstate=DONE\n";
        }

        World asked() throws IOException {
            assertTrue(CutsceneConversion.begin(this, files, CutsceneChoice.original(language).made(language, SmallerLevel.GOOD), Set.of(), null));
            return this;
        }

        void run() throws IOException {
            question = new MeteredQuestion(() -> metered, CutsceneConversion.meteredYes(this));
            new CutsceneConversion(this, this, steam, account, shown::add).run();
        }

        State state(Original file) {
            return Cutscenes.look(game).there().get(file);
        }

        // ---- the device

        @Override
        public Path game() {
            return GameFiles.look(files.storage()).state() == GameFiles.State.THERE ? game : null;
        }

        @Override
        public GameDownload.Records downloads() {
            return files;
        }

        @Override
        public String busy() {
            return busy;
        }

        @Override
        public boolean batteryLow() {
            return batteryLow;
        }

        @Override
        public long freeBytes(Path folder) {
            return free;
        }

        @Override
        public boolean mayDownload(long left) {
            return question.mayDownload(left);
        }

        @Override
        public synchronized boolean unlessBusy(GameDownload.Change change) throws IOException {
            if (busy != null) return false;
            for (int tries = 1; ; tries++) {
                try {
                    change.make();
                    return true;
                } catch (AccessDeniedException e) { // (on a PC with Windows a virus scanner can hold a new file for a moment; every change here can be made again)
                    if (tries == 50) throw e;
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException interrupted) {
                        throw new IllegalStateException(interrupted);
                    }
                }
            }
        }

        @Override
        public boolean stopped() {
            return stopped || question != null && question.declined();
        }

        @Override
        public long now() {
            return now;
        }

        @Override
        public void pause(long millis) {
            if (Thread.currentThread() != maker) {
                whileDownloadWaits.run();
                Thread.yield();
                return;
            }
            now += millis;
            if (alive) whileMaking.run();
            else whilePaused.run();
        }

        @Override
        public void flush() {}

        @Override
        public void smallerAreThere() {
            assertNull(busy, "the game's own process writes its options now");
            before.run();
            told++;
        }

        @Override
        public String conversion() {
            return record;
        }

        @Override
        public void conversion(String text) {
            before.run();
            record = text;
        }

        // ---- the converter, which writes beside the place and renames, as game-hooks/smaller.c does

        @Override
        public String whyNot() {
            return cant;
        }

        @Override
        public CutsceneConversion.Session start(Path folder, Path original, long place, Path to, SmallerLevel level) throws IOException {
            assertNull(busy, "begun beside something");
            assertFalse(alive, "two at once");
            assertTrue(Files.size(original) > 1 << 20, "made from what is no original");
            String mp4 = to.getFileName().toString().replace("." + level.word() + ".new", "");
            before.run();
            List<Does> left = does.getOrDefault(mp4, List.of());
            Does now = left.isEmpty() ? Does.MAKES : left.get(0);
            if (!left.isEmpty()) does.put(mp4, left.subList(1, left.size()));
            if (now == Does.CANT_START) return null;
            started.add(mp4);
            Cutscene cutscene = SmallerCutscenes.of(Cutscenes.ALL.stream().filter(f -> f.in(game).equals(original)).findFirst().orElseThrow()).stream()
                    .filter(c -> c.scene().place() == place).findFirst().orElseThrow();
            assertEquals(cutscene.name(), mp4);
            int frames = cutscene.scene().frames();
            byte[] whole = mp4(now == Does.MAKES_TOO_FEW ? frames - 1 : frames, level);
            Path making = to.resolveSibling(to.getFileName() + ".making");
            Files.write(making, Arrays.copyOf(whole, whole.length / 2));
            alive = true;
            return new CutsceneConversion.Session() {
                private int looks;
                private String why = "";

                @Override
                public SmallerStatus status() {
                    return SmallerStatus.parse("state=making\nwhy=" + why + "\nframe=" + (now == Does.HANGS ? 7 : looks * 10) + "\nframes=" + frames + "\n");
                }

                @Override
                public boolean alive() {
                    if (!alive || ++looks < 3 || now == Does.HANGS) return alive;
                    alive = false;
                    try {
                        if (now == Does.SAYS_WHY) why = "the encoder stopped";
                        if (now == Does.SAYS_WHY) Files.delete(making);
                        if (now == Does.MAKES || now == Does.MAKES_TOO_FEW) {
                            Files.write(making, whole);
                            before.run();
                            Files.move(making, to);
                        }
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    return false;
                }

                @Override
                public void kill() {
                    alive = false;
                }
            };
        }

        /** One in another quality has another size, by an empty box at its end. */
        static byte[] mp4(int frames, SmallerLevel level) {
            byte[] whole = new MadeUpMp4(frames).bytes();
            if (level == SmallerLevel.GOOD) return whole;
            byte[] other = Arrays.copyOf(whole, whole.length + 8);
            System.arraycopy(new byte[] {0, 0, 0, 8, 'f', 'r', 'e', 'e'}, 0, other, whole.length, 8);
            return other;
        }

        // ---- what has to be true at any moment

        /** Each cutscene plays: from a whole MP4 that is noted, or from its original; and no stand-in is without its index. */
        void everyOnePlays(String when, Original... of) throws IOException {
            Cutscenes now = Cutscenes.look(game);
            for (Original file : of) {
                long size = Files.size(file.in(game));
                if (size > 1 << 20) continue;
                assertEquals(4096, size, when + ": " + file.name());
                assertEquals(State.SMALLER, now.there().get(file), when + ": the original of " + file.name() + " is gone too early");
                assertTrue(Files.exists(game.resolve(file.name() + ".heads")), when + ": no index");
                for (Cutscene cutscene : SmallerCutscenes.of(file)) {
                    assertArrayEquals(MadeUpMp4.of(cutscene.scene()), Files.readAllBytes(cutscene.in(game)), when + ": " + cutscene.label());
                }
            }
            try (Stream<Path> all = Files.list(game.resolve("white_data/movie"))) {
                for (Path mp4 : all.filter(p -> p.toString().endsWith(".mp4")).collect(Collectors.toList())) Mp4.read(mp4); // (else it says so)
            }
        }

        void nothingIsLeftOver() throws IOException {
            assertEquals(Set.of(), names().stream().filter(n -> n.endsWith(".new") || n.endsWith(".making") || n.endsWith(".part")).collect(Collectors.toSet()));
        }

        Set<String> names() throws IOException {
            try (Stream<Path> all = Files.list(game.resolve("white_data/movie"))) {
                return all.map(p -> p.getFileName().toString()).collect(Collectors.toSet());
            }
        }
    }

    // ---- the order of a file

    @Test
    void eachFileIsMadeWholeAndGivesItsOriginalBack() throws IOException {
        World w = world(SHORT, THREE).asked();
        w.run();
        assertEquals(in(List.of("z010_us.win32.mp4", "z010_us.win32_118867312.mp4", "z010_us.win32_290475520.mp4", "z020_us.win32.mp4")), w.started);
        assertEquals(State.SMALLER, w.state(THREE));
        assertEquals(State.SMALLER, w.state(SHORT));
        assertEquals(State.STAND_IN, w.state(FIVE)); // (nothing was there to make it from)
        w.everyOnePlays("at the end", SHORT, THREE);
        w.nothingIsLeftOver();
        assertTrue(w.told > 0);
        assertFalse(CutsceneConversion.goesOn(w, w.files));
        assertEquals(List.of(), CutsceneConversion.givenUp(w));
        // (what is noted is what the file is: its size, and its SHA-256 by the shell's own word for "abc" below)
        byte[] mp4 = MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0));
        String line = Files.readAllLines(w.game.resolve(SmallerCutscenes.RECORD)).get(3);
        assertTrue(line.startsWith(in("z020_us.win32.mp4 ") + mp4.length + " "), line);
        assertTrue(line.endsWith(" good"), line);
        assertEquals(64, line.split(" ")[2].length());
    }

    @Test
    void theOriginalPlaysUntilAllOfItsFileAreThere() throws IOException {
        World w = world(THREE).asked();
        List<Integer> there = new ArrayList<>();
        w.whileMaking = () -> {
            assertEquals(State.ORIGINAL, w.state(THREE));
            there.add(Cutscenes.look(w.game).count(language).smaller());
        };
        w.run();
        assertEquals(Set.of(0, 1, 2), new HashSet<>(there));
        assertEquals(new Cutscenes.Count(3, 0, 103), Cutscenes.look(w.game).count(language));
    }

    /** The process ended: before the choice is kept, with one noted and not in its place, and with all of a file there beside its original. */
    @Test
    void cutShortItGoesOnAndNoCutsceneIsMadeTwice() throws Exception {
        for (String moment : List.of("1 GameDownload.keep < GameDownload.choose", "2 Folders.move < SmallerCutscenes.put", "1 Folders.move < Cutscenes.putStandIn")) {
            String when = "ended before " + moment;
            World w = world(SHORT, THREE);
            Cuts.before(moment, null, hook -> w.before = w.files.before = hook, () -> w.asked().run());
            w.alive = false;
            w.everyOnePlays(when, SHORT, THREE);
            boolean asked = GameDownload.last(w.files).get().cutscenes().equals(SMALLER);
            assertEquals(!moment.contains("choose"), asked, when);
            assertEquals(asked, CutsceneConversion.goesOn(w, w.files), when);
            if (!asked) {
                assertEquals(State.ORIGINAL, w.state(SHORT), when);
                continue;
            }
            List<String> noted = SmallerCutscenes.of(THREE).stream().filter(Cutscenes.look(w.game).smaller()::has).map(Cutscene::name).collect(Collectors.toList());
            w.started.clear();
            w.run(); // (what the App does when it is opened)
            for (String name : noted) assertFalse(w.started.contains(name), when + ": " + name + " was made again");
            assertEquals(State.SMALLER, w.state(SHORT), when);
            assertEquals(State.SMALLER, w.state(THREE), when);
            w.everyOnePlays(when + ", and gone on with", SHORT, THREE);
            w.nothingIsLeftOver();
            assertEquals(List.of(), CutsceneConversion.givenUp(w), when);
        }
    }

    /** One that is whole and was never noted is checked, and costs no second making. */
    @Test
    void oneThatWasMadeAndNotNotedIsTaken() throws IOException {
        World w = world(SHORT).asked();
        Files.write(w.game.resolve(in("white_data/movie/z020_us.win32.mp4.good.new")), MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0)));
        w.run();
        assertEquals(List.of(), w.started);
        assertEquals(State.SMALLER, w.state(SHORT));
    }

    /** Copied there from Upstream's launcher: taken when it is whole, and made anew when it isn't. */
    @Test
    void whatThePlayerPutThereIsCheckedToo() throws IOException {
        World w = world(SHORT, THREE).asked();
        Files.write(SmallerCutscenes.of(SHORT).get(0).in(w.game), MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0)));
        Files.write(SmallerCutscenes.of(THREE).get(0).in(w.game), new MadeUpMp4(12).bytes());
        w.run();
        assertEquals(3, w.started.size());
        assertFalse(w.started.contains(in("z020_us.win32.mp4")));
        w.everyOnePlays("at the end", SHORT, THREE);
    }

    // ---- what is checked

    @Test
    void onlyWhatIsAsTheOriginalPasses() throws IOException {
        Cutscene cutscene = SmallerCutscenes.of(SHORT).get(0); // (848 pictures)
        assertEquals("ok", checked(cutscene, new MadeUpMp4(848)));
        assertEquals("it has 847 pictures of 848", checked(cutscene, new MadeUpMp4(847)));
        assertEquals("it has 849 pictures of 848", checked(cutscene, new MadeUpMp4(849)));
        MadeUpMp4 padded = new MadeUpMp4(848);
        padded.height = 736;
        assertEquals("its pictures are 1280x736", checked(cutscene, padded));
        MadeUpMp4 fast = new MadeUpMp4(848);
        fast.step = 3000 * 29 / 30;
        assertEquals("it plays at another speed", checked(cutscene, fast));
        MadeUpMp4 silent = new MadeUpMp4(848);
        silent.sound = false;
        assertEquals("its sound has another length", checked(cutscene, silent));
        MadeUpMp4 quiet = new MadeUpMp4(848);
        quiet.soundPieces -= 10;
        assertEquals("its sound has another length", checked(cutscene, quiet));
    }

    private String checked(Cutscene cutscene, MadeUpMp4 mp4) throws IOException {
        Path file = Files.write(temp.resolve("checked.mp4"), mp4.bytes());
        try {
            SmallerCutscenes.Checked checked = SmallerCutscenes.check(cutscene, file, "good", n -> {});
            assertEquals(Files.size(file), checked.bytes());
            return "ok";
        } catch (Mp4.Bad e) {
            return e.getMessage();
        }
    }

    @Test
    void theSha256IsTheFiles() throws IOException, java.security.NoSuchAlgorithmException {
        Path file = Files.write(temp.resolve("a.mp4"), new MadeUpMp4(848).bytes());
        assertEquals(Sha1.hex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))),
                SmallerCutscenes.check(SmallerCutscenes.of(SHORT).get(0), file, "good", n -> {}).sha256());
    }

    /** Another size than noted is no cutscene that is there: cut off, or written over. */
    @Test
    void oneThatLostItsEndIsNotThere() throws IOException {
        World w = world(SHORT).asked();
        w.run();
        Path mp4 = SmallerCutscenes.of(SHORT).get(0).in(w.game);
        Files.write(mp4, Arrays.copyOf(Files.readAllBytes(mp4), 100));
        assertEquals(State.STAND_IN, w.state(SHORT));
        assertEquals(new Cutscenes.Count(0, 0, 106), Cutscenes.look(w.game).count(language));
    }

    // ---- failures

    @Test
    void oneThatFailsOnceIsTriedAgain() throws IOException {
        for (Does does : List.of(Does.SAYS_WHY, Does.ENDS_BY_ITSELF, Does.MAKES_TOO_FEW, Does.HANGS)) {
            World w = world(SHORT).asked();
            w.does.put(in("z020_us.win32.mp4"), List.of(does));
            w.run();
            assertEquals(2, w.started.size(), "" + does);
            assertEquals(State.SMALLER, w.state(SHORT), "" + does);
            w.nothingIsLeftOver();
        }
    }

    @Test
    void oneThatFailsTwiceIsNamedAndKeepsItsOriginal() throws IOException {
        for (Does does : List.of(Does.SAYS_WHY, Does.ENDS_BY_ITSELF, Does.MAKES_TOO_FEW, Does.HANGS)) {
            World w = world(SHORT, THREE).asked();
            w.does.put(in("z010_us.win32_118867312.mp4"), List.of(does, does, does));
            w.run();
            assertEquals(in(List.of("z010_us.win32.mp4", "z010_us.win32_118867312.mp4", "z010_us.win32_118867312.mp4", "z020_us.win32.mp4")), w.started, "" + does);
            assertEquals(in(List.of("z010_us.win32_118867312.mp4")), CutsceneConversion.givenUp(w));
            assertEquals(State.ORIGINAL, w.state(THREE));
            assertEquals(State.SMALLER, w.state(SHORT));
            w.nothingIsLeftOver();
            w.everyOnePlays("" + does, SHORT, THREE);
            assertFalse(CutsceneConversion.goesOn(w, w.files)); // (not again and again)

            CutsceneConversion.again(w);
            w.does.clear();
            w.started.clear();
            assertTrue(CutsceneConversion.goesOn(w, w.files));
            w.run();
            assertEquals(in(List.of("z010_us.win32_118867312.mp4", "z010_us.win32_290475520.mp4")), w.started);
            assertEquals(State.SMALLER, w.state(THREE));
        }
    }

    /** The second try comes after the App was closed: it counts all the same. */
    @Test
    void aFailureIsRememberedAcrossTheAppsEnd() throws IOException {
        World w = world(SHORT).asked();
        w.does.put(in("z020_us.win32.mp4"), List.of(Does.ENDS_BY_ITSELF, Does.ENDS_BY_ITSELF));
        w.whileMaking = () -> w.stopped = w.started.size() == 2;
        assertThrows(StoppedException.class, w::run);
        assertEquals(List.of(), CutsceneConversion.givenUp(w));
        w.stopped = false;
        w.whileMaking = () -> {};
        w.does.put(in("z020_us.win32.mp4"), List.of(Does.ENDS_BY_ITSELF));
        w.run();
        assertEquals(3, w.started.size()); // (the one that was stopped is no failure)
        assertEquals(in(List.of("z020_us.win32.mp4")), CutsceneConversion.givenUp(w));
    }

    @Test
    void whenAllFailItStopsAndSaysSo() throws IOException {
        World w = world(SHORT, THREE, FIVE, file("022"), file("024")).asked();
        for (Original file : List.of(SHORT, THREE, FIVE, file("022"), file("024"))) {
            for (Cutscene cutscene : SmallerCutscenes.of(file)) w.does.put(cutscene.name(), List.of(Does.SAYS_WHY, Does.SAYS_WHY));
        }
        String said = assertThrows(GameFilesException.class, w::run).getMessage();
        assertTrue(said.contains("the encoder stopped"), said);
        assertEquals(6, w.started.size());
        assertEquals(5, Cutscenes.look(w.game).there().values().stream().filter(s -> s == State.ORIGINAL).count());
    }

    @Test
    void anOriginalThatBeginsOtherwiseStays() throws IOException {
        World w = world(SHORT).asked();
        byte[] bytes = Files.readAllBytes(SHORT.in(w.game));
        bytes[17] ^= 1;
        Files.write(SHORT.in(w.game), bytes);
        w.run();
        assertArrayEquals(bytes, Files.readAllBytes(SHORT.in(w.game)));
        assertEquals(in(List.of("z020_us.win32.mp4")), CutsceneConversion.givenUp(w));
    }

    // ---- what it waits for

    @Test
    void aGameInTheMiddleEndsTheConverterAtOnceAndIsWaitedFor() throws IOException {
        World w = world(THREE).asked();
        int[] waited = {0};
        w.whileMaking = () -> {
            if (w.started.size() == 2 && waited[0] == 0) w.busy = "the game is running";
        };
        List<Set<String>> names = new ArrayList<>();
        w.whilePaused = () -> {
            assertFalse(w.alive, "the converter runs beside the game");
            try {
                names.add(w.names());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (++waited[0] == 5) w.busy = null;
        };
        w.run();
        assertEquals(5, waited[0]);
        assertEquals(1, new HashSet<>(names).size(), "something changed under the game");
        assertTrue(w.shown.stream().anyMatch(p -> p.line().equals("Waits: the game is running.")));
        assertEquals(4, w.started.size()); // (the one in work once more, and it is no failure)
        assertEquals(List.of(), CutsceneConversion.givenUp(w));
        assertEquals("done\n", w.record);
        assertEquals(State.SMALLER, w.state(THREE));
    }

    /** Play ends the converter itself, and the game is there before this looks. */
    @Test
    void aConverterThatPlayEndedIsNoFailure() throws IOException {
        World w = world(SHORT).asked();
        w.does.put(in("z020_us.win32.mp4"), List.of(Does.ENDS_BY_ITSELF));
        w.whileMaking = () -> {
            if (w.started.size() == 1) w.alive = false;
            if (w.started.size() == 1) w.busy = "the game is running";
        };
        w.whilePaused = () -> w.busy = null;
        w.run();
        assertEquals("done\n", w.record);
        assertEquals(State.SMALLER, w.state(SHORT));
    }

    /** Begun between the last look and the change itself: the original stays until it is over. */
    @Test
    void aGameThatStartsAtTheLastMomentKeepsTheOriginal() throws IOException {
        World w = world(SHORT).asked();
        int[] changes = {0};
        CutsceneConversion.Device late = new Late(w) {
            @Override
            public boolean unlessBusy(GameDownload.Change change) throws IOException {
                if (++changes[0] % 2 == 1) w.busy = "the game is running";
                return w.unlessBusy(change);
            }
        };
        w.whilePaused = () -> {
            assertEquals(State.ORIGINAL, w.state(SHORT));
            w.busy = null;
        };
        new CutsceneConversion(late, w, w.steam, w.account, w.shown::add).run();
        assertEquals(State.SMALLER, w.state(SHORT));
        assertEquals(1, w.started.size());
    }

    @Test
    void aLowBatteryIsWaitedForBetweenTwoCutscenes() throws IOException {
        World w = world(THREE).asked();
        w.whileMaking = () -> w.batteryLow = w.started.size() == 1;
        int[] waited = {0};
        w.whilePaused = () -> {
            assertEquals(1, Cutscenes.look(w.game).count(language).smaller()); // (the one in work came to its end)
            if (++waited[0] == 3) w.batteryLow = false;
        };
        w.run();
        assertEquals(3, waited[0]);
        assertEquals(3, w.started.size());
        assertTrue(w.shown.stream().anyMatch(p -> p.stage() == Stage.BATTERY && p.line().contains("battery")));
    }

    @Test
    void outOfSightItWaitsForTheApp() throws IOException {
        World w = world(SHORT).asked();
        w.does.put(in("z020_us.win32.mp4"), List.of(Does.CANT_START, Does.CANT_START));
        w.run();
        assertTrue(w.shown.stream().anyMatch(p -> p.line().equals("Waits: open WhiteRecomp to go on.")));
        assertEquals("done\n", w.record);
    }

    @Test
    void aPauseLeavesNothingHalfMadeAndHoldsUntilThePlayerGoesOn() throws IOException {
        World w = world(THREE).asked();
        w.whileMaking = () -> w.stopped = w.started.size() == 2;
        assertThrows(StoppedException.class, w::run);
        CutsceneConversion.pause(w, true); // (as the service does)
        w.nothingIsLeftOver();
        assertTrue(CutsceneConversion.paused(w));
        assertFalse(CutsceneConversion.goesOn(w, w.files));
        CutsceneConversion.pause(w, false);
        assertTrue(CutsceneConversion.goesOn(w, w.files));
        w.stopped = false;
        w.whileMaking = () -> {};
        w.run();
        assertEquals(State.SMALLER, w.state(THREE));
        assertEquals(4, w.started.size());
    }

    // ---- the space

    /** The most that 848 pictures of the quality can take, and the margin. */
    @Test
    void withoutRoomNothingIsMade() throws IOException {
        World w = world(SHORT).asked();
        long needed = SmallerLevel.GOOD.mostBytes(848) + StorageChoice.MARGIN_BYTES;
        w.free = needed - 1;
        String said = assertThrows(GameFilesException.class, w::run).getMessage();
        assertTrue(said.contains("free in the game's place"), said);
        assertEquals(List.of(), w.started);
        assertEquals(State.ORIGINAL, w.state(SHORT));
        assertTrue(CutsceneConversion.goesOn(w, w.files)); // (with room it goes on)
        w.free = needed;
        w.run();
        assertEquals(State.SMALLER, w.state(SHORT));
    }

    /** z015 is the first in the story and takes up to 394 MB; z020 is small and gives the room for it. */
    @Test
    void aSmallFileMakesRoomForALargerOne() throws IOException {
        World w = world(FIVE, SHORT).asked();
        w.free = 300_000_000;
        w.whileMaking = () -> {
            if (w.state(SHORT) == State.ORIGINAL) return;
            throw new AssertionError("begun without room");
        };
        assertThrows(GameFilesException.class, w::run);
        assertEquals(in(List.of("z020_us.win32.mp4")), w.started);
        w.free = 700_000_000;
        w.whileMaking = () -> {};
        w.run();
        assertEquals(State.SMALLER, w.state(FIVE));
    }

    /** Somebody else takes the room while it is being made: that is no fault of the cutscene's. */
    @Test
    void aFullStorageIsNoFailureOfTheCutscene() throws IOException {
        World w = world(SHORT).asked();
        w.does.put(in("z020_us.win32.mp4"), List.of(Does.SAYS_WHY));
        w.whileMaking = () -> w.free = 1000;
        assertThrows(GameFilesException.class, w::run);
        assertEquals("", w.record);
    }

    // ---- the Build, and other choices

    @Test
    void aBuildFromBeforeThisSaysThatANewOneIsNeeded() throws IOException {
        World w = world(SHORT).asked();
        w.cant = "A new Build is needed.";
        assertEquals("A new Build is needed.", assertThrows(GameFilesException.class, w::run).getMessage());
        assertEquals(State.ORIGINAL, w.state(SHORT));
    }

    @Test
    void withoutAPressNothingGoesOn() throws IOException {
        World w = world(SHORT);
        for (String before : List.of("", "cutscenes=yes\nstate=DONE\n", "cutscenes=english\nstate=DONE\n", "cutscenes=no\nstate=DONE\n")) {
            w.files.record = before;
            assertFalse(CutsceneConversion.goesOn(w, w.files), before);
            w.run();
        }
        assertEquals(List.of(), w.started);
        assertEquals(State.ORIGINAL, w.state(SHORT));
    }

    @Test
    void itIsNotBegunOverADownloadThatIsNotOver() throws IOException {
        World w = world(SHORT);
        w.files.record = "cutscenes=english\nstate=PAUSED\n";
        assertFalse(CutsceneConversion.begin(w, w.files, SMALLER, Set.of(), null));
        assertEquals("cutscenes=english\nstate=PAUSED\n", w.files.record);
    }

    @Test
    void thoseOfTheOtherLanguageStayAsTheyAre() throws IOException {
        Original other = file(language.other(), "020");
        World w = world(SHORT, other);
        assertTrue(CutsceneConversion.begin(w, w.files, CutsceneChoice.BOTH.made(language, SmallerLevel.GOOD), Set.of(), null));
        w.run();
        assertEquals(State.SMALLER, w.state(SHORT));
        assertEquals(State.ORIGINAL, w.state(other));
        assertEquals(in("cutscenes=japanese smaller:good\nstate=DONE\n"), w.files.record);
        String made = "1 smaller, 0 original, 105 missing.", stays = "0 smaller, 1 original, 105 missing.";
        assertEquals("English: " + (language == Language.ENGLISH ? made : stays) + " Japanese: " + (language == Language.ENGLISH ? stays : made), Cutscenes.look(w.game).sentence());
    }

    /** Each language in its own quality, in the same work: the second one is asked for in the middle of it. */
    @Test
    void bothLanguagesAreMadeEachInItsQuality() throws IOException {
        Original other = file(language.other(), "020");
        World w = world(SHORT, THREE, other);
        CutsceneChoice both = SMALLER.made(language.other(), SmallerLevel.SMALLEST);
        w.whileMaking = () -> {
            w.whileMaking = () -> {};
            try {
                assertTrue(CutsceneConversion.begin(w, w.files, both, Set.of(), null));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        w.asked().run();
        for (Original file : List.of(SHORT, THREE, other)) assertEquals(State.SMALLER, w.state(file), file.name());
        String noted = Files.readString(w.game.resolve(SmallerCutscenes.RECORD));
        for (String line : noted.split("\n")) {
            assertEquals(line.startsWith(SmallerCutscenes.of(other).get(0).name()) ? "smallest" : "good", line.split(" ")[3], noted);
        }
        assertEquals(5, noted.split("\n").length);
        assertEquals(5, w.shown.get(w.shown.size() - 1).all());
        assertEquals(both, CutsceneChoice.parse(both.text()));
        assertTrue(CutsceneConversion.done(w));
    }

    /** What failed in one language, and that it may be downloaded, isn't lost when the other one is begun; and nothing new is begun of it. */
    @Test
    void whatIsKnownOfOneLanguageStaysWhenTheOtherIsBegun() throws IOException {
        Original other = file(language.other(), "020");
        CutsceneChoice both = SMALLER.made(language.other(), SmallerLevel.GOOD);
        String failed = "failed=" + SmallerCutscenes.of(SHORT).get(0).name() + " 2 the encoder stopped\n";
        World w = world(SHORT, other).asked();
        w.record = in("done\nfrom steam\n") + failed;
        assertTrue(CutsceneConversion.begin(w, w.files, both, Set.of(), language));
        assertEquals(in("from steam\n") + failed, w.record);
        assertEquals(language, GameDownload.asksAbout(w.files).orElseThrow());
        w.record = "done\n" + failed;
        w.files.record = "cutscenes=" + SMALLER.text() + "\nstate=DONE\n";
        assertTrue(CutsceneConversion.begin(w, w.files, both, Set.of(), null));
        assertFalse(CutsceneConversion.downloads(w), "the first one's rest was never asked for");
        w.run();
        assertEquals(State.SMALLER, w.state(other));
        assertEquals(State.ORIGINAL, w.state(SHORT));
        assertEquals(List.of(SmallerCutscenes.of(other).get(0).name()), w.started);
        assertEquals(1, w.shown.get(w.shown.size() - 1).all()); // (what is under way is counted, and not what was over)
        assertTrue(w.record.contains(failed));
        // (another quality of the first one tries it again)
        assertTrue(CutsceneConversion.begin(w, w.files, both.made(language, SmallerLevel.SMALLEST), Set.of(), null));
        assertEquals(List.of(), CutsceneConversion.givenUp(w));
    }

    /** Any other thread than the game's: everything is the world's but what a test changes. */
    static class Late implements CutsceneConversion.Device {
        private final World w;

        Late(World w) {
            this.w = w;
        }

        @Override public Path game() { return w.game(); }
        @Override public GameDownload.Records downloads() { return w.downloads(); }
        @Override public String busy() { return w.busy(); }
        @Override public boolean batteryLow() { return w.batteryLow(); }
        @Override public long freeBytes(Path folder) { return w.freeBytes(folder); }
        @Override public boolean mayDownload(long left) { return w.mayDownload(left); }
        @Override public boolean unlessBusy(GameDownload.Change change) throws IOException { return w.unlessBusy(change); }
        @Override public boolean stopped() { return w.stopped(); }
        @Override public long now() { return w.now(); }
        @Override public void pause(long millis) { w.pause(millis); }
        @Override public void flush() { w.flush(); }
        @Override public void smallerAreThere() { w.smallerAreThere(); }
        @Override public String conversion() { return w.conversion(); }
        @Override public void conversion(String text) { w.conversion(text); }
    }
}
