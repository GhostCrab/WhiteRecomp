// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Makes the cutscenes smaller that are there as originals, of each language for which the Player wants that, file by file: each cutscene of a file is made by the converter (the game's own
 * library, in a process of its own), checked and noted (SmallerCutscenes), and only when all of them are does the file's stand-in take the
 * original's place. Until then what isn't made plays from the original, so the game can be played at any time.
 *
 * <p>Another quality is the same work over again: whatever isn't there in the quality that is wanted counts as still to be made, and the one that
 * is there plays until the new one takes its place, in one step. One that a repair found
 * damaged and took away is made again as well ({@link #repair}).
 *
 * <p>Where the Player wants those too that aren't there, their originals come from Steam, one at a time (CutsceneDownload): the next one while
 * the last is being made, if there is room for both, so that there are never more than two. Those that were there before are used first. What
 * the download waits for doesn't hold up the making, and when it can't go on, what is there is made before that ends the work.
 *
 * <p>That they are wanted, in which languages and in which quality of each, is the choice in the download's record (CutsceneChoice). What is left to do is looked up in the
 * game's folder each time, so there is nothing to go wrong between a record of the work and the work: one that ends at any moment goes on with
 * the next {@link #run}, and what it costs is the cutscene that was being made. The record here says only whether the Player paused it, whether
 * it is over, which cutscenes failed, and whether the rest is to be downloaded.
 *
 * <p>A cutscene that fails twice is left, and its file with it: the original stays and plays, and the other files go on. It waits while anything
 * is in the way ({@link Device#busy}), and ends the converter for that at once; for a low battery it waits before the next cutscene, as a Build
 * does before the next file.
 */
public final class CutsceneConversion {
    /** Where it is kept that it was paused, is over, and what failed. */
    public interface Records {
        /** As last written; empty when there is none. */
        String conversion();

        /** Written in one step, whole or not at all. */
        void conversion(String text) throws IOException;
    }

    /** The device round the files. */
    public interface Device extends Records {
        /** The game's folder; null while the game isn't there or can't be reached. */
        Path game();

        /** The download's record, whose choice this carries out. */
        GameDownload.Records downloads();

        /** What it has to wait for, in words that go on "Waits: "; null when nothing is in the way. */
        String busy();

        /** The battery is low, and no charger is plugged in. */
        boolean batteryLow();

        /** -1 when it isn't known. */
        long freeBytes(Path folder);

        /** Whether the connection there is now may be used for the {@code left} bytes still to come of all originals (MeteredQuestion). */
        boolean mayDownload(long left);

        /** Makes the change and gives true, or false while something is in the way. Nothing begins before the change is made. */
        boolean unlessBusy(GameDownload.Change change) throws IOException;

        /** It has to end as soon as it can; it can go on later. */
        boolean stopped();

        /** In milliseconds from any beginning. */
        long now();

        void pause(long millis);

        /** Whatever was written so far is on the storage itself. */
        void flush() throws IOException;

        /** Smaller cutscenes are there: the game is told to play them (OptionsTable.playCutscenes). */
        void smallerAreThere() throws IOException;
    }

    /** Makes one smaller cutscene at a time. */
    public interface Converter {
        /** Why it can't, in a sentence for the Player; null when it can. */
        String whyNot();

        /**
         * @param to where it is to lie once it is whole, and never before
         * @return null when it can't be started now, with the App out of sight
         */
        Session start(Path game, Path original, long place, Path to, SmallerLevel level) throws IOException;
    }

    public interface Session {
        SmallerStatus status();

        /** True also while it is still starting. */
        boolean alive();

        /** Ends it at once, and returns when it is gone. */
        void kill();
    }

    public enum Stage {
        MAKING,
        /** Nothing is there to make one from until the download has brought it. */
        DOWNLOADING,
        WAITING,
        BATTERY
    }

    /**
     * How far the original is that is being downloaded.
     *
     * @param done bytes of its {@code total} that are there, while DOWNLOADING
     */
    public record Download(Original file, GameDownload.Stage stage, long done, long total) {
        String line() {
            switch (stage) {
                case WAITING: return "Steam can't be reached now. The download goes on by itself when it can.";
                case METERED: return MeteredQuestion.WAITS;
                case DOWNLOADING: return "Downloading " + file.label() + ": " + (total < 1_000_000_000L ? done / 1_000_000 + " of " + (total + 999_999) / 1_000_000 + " MB"
                        : StorageChoice.size(done) + " of " + StorageChoice.sizeRoundedUp(total)); // (both in one unit)
                default: return "Downloading " + file.label() + "\u2026";
            }
        }
    }

    /**
     * How far it is.
     *
     * @param waitsFor while WAITING
     * @param ready how many cutscenes are smaller of {@code all} that are or will be, in the quality that is wanted
     * @param frames of all of those together that are made, of {@code allFrames}
     * @param download the one that is under way; null for none
     * @param problem why nothing more can be downloaded, while what is there is still being made; null when nothing is wrong
     * @param fromAnother some are there in another quality, and are replaced
     */
    public record Progress(Stage stage, String waitsFor, int ready, int all, long frames, long allFrames, Download download, String problem, boolean fromAnother) {
        public int percent() {
            return allFrames <= 0 ? 0 : (int) (frames * 100 / allFrames);
        }

        /** What is being done, in a line for the Player. */
        public String line() {
            switch (stage) {
                case WAITING: return "Waits: " + waitsFor + ".";
                case BATTERY: return "Paused: the battery is low. It goes on once a charger is plugged in.";
                default: return ready + " of " + all + (fromAnother ? " cutscenes are in the new quality" : " cutscenes are smaller");
            }
        }

        /** Why the download of the others stands still; empty while it doesn't. */
        String held() {
            if (problem != null) return problem;
            boolean held = download != null && (download.stage() == GameDownload.Stage.WAITING || download.stage() == GameDownload.Stage.METERED);
            return held ? download.line() : "";
        }

        /** What the download does, or why there is none any more; empty when there is nothing to say of one. */
        public String downloading() {
            return problem != null ? problem : download != null && (stage == Stage.MAKING || stage == Stage.DOWNLOADING) ? download.line() : "";
        }
    }

    public interface Shown {
        void at(Progress progress);
    }

    /** How often a cutscene is tried. */
    static final int TRIES = 2;
    /** So many cutscenes given up in a row, and none made, say that it is no single cutscene's fault. */
    static final int IN_A_ROW = 3;
    /** A converter that makes no picture for this long hangs. */
    static final long HANG_MILLIS = 120_000;
    private static final long LOOK_MILLIS = 500;
    private static final long WAIT_MILLIS = 1000;

    // ---- the record: "paused", "done", the lines below, and "failed=NAME TIMES WHY" for each cutscene that did

    private static final String PAUSED = "paused";
    private static final String DONE = "done";
    private static final String FAILED = "failed=";
    /** The originals that aren't there come from Steam: the Player said yes to that. A line for each language (CutsceneChoice.word). */
    private static final String FROM_STEAM = "from steam";
    private static final String METERED_YES = "metered=yes";
    /** Asked for in setup, and not begun yet: the shaders come first (SetupFlow.cutscenesBegin). */
    private static final String AFTER_SHADERS = "after the shaders";
    /** Begun, and nothing changed yet: the choice there was before, which a no to a metered connection goes back to. */
    private static final String NOTHING_CHANGED = "nothing changed since=";
    /** With that, each line of the record that there was before. */
    private static final String WAS = "was ";

    /**
     * The Player wants the cutscenes smaller, by the choice given, and {@link #run} then does it.
     *
     * @param fromSteam the languages of which those are made too whose originals aren't there: they are downloaded. A language whose choice stays
     *     as it is keeps what was said of it before
     * @param thenAsk as in GameDownload.change
     * @return false, with nothing changed, while a download isn't over
     */
    public static boolean begin(Records records, GameDownload.Records downloads, CutsceneChoice choice, Set<Language> fromSteam, Language thenAsk) throws IOException {
        if (GameDownload.unfinished(downloads).isPresent()) return false;
        String before = "";
        for (String line : records.conversion().split("\n")) if (!line.isEmpty() && !line.startsWith(WAS) && !line.startsWith(NOTHING_CHANGED)) before += WAS + line + "\n";
        String begun = begun(records, downloads, choice, fromSteam);
        records.conversion(begun + (fromSteam.isEmpty() ? "" : NOTHING_CHANGED + GameDownload.chosen(downloads) + "\n" + before)); // (first: without the choice it says nothing)
        return GameDownload.choose(downloads, choice, thenAsk);
    }

    /** What the record says at the beginning: the languages with a download, and what failed of one whose choice stays. */
    private static String begun(Records records, GameDownload.Records downloads, CutsceneChoice choice, Set<Language> fromSteam) {
        StringBuilder text = new StringBuilder();
        Set<Language> stay = EnumSet.noneOf(Language.class);
        choice.made().forEach((language, level) -> {
            if (!fromSteam.contains(language) && wanted(downloads).smaller(language) == level) stay.add(language);
            if (fromSteam.contains(language) || stay.contains(language) && downloads(records, language)) text.append(fromSteam(language)).append('\n');
        });
        if (fromSteam.isEmpty() && text.length() > 0 && has(records, METERED_YES)) text.append(METERED_YES).append('\n'); // (no more is downloaded than it was said to)
        if (stay.equals(choice.made().keySet())) return text.toString(); // (only gone on with: all are tried again)
        failures(records).forEach((name, failure) -> {
            if (stay.contains(Language.ofFile(name))) text.append(line(name, failure));
        });
        return text.toString();
    }

    /** The same while the game's download isn't over: that takes the choice (GameDownload.change, or its begin), and this goes on after it. */
    public static void beginAfterDownload(Records records, GameDownload.Records downloads, CutsceneChoice choice, Set<Language> fromSteam) throws IOException {
        records.conversion(begun(records, downloads, choice, fromSteam));
    }

    /**
     * Setup goes on with that choice, which its download takes (GameDownload). Called before that: a choice of smaller ones without a word here
     * would count as done with nothing there. They begin once setup has come through the shaders.
     *
     * @param fromSteam the originals that aren't there are downloaded for it
     */
    public static synchronized void beginInSetup(Records records, CutsceneChoice choice, boolean fromSteam) throws IOException {
        if (!choice.makesSmaller()) return;
        boolean yes = fromSteam && choice.made().keySet().stream().allMatch(language -> downloads(records, language)) && has(records, METERED_YES); // (another quality costs no more)
        StringBuilder text = new StringBuilder(AFTER_SHADERS + "\n");
        if (fromSteam) choice.made().keySet().forEach(language -> text.append(fromSteam(language)).append('\n'));
        records.conversion(text + (yes ? METERED_YES + "\n" : ""));
    }

    /** What setup asked for is forgotten where the choice is another one by now: the Player picked again, or said no to a metered connection. */
    public static synchronized void forgetUnwanted(Records records, GameDownload.Records downloads) throws IOException {
        if (!wants(downloads) && has(records, AFTER_SHADERS)) records.conversion("");
    }

    /** Whether it has yet to begin after setup's shaders. */
    public static boolean afterShaders(Records records) {
        return has(records, AFTER_SHADERS);
    }

    /** Whether everything is made that can be. */
    public static boolean done(Records records) {
        return has(records, DONE);
    }

    /**
     * How much the originals come to that are downloaded once the game's own download is over: that one's question about a metered connection
     * counts them too, so that the Player is asked once.
     *
     * @param game the game's folder, or where it will be
     */
    public static long toCome(Records records, GameDownload.Records downloads, Path game) {
        if (!wants(downloads) || !downloads(records) || done(records)) return 0;
        return toDownload(records, Cutscenes.look(game), wanted(downloads)).stream().mapToLong(file -> bytesLeft(game, file)).sum();
    }

    /** The yes to that question: for the game's download, and for these. */
    public static MeteredQuestion.Kept meteredYes(Records records, GameDownload.Records downloads) {
        MeteredQuestion.Kept ofGame = GameDownload.meteredYes(downloads);
        return new MeteredQuestion.Kept() {
            @Override
            public boolean yes() {
                return ofGame.yes();
            }

            @Override
            public void keepYes() throws IOException {
                ofGame.keepYes();
                if (wants(downloads) && downloads(records)) meteredYes(records).keepYes();
            }
        };
    }

    /** Whether the originals that aren't there are downloaded for it, of any language. */
    public static boolean downloads(Records records) {
        return Arrays.stream(Language.values()).anyMatch(language -> downloads(records, language));
    }

    private static boolean downloads(Records records, Language language) {
        return has(records, fromSteam(language));
    }

    private static String fromSteam(Language language) {
        return CutsceneChoice.word(FROM_STEAM, language);
    }

    /** The files whose originals are to come from Steam. */
    private static List<Original> toDownload(Records records, Cutscenes there, CutsceneChoice choice) {
        List<Original> files = there.toDownload(choice);
        files.removeIf(file -> !downloads(records, file.language()));
        return files;
    }

    /** The Player's yes to a metered connection, for all that is still to come. */
    public static MeteredQuestion.Kept meteredYes(Records records) {
        return new MeteredQuestion.Kept() {
            @Override
            public boolean yes() {
                return has(records, METERED_YES);
            }

            @Override
            public void keepYes() throws IOException {
                synchronized (CutsceneConversion.class) {
                    if (!yes() && !has(records, DONE)) records.conversion(records.conversion() + METERED_YES + "\n");
                }
            }
        };
    }

    /**
     * The Player said no to a metered connection, and {@link #run} has ended: with nothing changed yet, the choice is what it was before, and
     * what was made of that one goes on where it was. Otherwise it is paused.
     */
    public static void decline(Records records, GameDownload.Records downloads) throws IOException {
        for (String line : records.conversion().split("\n")) {
            if (!line.startsWith(NOTHING_CHANGED) || GameDownload.unfinished(downloads).isPresent()) continue;
            StringBuilder before = new StringBuilder();
            for (String was : records.conversion().split("\n")) if (was.startsWith(WAS)) before.append(was.substring(WAS.length())).append('\n');
            GameDownload.chooseAgain(downloads, line.substring(NOTHING_CHANGED.length()));
            records.conversion(before.toString());
            return;
        }
        pause(records, true);
    }

    /** From here on a no only pauses it. */
    static synchronized void changesBegin(Records records) throws IOException {
        if (records.conversion().contains(NOTHING_CHANGED)) keep(records, "", failures(records));
    }

    /** Whether {@link #run} has something to go on with by itself. Reads no more than the two records. */
    public static boolean goesOn(Records records, GameDownload.Records downloads) {
        return wants(downloads) && !has(records, PAUSED) && !has(records, DONE);
    }

    public static boolean paused(Records records) {
        return has(records, PAUSED);
    }

    /** The Player pauses it, or goes on with it. */
    public static synchronized void pause(Records records, boolean paused) throws IOException {
        keep(records, paused ? PAUSED : "", failures(records));
    }

    /** The Player wants those tried again that failed. */
    public static synchronized void again(Records records) throws IOException {
        keep(records, "", new LinkedHashMap<>());
    }

    /**
     * A repair of the game found one that was made and isn't whole any more (GameDownload): it is made again, by itself, with its original from
     * Steam. Called before that one is taken away. What was paused stays paused; without a wish for smaller ones made here nothing is.
     *
     * @param language the one of that cutscene
     */
    public static synchronized void repair(Records records, GameDownload.Records downloads, Language language) throws IOException {
        if (wanted(downloads).smaller(language) == null || downloads(records, language) && !done(records)) return;
        StringBuilder text = new StringBuilder(fromSteam(language) + "\n");
        for (String line : records.conversion().split("\n")) if (!line.isEmpty() && !line.equals(DONE) && !line.equals(fromSteam(language))) text.append(line).append('\n');
        records.conversion(text.toString());
    }

    /** The names of the cutscenes that were given up (SmallerCutscenes.Cutscene.name). */
    public static List<String> givenUp(Records records) {
        List<String> names = new ArrayList<>();
        failures(records).forEach((name, failure) -> {
            if (failure.times() >= TRIES) names.add(name);
        });
        return names;
    }

    private record Failure(int times, String why) {}

    private static CutsceneChoice wanted(GameDownload.Records downloads) {
        return GameDownload.last(downloads).map(GameDownload::cutscenes).orElse(CutsceneChoice.NONE);
    }

    /** Whether any are to be made. */
    private static boolean wants(GameDownload.Records downloads) {
        return wanted(downloads).makesSmaller();
    }

    private static boolean has(Records records, String word) {
        return ("\n" + records.conversion()).contains("\n" + word + "\n");
    }

    private static Map<String, Failure> failures(Records records) {
        Map<String, Failure> all = new LinkedHashMap<>();
        for (String line : records.conversion().split("\n")) {
            String[] words = line.startsWith(FAILED) ? line.substring(FAILED.length()).split(" ", 3) : new String[0];
            if (words.length == 3 && words[1].matches("[1-9]")) all.put(words[0], new Failure(Integer.parseInt(words[1]), words[2]));
        }
        return all;
    }

    private static String line(String name, Failure failure) {
        return FAILED + name + " " + failure.times() + " " + failure.why() + "\n";
    }

    /** (the download's thread and the Player's yes write it too) */
    private static synchronized void keep(Records records, String state, Map<String, Failure> failures) throws IOException {
        StringBuilder text = new StringBuilder(state.isEmpty() ? "" : state + "\n");
        for (Language language : Language.values()) if (downloads(records, language)) text.append(fromSteam(language)).append('\n');
        if (has(records, METERED_YES) && !state.equals(DONE)) text.append(METERED_YES).append('\n'); // (the yes counts to the end)
        failures.forEach((name, failure) -> text.append(line(name, failure)));
        records.conversion(text.toString());
    }

    // ---- the space

    /** How much has to be free in the game's place before the next file is begun: for the one that takes least. 0 when nothing is left to make. */
    static long needed(Cutscenes there, CutsceneChoice choice) {
        return originals(there, choice).stream().mapToLong(file -> needed(there, file, level(choice, file))).min().orElse(0);
    }

    /** The original gives its room back only once all that is made of it is there. */
    private static long needed(Cutscenes there, Original file, SmallerLevel level) {
        long most = most(there, file, level);
        return most == 0 ? 0 : most + StorageChoice.MARGIN_BYTES;
    }

    /** How large the smaller ones of the file that aren't there yet can come out. */
    private static long most(Cutscenes there, Original file, SmallerLevel level) {
        return level.mostBytes(missing(there, file, level).stream().mapToLong(cutscene -> cutscene.scene().frames()).sum());
    }

    /**
     * How much has to be free before it is begun, for all to be made with those from Steam too: the result as large as it usually comes out, beside
     * it for a moment an original with its own smaller ones as large as they can, of the file that takes most then, and a margin; less what the originals that are
     * there give back first. One in another quality gives its room back when the new one takes its place.
     *
     * <p>Should all come out larger than usual, the look before each file ({@link #needed}) finds that, and the work stops there.
     */
    static long neededWithDownload(Cutscenes there, CutsceneChoice choice) {
        List<Original> toDownload = there.toDownload(choice);
        long back = originals(there, choice).stream().mapToLong(file -> file.bytes() - more(there, file, level(choice, file))).sum();
        long result = toDownload.stream().mapToLong(file -> more(there, file, level(choice, file))).sum();
        long beside = toDownload.stream().mapToLong(file -> file.bytes() + most(there, file, level(choice, file)) - more(there, file, level(choice, file))).max().orElse(0);
        return Math.max(needed(there, choice), result + beside + StorageChoice.MARGIN_BYTES - Math.max(0, back));
    }

    /** How much more the file's smaller ones usually take in the end than now. */
    private static long more(Cutscenes there, Original file, SmallerLevel level) {
        List<Cutscene> missing = missing(there, file, level);
        return Math.max(0, missing.stream().mapToLong(cutscene -> level.usualBytes(cutscene.scene().frames()) - there.smaller().bytes(cutscene)).sum());
    }

    /** What is still to come of an original: a part of it can be there. */
    private static long bytesLeft(Path game, Original file) {
        return Math.max(0, file.bytes() - DepotPlan.part(file.in(game)).toFile().length()); // (0 for none)
    }

    static String noSpace(long needed, long free) {
        return "Making the next cutscenes smaller needs " + StorageChoice.needed(needed) + " free in the game's place, and there are " + StorageChoice.size(free) + ".";
    }

    private static SmallerLevel level(CutsceneChoice choice, Original file) {
        return choice.smaller(file.language());
    }

    /** Those that are there and are to be made smaller. */
    private static List<Original> originals(Cutscenes there, CutsceneChoice choice) {
        List<Original> files = new ArrayList<>();
        there.there().forEach((file, state) -> {
            if (level(choice, file) != null && state == Cutscenes.State.ORIGINAL) files.add(file);
        });
        return files;
    }

    private static List<Cutscene> missing(Cutscenes there, Original file, SmallerLevel level) {
        List<Cutscene> missing = SmallerCutscenes.of(file);
        missing.removeIf(cutscene -> there.smaller().has(cutscene, level));
        return missing;
    }

    // ---- the work

    private final Device device;
    private final Converter converter;
    private final SteamPort steam;
    private final SteamAccount account;
    private final Shown shown;
    private Path game;
    private Cutscenes there;
    private Set<Language> counted; // (the languages of which this run says how far it is: null until it has looked)
    private Progress far = new Progress(Stage.MAKING, null, 0, 0, 0, 0, null, null, false); // (what is there, by the last look)
    private CutsceneDownload download; // (null while there is none)
    private IOException problem; // (why nothing more is downloaded in this run)
    private int lost; // (given up since the last one that was made in this run)
    private boolean told; // (the game's options say that there are smaller ones)

    public CutsceneConversion(Device device, Converter converter, SteamPort steam, SteamAccount account, Shown shown) {
        this.device = device;
        this.converter = converter;
        this.steam = steam;
        this.account = account;
        this.shown = shown;
    }

    /**
     * Does what is left. Which cutscenes couldn't be made is in the record afterwards ({@link #givenUp}).
     *
     * @throws StoppedException when the device said so
     * @throws SteamException when Steam refuses, or can't be reached for a long time, and nothing is there any more to make one from
     * @throws IOException with a sentence for the Player where there is one (GameFilesException): nothing can be made now
     */
    public void run() throws IOException {
        try {
            work();
        } finally {
            if (download != null) download.end();
        }
    }

    private void work() throws IOException {
        boolean tidy = false;
        while (true) {
            if (device.stopped()) throw new StoppedException();
            CutsceneChoice choice = wanted(device.downloads());
            if (!choice.makesSmaller()) return; // (another choice was made meanwhile)
            lookAtTheDownload(); // (before the folder: what it brought is seen there)
            if (waits()) continue;
            game = device.game();
            if (game == null && GameDownload.unfinished(device.downloads()).isPresent()) return; // (the rest of the game comes first, whose page says how that stands)
            if (game == null) throw new GameFilesException("The game's files can't be reached now. Look at Storage in Settings.");
            if (afterShaders(device)) keep(device, "", failures(device)); // (it has begun: from here on it goes on whatever the shaders do)
            there = Cutscenes.look(game);
            if (!tidy) tidy = tidy(choice);
            List<Original> left = originals(there, choice);
            List<Original> toCome = toDownload(device, there, choice);
            List<String> givenUp = givenUp(device);
            for (List<Original> files : Arrays.asList(left, toCome)) {
                files.removeIf(file -> SmallerCutscenes.of(file).stream().anyMatch(cutscene -> givenUp.contains(cutscene.name())));
            }
            count(left, toCome, choice);
            far = far(choice);
            if (left.isEmpty() && toCome.isEmpty()) {
                keep(device, DONE, failures(device));
                return;
            }
            String why = converter.whyNot();
            if (why != null) throw new GameFilesException(why);
            if (download == null && problem == null && left.size() <= 1) download(left, toCome, choice);
            if (left.isEmpty()) {
                if (download == null) throw problem;
                waitForTheDownload();
                continue;
            }
            Original file = thatFits(left, choice);
            SmallerLevel level = level(choice, file);
            List<Cutscene> missing = missing(there, file, level);
            if (missing.isEmpty()) replace(file, level);
            else make(missing.get(0), level);
        }
    }

    /**
     * What another choice left halfway of cutscenes that are there already: the part of an original that is of no use now, or one that was made in
     * another quality and not noted. First, since it can take gigabytes.
     *
     * @return whether that is done; it waits for whatever is in the way
     */
    private boolean tidy(CutsceneChoice choice) throws IOException {
        for (Map.Entry<Original, Cutscenes.State> file : there.there().entrySet()) {
            SmallerLevel level = level(choice, file.getKey());
            if (level == null || !there.smaller().hasAll(file.getKey(), level)) continue;
            boolean done = device.unlessBusy(() -> {
                for (Cutscene cutscene : SmallerCutscenes.of(file.getKey())) SmallerCutscenes.deleteHalfMade(game, cutscene);
                Path part = DepotPlan.part(file.getKey().in(game));
                if (file.getValue() == Cutscenes.State.SMALLER && Files.exists(part)) Folders.deleteFile(part);
            });
            if (!done) return false;
        }
        return true;
    }

    // ---- the originals from Steam

    private void lookAtTheDownload() {
        if (download == null || download.alive()) return;
        problem = download.problem();
        download = null;
    }

    /**
     * Begins with the next original: what is there of one already first, then in the story's order the first that there is room for, beside what
     * the one that is being made still takes. That it gives its own room back isn't counted on: it may fail, and stay.
     *
     * @param left the one that is there, or none
     */
    private void download(List<Original> left, List<Original> toCome, CutsceneChoice choice) throws IOException {
        if (toCome.isEmpty()) return;
        toCome.sort(Comparator.comparing(file -> bytesLeft(game, file) == file.bytes())); // (it keeps the order otherwise)
        long making = left.stream().mapToLong(file -> most(there, file, level(choice, file))).sum();
        long free = device.freeBytes(game);
        long rest = toCome.stream().mapToLong(file -> bytesLeft(game, file)).sum();
        long least = Long.MAX_VALUE;
        for (Original file : toCome) {
            long needed = making + bytesLeft(game, file) + needed(there, file, level(choice, file));
            if (free < 0 || free >= needed) {
                download = new CutsceneDownload(device, steam, account, game, file, rest - bytesLeft(game, file));
                return;
            }
            least = Math.min(least, needed);
        }
        if (left.isEmpty()) throw new GameFilesException("The next original and what is made of it need " + StorageChoice.needed(least)
                + " free in the game's place, and there are " + StorageChoice.size(free) + ". Make some room and try again.");
    }

    private void waitForTheDownload() {
        while (download.alive() && !device.stopped() && device.busy() == null) {
            show(Stage.DOWNLOADING, null, 0);
            device.pause(LOOK_MILLIS);
        }
    }

    /** Whether something is in the way: it was waited for a moment then. */
    private boolean waits() {
        String busy = device.busy();
        if (busy == null && !device.batteryLow()) return false;
        show(busy != null ? Stage.WAITING : Stage.BATTERY, busy, 0);
        device.pause(WAIT_MILLIS);
        return true;
    }

    /** The first in the story's order that there is room for: each one that is done gives room for a larger one. */
    private Original thatFits(List<Original> left, CutsceneChoice choice) throws IOException {
        long free = device.freeBytes(game);
        for (Original file : left) {
            if (free < 0 || free >= needed(there, file, level(choice, file))) return file;
        }
        throw new GameFilesException(noSpace(left.stream().mapToLong(file -> needed(there, file, level(choice, file))).min().orElse(0), free));
    }

    private void make(Cutscene cutscene, SmallerLevel level) throws IOException {
        changesBegin(device);
        show(Stage.MAKING, null, 0);
        // (one that was made and not noted before the end; or one that the Player put there, from Upstream's launcher)
        if (keep(cutscene, cutscene.made(game, level), level.word()) == null) return;
        if (!there.smaller().has(cutscene) && keep(cutscene, cutscene.in(game), SmallerCutscenes.FOUND) == null) return; // (else it is there in another quality)
        if (!deleteHalfMade(cutscene)) return;
        Session session = converter.start(game, cutscene.file().in(game), cutscene.scene().place(), cutscene.made(game, level), level);
        if (session == null) {
            show(Stage.WAITING, "open WhiteRecomp to go on", 0);
            device.pause(WAIT_MILLIS);
            return;
        }
        String why = null;
        boolean ended = false;
        try {
            long at = -1;
            long moved = device.now();
            while (why == null) {
                ended = !session.alive();
                if (ended || device.stopped() || device.busy() != null) break;
                SmallerStatus status = session.status();
                if (status.frame() != at) {
                    at = status.frame();
                    moved = device.now();
                } else if (device.now() - moved > HANG_MILLIS) {
                    why = "the converter stood still";
                }
                show(Stage.MAKING, null, Math.min(status.frame(), cutscene.scene().frames()));
                device.pause(LOOK_MILLIS);
            }
        } finally {
            session.kill();
        }
        if (ended) {
            try {
                why = keep(cutscene, cutscene.made(game, level), level.word());
            } catch (StoppedException e) {
                deleteHalfMade(cutscene); // (as below, though it may be whole: another choice may come now)
                throw e;
            }
            if (why == null) return;
            if (why.isEmpty()) {
                String said = session.status().why();
                why = said.isEmpty() ? "the converter ended by itself" : said;
            }
        }
        if (device.stopped()) {
            deleteHalfMade(cutscene); // (a pause can be long, and it may be large)
            throw new StoppedException();
        }
        // (whatever ended it, it wasn't the cutscene: a game that starts ends the converter too)
        if (why == null || device.busy() != null) return;
        deleteHalfMade(cutscene);
        long free = device.freeBytes(game);
        if (free >= 0 && free < needed(there, cutscene.file(), level)) return; // (somebody else took the room: it is looked at again)
        failed(cutscene, why);
    }

    /** Not while something is in the way: a move of the files has counted them. */
    private boolean deleteHalfMade(Cutscene cutscene) throws IOException {
        return device.unlessBusy(() -> SmallerCutscenes.deleteHalfMade(game, cutscene));
    }

    /**
     * Checks an MP4 that is there, and if it is whole, gives it its name and notes it.
     *
     * @return null when that is done, or has to wait and is done later; else what is wrong with it, empty when there is none
     */
    private String keep(Cutscene cutscene, Path mp4, String level) throws IOException {
        if (!Files.isRegularFile(mp4)) return "";
        SmallerCutscenes.Checked checked;
        try {
            checked = SmallerCutscenes.check(cutscene, mp4, level, n -> {
                if (device.stopped()) throw new StoppedException();
            });
        } catch (Mp4.Bad e) {
            return e.getMessage();
        }
        boolean kept = device.unlessBusy(() -> SmallerCutscenes.put(game, cutscene, mp4, checked));
        if (!kept) return null;
        lost = 0;
        if (!told) told = device.unlessBusy(device::smallerAreThere);
        return null;
    }

    private void failed(Cutscene cutscene, String why) throws IOException {
        int times;
        synchronized (CutsceneConversion.class) {
            Map<String, Failure> failures = failures(device);
            Failure before = failures.get(cutscene.name());
            times = before == null ? 1 : before.times() + 1;
            failures.put(cutscene.name(), new Failure(Math.min(times, 9), why.replace('\n', ' ')));
            keep(device, "", failures);
        }
        if (times >= TRIES && ++lost >= IN_A_ROW) {
            throw new GameFilesException("The cutscenes can't be made smaller now: one after the other failed. The last one said: " + why + ".");
        }
    }

    /** All of its cutscenes are there and noted: its original goes. */
    private void replace(Original file, SmallerLevel level) throws IOException {
        device.flush(); // (a power cut mustn't take back one of them once the original is gone)
        boolean[] gone = {true};
        device.unlessBusy(() -> {
            // (one was taken away meanwhile: it is made again; or the Player wants something else by now)
            if (!Cutscenes.look(game).smaller().hasAll(file, level) || level(wanted(device.downloads()), file) != level) return;
            device.smallerAreThere();
            gone[0] = Cutscenes.putStandIn(game, file);
        });
        if (!gone[0]) failed(SmallerCutscenes.of(file).get(0), "its original doesn't begin as one does");
    }

    private void show(Stage stage, String waitsFor, long framesOfThis) {
        shown.at(new Progress(stage, waitsFor, far.ready(), far.all(), far.frames() + framesOfThis, far.allFrames(),
                download == null ? null : download.far(), problem == null ? null : GameDownload.problem(problem), far.fromAnother()));
    }

    /** Counts those with something left to do, one that is asked for later too; all that are wanted when nothing is. One that was made before this isn't counted again. */
    private void count(List<Original> left, List<Original> toCome, CutsceneChoice choice) {
        Set<Language> languages = EnumSet.noneOf(Language.class);
        for (List<Original> files : Arrays.asList(left, toCome)) files.forEach(file -> languages.add(file.language()));
        if (counted == null) counted = EnumSet.noneOf(Language.class);
        counted.addAll(counted.isEmpty() && languages.isEmpty() ? choice.made().keySet() : languages);
    }

    private Progress far(CutsceneChoice choice) {
        int ready = 0;
        int all = 0;
        long frames = 0;
        long allFrames = 0;
        boolean fromAnother = false;
        for (Map.Entry<Original, Cutscenes.State> file : there.there().entrySet()) {
            SmallerLevel level = level(choice, file.getKey());
            if (level == null || !counted.contains(file.getKey().language())) continue;
            for (Cutscene cutscene : SmallerCutscenes.of(file.getKey())) {
                boolean has = there.smaller().has(cutscene, level);
                fromAnother |= !has && there.smaller().has(cutscene);
                if (!has && file.getValue() != Cutscenes.State.ORIGINAL && !downloads(device, file.getKey().language())) continue; // (nothing is there to make it from)
                all++;
                allFrames += cutscene.scene().frames();
                if (has) ready++;
                if (has) frames += cutscene.scene().frames();
            }
        }
        return new Progress(Stage.MAKING, null, ready, all, frames, allFrames, null, null, fromAnother);
    }
}
