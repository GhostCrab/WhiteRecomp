// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.fetch.StoppedException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Makes the English cutscenes smaller that are there as originals, file by file: each cutscene of a file is made by the converter (the game's own
 * library, in a process of its own), checked and noted (SmallerCutscenes), and only when all of them are does the file's stand-in take the
 * original's place. Until then what isn't made plays from the original, so the game can be played at any time.
 *
 * <p>That they are wanted, and in which quality, is the choice in the download's record (CutsceneChoice). What is left to do is looked up in the
 * game's folder each time, so there is nothing to go wrong between a record of the work and the work: one that ends at any moment goes on with
 * the next {@link #run}, and what it costs is the cutscene that was being made. The record here says only whether the Player paused it, whether
 * it is over, and which cutscenes failed.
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

    public enum Stage { MAKING, WAITING, BATTERY }

    /**
     * How far it is.
     *
     * @param waitsFor while WAITING
     * @param ready how many cutscenes are smaller of {@code all} that are or will be
     * @param frames of all of those together that are made, of {@code allFrames}
     */
    public record Progress(Stage stage, String waitsFor, int ready, int all, long frames, long allFrames) {
        public int percent() {
            return allFrames <= 0 ? 0 : (int) (frames * 100 / allFrames);
        }

        /** What is being done, in a line for the Player. */
        public String line() {
            switch (stage) {
                case WAITING: return "Waits: " + waitsFor + ".";
                case BATTERY: return "Paused: the battery is low. It goes on once a charger is plugged in.";
                default: return ready + " of " + all + " cutscenes are smaller";
            }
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

    // ---- the record: "paused", "done", and "failed=NAME TIMES WHY" for each cutscene that did

    private static final String PAUSED = "paused";
    private static final String DONE = "done";
    private static final String FAILED = "failed=";

    /**
     * The Player wants the cutscenes smaller, by the choice given, and {@link #run} then does it.
     *
     * @return false, with nothing changed, while a download isn't over
     */
    public static boolean begin(Records records, GameDownload.Records downloads, CutsceneChoice choice) throws IOException {
        if (GameDownload.unfinished(downloads).isPresent()) return false;
        records.conversion(""); // (first: without the choice it says nothing)
        return GameDownload.choose(downloads, choice);
    }

    /** Whether {@link #run} has something to go on with by itself. Reads no more than the two records. */
    public static boolean goesOn(Records records, GameDownload.Records downloads) {
        return wants(downloads) != null && !has(records, PAUSED) && !has(records, DONE);
    }

    public static boolean paused(Records records) {
        return has(records, PAUSED);
    }

    /** The Player pauses it, or goes on with it. */
    public static void pause(Records records, boolean paused) throws IOException {
        keep(records, paused ? PAUSED : "", failures(records));
    }

    /** The Player wants those tried again that failed. */
    public static void again(Records records) throws IOException {
        records.conversion("");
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

    private static SmallerLevel wants(GameDownload.Records downloads) {
        return GameDownload.last(downloads).map(d -> d.cutscenes().smaller()).orElse(null);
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

    private static void keep(Records records, String state, Map<String, Failure> failures) throws IOException {
        StringBuilder text = new StringBuilder(state.isEmpty() ? "" : state + "\n");
        failures.forEach((name, failure) -> text.append(FAILED).append(name).append(' ').append(failure.times()).append(' ').append(failure.why()).append('\n'));
        records.conversion(text.toString());
    }

    // ---- the space

    /** How much has to be free in the game's place before the next file is begun: for the one that takes least. 0 when nothing is left to make. */
    static long needed(Cutscenes there, SmallerLevel level) {
        return originals(there).stream().mapToLong(file -> needed(there, file, level)).min().orElse(0);
    }

    /** The original gives its room back only once all that is made of it is there. */
    private static long needed(Cutscenes there, Original file, SmallerLevel level) {
        long frames = missing(there, file).stream().mapToLong(cutscene -> cutscene.scene().frames()).sum();
        return frames == 0 ? 0 : level.mostBytes(frames) + StorageChoice.MARGIN_BYTES;
    }

    static String noSpace(long needed, long free) {
        return "Making the next cutscenes smaller needs " + StorageChoice.sizeRoundedUp(needed) + " free in the game's place, and there are " + StorageChoice.size(free) + ".";
    }

    private static List<Original> originals(Cutscenes there) {
        List<Original> files = new ArrayList<>();
        there.there().forEach((file, state) -> {
            if (file.language() == SmallerCutscenes.LANGUAGE && state == Cutscenes.State.ORIGINAL) files.add(file);
        });
        return files;
    }

    private static List<Cutscene> missing(Cutscenes there, Original file) {
        List<Cutscene> missing = SmallerCutscenes.of(file);
        missing.removeIf(there.smaller()::has);
        return missing;
    }

    // ---- the work

    private final Device device;
    private final Converter converter;
    private final Shown shown;
    private Path game;
    private Cutscenes there;
    private Progress far = new Progress(Stage.MAKING, null, 0, 0, 0, 0); // (what is there, by the last look)
    private int lost; // (given up since the last one that was made in this run)
    private boolean told; // (the game's options say that there are smaller ones)

    public CutsceneConversion(Device device, Converter converter, Shown shown) {
        this.device = device;
        this.converter = converter;
        this.shown = shown;
    }

    /**
     * Does what is left. Which cutscenes couldn't be made is in the record afterwards ({@link #givenUp}).
     *
     * @throws StoppedException when the device said so
     * @throws IOException with a sentence for the Player where there is one (GameFilesException): nothing can be made now
     */
    public void run() throws IOException {
        while (true) {
            if (device.stopped()) throw new StoppedException();
            SmallerLevel level = wants(device.downloads());
            if (level == null) return; // (another choice was made meanwhile)
            if (waits()) continue;
            game = device.game();
            if (game == null) throw new GameFilesException("The game's files can't be reached now. Look at Storage in Settings.");
            there = Cutscenes.look(game);
            far = far(there);
            List<Original> left = originals(there);
            List<String> givenUp = givenUp(device);
            left.removeIf(file -> SmallerCutscenes.of(file).stream().anyMatch(cutscene -> givenUp.contains(cutscene.name())));
            if (left.isEmpty()) {
                keep(device, DONE, failures(device));
                return;
            }
            String why = converter.whyNot();
            if (why != null) throw new GameFilesException(why);
            Original file = thatFits(left, level);
            List<Cutscene> missing = missing(there, file);
            if (missing.isEmpty()) replace(file);
            else make(missing.get(0), level);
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
    private Original thatFits(List<Original> left, SmallerLevel level) throws IOException {
        long free = device.freeBytes(game);
        for (Original file : left) {
            if (free < 0 || free >= needed(there, file, level)) return file;
        }
        throw new GameFilesException(noSpace(left.stream().mapToLong(file -> needed(there, file, level)).min().orElse(0), free));
    }

    private void make(Cutscene cutscene, SmallerLevel level) throws IOException {
        show(Stage.MAKING, null, 0);
        // (one that was made and not noted before the end; or one that the Player put there, from Upstream's launcher)
        if (keep(cutscene, cutscene.made(game), level.word()) == null || keep(cutscene, cutscene.in(game), SmallerCutscenes.FOUND) == null) return;
        if (!deleteHalfMade(cutscene)) return;
        Session session = converter.start(game, cutscene.file().in(game), cutscene.scene().place(), cutscene.made(game), level);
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
            why = keep(cutscene, cutscene.made(game), level.word());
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
        Map<String, Failure> failures = failures(device);
        Failure before = failures.get(cutscene.name());
        int times = before == null ? 1 : before.times() + 1;
        failures.put(cutscene.name(), new Failure(Math.min(times, 9), why.replace('\n', ' ')));
        keep(device, "", failures);
        if (times >= TRIES && ++lost >= IN_A_ROW) {
            throw new GameFilesException("The cutscenes can't be made smaller now: one after the other failed. The last one said: " + why + ".");
        }
    }

    /** All of its cutscenes are there and noted: its original goes. */
    private void replace(Original file) throws IOException {
        device.flush(); // (a power cut mustn't take back one of them once the original is gone)
        boolean[] gone = {true};
        device.unlessBusy(() -> {
            if (!Cutscenes.look(game).smaller().hasAll(file)) return; // (one was taken away meanwhile: it is made again)
            device.smallerAreThere();
            gone[0] = Cutscenes.putStandIn(game, file);
        });
        if (!gone[0]) failed(SmallerCutscenes.of(file).get(0), "its original doesn't begin as one does");
    }

    private void show(Stage stage, String waitsFor, long framesOfThis) {
        shown.at(new Progress(stage, waitsFor, far.ready(), far.all(), far.frames() + framesOfThis, far.allFrames()));
    }

    private static Progress far(Cutscenes there) {
        int ready = 0;
        int all = 0;
        long frames = 0;
        long allFrames = 0;
        for (Map.Entry<Original, Cutscenes.State> file : there.there().entrySet()) {
            if (file.getKey().language() != SmallerCutscenes.LANGUAGE) continue;
            for (Cutscene cutscene : SmallerCutscenes.of(file.getKey())) {
                boolean has = there.smaller().has(cutscene);
                if (!has && file.getValue() != Cutscenes.State.ORIGINAL) continue; // (nothing is there to make it from)
                all++;
                allFrames += cutscene.scene().frames();
                if (has) ready++;
                if (has) frames += cutscene.scene().frames();
            }
        }
        return new Progress(Stage.MAKING, null, ready, all, frames, allFrames);
    }
}
