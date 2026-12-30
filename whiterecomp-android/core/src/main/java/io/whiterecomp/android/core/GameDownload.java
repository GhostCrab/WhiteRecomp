// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * The game's download from Steam, and its repair, which is the same over files that are there: from the Player's wish until every
 * file is as Steam has it (DepotPlan, DepotDownloader). The wish is kept in a record, so that a download goes on after the App or
 * the device was closed, unless the Player paused it. A connection that is lost is waited for, and so is the end of a game that
 * runs: nothing is downloaded, and no file changes, meanwhile. Before anything is downloaded over a
 * metered connection, the Player is asked (MeteredQuestion), once Steam has said how much it is.
 *
 * <p>The cutscenes come after everything else, and the game can be played while they do ({@link #onlyCutscenesLeft}).
 *
 * <p>Another choice of cutscenes over a whole game is one too ({@link #change}): what the Player has deleted of them goes first, originals and
 * smaller ones, without Steam, and it is only asked when something has to come from it. Where originals are wanted in place of smaller ones, those
 * of a file go when its original is there, whole, and play until then.
 *
 * <p>A repair reads the smaller ones too, and takes away what isn't as it was when it was made ({@link Device#smallerIsDamaged}): CutsceneConversion
 * makes that again.
 *
 * @param cutscenes which of them are wanted
 */
public record GameDownload(CutsceneChoice cutscenes, State state) {
    public enum State {
        /** To be gone on with by itself. */
        RUNNING,
        /** To be gone on with when the Player says so. */
        PAUSED,
        DONE
    }

    public enum Stage {
        /** Cutscenes are deleted; the total is how many files. */
        DELETING,
        CONNECTING,
        /** The files that are there are read. */
        CHECKING,
        DOWNLOADING,
        /** Steam can't be reached now, and is tried again. */
        WAITING,
        /** What is left would change files under the game that runs: it goes on once that has ended. */
        GAME_RUNS,
        /** The connection is metered and the Player hasn't said yes: it goes on with a yes, or over another connection. The total is what is still to come. */
        METERED
    }

    /** Something done to the game's files or its options that is over in a moment. */
    public interface Change {
        void make() throws IOException;
    }

    /** Where the wish is kept, and which files were found whole since it was made. */
    public interface Records {
        /** As last written; empty when there is none. */
        String download();

        /** Written in one step, whole or not at all. */
        void download(String text) throws IOException;

        String checked();

        /** Adds a line. */
        void addChecked(String line) throws IOException;

        void clearChecked() throws IOException;
    }

    /** The device round the files. */
    public interface Device extends Records {
        GameFiles.Storage storage();

        /** -1 when it isn't known. */
        long freeBytes(Path folder);

        /** What setup's Build, which runs meanwhile, still needs of the same storage; 0 when none is to come or it goes elsewhere. */
        default long bytesForTheBuild() {
            return 0;
        }

        /** Also true from the moment Play starts one. */
        boolean gameRuns();

        /** Makes the change and gives true, or false while a game runs. None starts before the change is made. */
        boolean unlessGameRuns(Change change) throws IOException;

        /** The work has to end as soon as it can; it can go on later. */
        boolean stopped();

        /** Whether the connection there is now may be used for the {@code left} bytes still to come (MeteredQuestion). */
        boolean mayDownload(long left);

        void pause(long millis);

        /** Whatever was written so far is on the storage itself. */
        void flush() throws IOException;

        /**
         * Cutscenes are there: the game is told to play them (OptionsTable.playCutscenes).
         *
         * @param smaller some of them smaller ones
         */
        void cutscenesAreThere(boolean smaller) throws IOException;

        /** A smaller cutscene of that language that was made isn't whole any more, and is about to be taken away: it has to be made again (CutsceneConversion.repair). */
        void smallerIsDamaged(Language language) throws IOException;
    }

    /** Told how far it is, by many threads: bytes read while CHECKING, bytes of the game that are there while DOWNLOADING. */
    public interface Progress {
        void at(Stage stage, long done, long total);
    }

    /** The download as it was last left; empty when none was ever begun. */
    public static Optional<GameDownload> last(Records records) {
        String text = records.download();
        for (State state : State.values()) {
            if (text.contains("state=" + state + "\n")) return Optional.of(new GameDownload(CutsceneChoice.parse(value(text, CUTSCENES)), state));
        }
        return Optional.empty();
    }

    /** One that isn't over. */
    public static Optional<GameDownload> unfinished(Records records) {
        return last(records).filter(d -> d.state() != State.DONE);
    }

    /**
     * The Player wants the game, or wants it repaired, and {@link #run} then does it. Every file that is there is read anew, but
     * for those found whole by a download that isn't over, whose choice of cutscenes this changes. No original is deleted by it.
     */
    public static void begin(Records records, CutsceneChoice cutscenes) throws IOException {
        begin(records, cutscenes, EnumSet.noneOf(Language.class), "");
    }

    /**
     * The Player wants other cutscenes, and {@link #run} then does it. Of a game that is whole nothing else is looked at; a download that
     * isn't over goes on with the new choice.
     *
     * @param delete the languages whose cutscenes go, originals and smaller ones, which the Player has said yes to
     * @param thenAsk the language whose cutscenes the Player is asked about once this is done ({@link #asksAbout}); null for none
     */
    public static void change(Records records, CutsceneChoice cutscenes, Set<Language> delete, Language thenAsk) throws IOException {
        boolean alone = !unfinished(records).isPresent() || !extra(records, ALONE).isEmpty();
        begin(records, cutscenes, delete, (alone ? ALONE + "\n" + ONLY_CUTSCENES + "\n" : "") + (thenAsk == null ? "" : askLater(thenAsk)));
    }

    private static String askLater(Language language) {
        return ASK + CutsceneChoice.names(EnumSet.of(language)) + "\n";
    }

    /**
     * Another choice over a game that is there, for which nothing is downloaded or deleted here: the cutscenes are made smaller
     * (CutsceneConversion). From then on a repair goes by it.
     *
     * @param thenAsk as in {@link #change}; with null, a question that is still due stays so
     * @return false, with nothing changed, while a download isn't over
     */
    static boolean choose(Records records, CutsceneChoice cutscenes, Language thenAsk) throws IOException {
        if (unfinished(records).isPresent()) return false;
        new GameDownload(cutscenes, State.DONE).keep(records, thenAsk == null ? extra(records, ASK) : askLater(thenAsk));
        return true;
    }

    /** The choice in the record, for {@link #chooseAgain}. */
    static String chosen(Records records) {
        return last(records).map(d -> d.cutscenes().text()).orElse(NO_RECORD);
    }

    /** Back to what was chosen before, with nothing left to do: also to no record at all. */
    static void chooseAgain(Records records, String choice) throws IOException {
        if (choice.equals(NO_RECORD)) records.download("");
        else new GameDownload(CutsceneChoice.parse(choice.equals("with") ? "yes" : choice), State.DONE).keep(records, ""); // ("with" and "without": an older App's words)
    }

    private static void begin(Records records, CutsceneChoice cutscenes, Set<Language> delete, String more) throws IOException {
        Optional<GameDownload> now = unfinished(records);
        Set<Language> all = deleting(records); // (what an earlier change hasn't come to goes too, unless it is wanted again)
        all.addAll(delete);
        all.removeAll(cutscenes.originals());
        all.removeIf(cutscenes::wantsSmaller); // (its originals are what the smaller ones are made from, and play until then)
        String kept;
        if (now.isPresent()) {
            CutsceneChoice before = now.get().cutscenes();
            boolean moreThanBefore = !before.originals().containsAll(cutscenes.originals()) || !before.made().keySet().containsAll(cutscenes.made().keySet()); // (the yes was to less)
            kept = extra(records, NOTHING_CHANGED) + (moreThanBefore ? "" : extra(records, METERED_YES)) + (more.contains(ONLY_CUTSCENES) ? "" : extra(records, ONLY_CUTSCENES));
        } else {
            records.clearChecked();
            kept = NOTHING_CHANGED + chosen(records) + "\n";
        }
        new GameDownload(cutscenes, State.RUNNING).keep(records, kept + (all.isEmpty() ? "" : DELETE + CutsceneChoice.names(all) + "\n") + more);
    }

    /** Whether it is about the cutscenes alone, over a game that is whole. */
    public static boolean ofCutscenesAlone(Records records) {
        return unfinished(records).isPresent() && !extra(records, ALONE).isEmpty();
    }

    /**
     * Whether it isn't over and only cutscenes are still to come, so that it is in nobody's way: the game can be played, and whatever reads its other
     * files needn't wait. Kept over a pause and a restart, and put right by each look at the files. False until the first one, for a repair of a game whose download is over.
     */
    public static boolean onlyCutscenesLeft(Records records) {
        return unfinished(records).isPresent() && !extra(records, ONLY_CUTSCENES).isEmpty();
    }

    /** How much of all that is wanted is there, in bytes. */
    public record Far(long done, long total) {}

    /** As it was when it last ended, or when the files were last looked at; empty before that, and once it is done. */
    public static Optional<Far> far(Records records) {
        String[] far = value(records.download(), FAR).split(" ");
        if (far.length != 2 || !unfinished(records).isPresent()) return Optional.empty();
        try {
            return Optional.of(new Far(Long.parseLong(far[0]), Long.parseLong(far[1])));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** The languages whose cutscenes are still to be deleted, which takes no sign-in. */
    public static Set<Language> deleting(Records records) {
        return CutsceneChoice.languages(value(records.download(), DELETE));
    }

    /** The language whose cutscenes the Player is to be asked about, since those of another one were fetched for new voices. */
    public static Optional<Language> asksAbout(Records records) {
        if (unfinished(records).isPresent()) return Optional.empty();
        return CutsceneChoice.languages(value(records.download(), ASK)).stream().findFirst();
    }

    /** The Player has answered that. */
    public static void asked(Records records) throws IOException {
        Optional<GameDownload> last = last(records);
        if (last.isPresent() && asksAbout(records).isPresent()) last.get().keep(records, "");
    }

    /** The Player pauses it, or goes on with it. */
    public static void pause(Records records, boolean paused) throws IOException {
        Optional<GameDownload> now = unfinished(records);
        if (now.isPresent()) new GameDownload(now.get().cutscenes(), paused ? State.PAUSED : State.RUNNING).keep(records, extras(records));
    }

    /**
     * The Player said no to a metered connection, and {@link #run} has ended: everything is as it was before the download was begun
     * or gone on with. One that has changed something, or was paused before, is paused.
     */
    public static void decline(Records records) throws IOException {
        String before = extra(records, NOTHING_CHANGED);
        if (before.isEmpty()) {
            pause(records, true);
            return;
        }
        records.clearChecked();
        chooseAgain(records, value(before, NOTHING_CHANGED));
    }

    /** The Player's yes to a metered connection, for the download that isn't over. */
    public static MeteredQuestion.Kept meteredYes(Records records) {
        return new MeteredQuestion.Kept() {
            @Override
            public boolean yes() {
                return !extra(records, METERED_YES).isEmpty();
            }

            @Override
            public void keepYes() throws IOException {
                Optional<GameDownload> now = unfinished(records);
                if (now.isPresent() && !yes()) now.get().keep(records, extra(records, NOTHING_CHANGED) + extras(records) + METERED_YES + "\n");
            }
        };
    }

    // ---- the record: the choice and the state, and up to seven lines more

    private static final String CUTSCENES = "cutscenes=";
    /** Begun, and nothing changed yet: the choice there was before, which a no to a metered connection goes back to. */
    private static final String NOTHING_CHANGED = "nothing changed since=";
    private static final String NO_RECORD = "none";
    private static final String METERED_YES = "metered=yes";
    private static final String DELETE = "delete=";
    private static final String ALONE = "cutscenes alone=yes";
    private static final String ONLY_CUTSCENES = "only cutscenes left=yes";
    private static final String FAR = "far=";
    /** Stays once it is done, until the Player has answered. */
    private static final String ASK = "then ask about=";

    private void keep(Records records, String more) throws IOException {
        records.download(CUTSCENES + cutscenes.text() + "\nstate=" + state + "\n" + more);
    }

    /** What goes along with it to its end. */
    private static String extras(Records records) {
        return extra(records, DELETE) + extrasButDelete(records);
    }

    private static String extrasButDelete(Records records) {
        return extra(records, METERED_YES) + extra(records, ALONE) + extra(records, ASK) + extra(records, ONLY_CUTSCENES) + extra(records, FAR);
    }

    /** Writes one of those lines anew, only where it changes; empty takes it away. */
    private static void rewrite(Records records, String start, String line) throws IOException {
        Optional<GameDownload> now = unfinished(records);
        if (now.isPresent() && !extra(records, start).equals(line)) now.get().keep(records, (extra(records, NOTHING_CHANGED) + extras(records)).replace(extra(records, start), "") + line);
    }

    private static void onlyCutscenesLeft(Records records, boolean only) throws IOException {
        rewrite(records, ONLY_CUTSCENES, only ? ONLY_CUTSCENES + "\n" : "");
    }

    private static void far(Records records, long done, long total) throws IOException {
        rewrite(records, FAR, FAR + done + " " + total + "\n");
    }

    /** The whole line that starts so; empty when there is none. */
    private static String extra(Records records, String start) {
        return line(records.download(), start);
    }

    private static String line(String text, String start) {
        for (String line : text.split("\n")) {
            if (line.startsWith(start)) return line + "\n";
        }
        return "";
    }

    private static String value(String text, String start) {
        String line = line(text, start);
        return line.isEmpty() ? "" : line.substring(start.length(), line.length() - 1);
    }

    /** From here on a no only pauses it. */
    private static void changesBegin(Records records) throws IOException {
        Optional<GameDownload> now = unfinished(records);
        if (now.isPresent() && !extra(records, NOTHING_CHANGED).isEmpty()) now.get().keep(records, extras(records));
    }

    /**
     * Does what is left of the download that was begun.
     *
     * @throws StoppedException when the device said so
     * @throws SteamException when Steam refuses, or can't be reached for a long time
     * @throws IOException for the storage, with a sentence for the Player where there is one (GameFilesException)
     */
    public static void run(Device device, SteamPort steam, SteamAccount account, Progress progress) throws IOException {
        long[] far = {0, 0};
        try {
            run(device, steam, account, progress, far);
        } catch (IOException e) {
            try {
                if (far[1] > 0) far(device, far[0], far[1]);
            } catch (IOException full) {
                e.addSuppressed(full); // (it is only for the Player to see)
            }
            throw e;
        }
    }

    private static void run(Device device, SteamPort steam, SteamAccount account, Progress told, long[] far) throws IOException {
        Progress progress = (stage, done, total) -> {
            if (stage == Stage.DOWNLOADING) {
                synchronized (far) {
                    far[0] = total == far[1] ? Math.max(far[0], done) : done;
                    far[1] = total;
                }
            }
            told.at(stage, done, total);
        };
        GameDownload wish = unfinished(device).orElseThrow(StoppedException::new);
        Told game = new Told(device);
        boolean more = wish.delete(device, progress);
        wish.checkSmaller(device, progress);
        if (more) DepotRounds.run(files(device), progress, shown -> wish.once(device, steam, account, shown, game));
        Path folder = folder(device);
        // (originals that were there already, or that got their place just before an end)
        for (Cutscenes.Original file : Cutscenes.ALL) {
            while (!device.unlessGameRuns(() -> wish.originalIsThere(folder, file))) waitForTheGamesEnd(device, progress);
        }
        // (stand-ins that were there already may be of an App that wrote no index)
        while (!device.unlessGameRuns(() -> CutsceneIndex.completeAll(folder))) waitForTheGamesEnd(device, progress);
        Cutscenes there = Cutscenes.look(folder);
        if (!there.present().isEmpty() || there.anySmaller()) {
            while (!device.unlessGameRuns(() -> game.plays(there.anySmaller()))) waitForTheGamesEnd(device, progress);
        }
        device.clearChecked(); // (the next repair reads everything)
        new GameDownload(wish.cutscenes(), State.DONE).keep(device, extra(device, ASK));
    }

    /** What the game was told of its cutscenes in this run: once is enough, unless it is something else. */
    private static final class Told {
        private final Device device;
        private Boolean smaller;

        Told(Device device) {
            this.device = device;
        }

        /** Not while a game runs, as {@link Device#cutscenesAreThere}. */
        void plays(boolean smaller) throws IOException {
            if (this.smaller != null && this.smaller == smaller) return;
            device.cutscenesAreThere(smaller);
            this.smaller = smaller;
        }
    }

    /** That it plays the cutscenes that are there. (the game's own process writes its options while it runs) */
    private static void tellTheGame(Device device, Progress progress, boolean smaller) throws IOException {
        while (!device.unlessGameRuns(() -> device.cutscenesAreThere(smaller))) waitForTheGamesEnd(device, progress);
    }

    /** The original of that file plays from here on, where originals are wanted: its smaller ones have had their time. */
    private void originalIsThere(Path folder, Cutscenes.Original file) throws IOException {
        if (cutscenes.originals().contains(file.language()) && Cutscenes.isThere(folder, file)) SmallerCutscenes.delete(folder, file);
    }

    /**
     * Reads the smaller cutscenes, for a repair: one that isn't as it was noted is taken away, so that nothing damaged plays. One without a note
     * that is whole gets one, so that nothing is downloaded for it.
     */
    private void checkSmaller(Device device, Progress progress) throws IOException {
        if (!cutscenes.wantsSmaller() || alone(device)) return;
        Path folder = folder(device);
        SmallerCutscenes there = SmallerCutscenes.look(folder);
        List<SmallerCutscenes.Cutscene> all = there.toCheck();
        all.removeIf(cutscene -> !cutscenes.wantsSmaller(cutscene.file().language()));
        long total = all.stream().mapToLong(cutscene -> cutscene.in(folder).toFile().length()).sum();
        long[] read = {0};
        Set<String> checked = new HashSet<>(Arrays.asList(device.checked().split("\n")));
        for (SmallerCutscenes.Cutscene cutscene : all) {
            if (device.stopped()) throw new StoppedException();
            Path mp4 = cutscene.in(folder);
            String line = "smaller " + mp4.toFile().length() + " " + mp4.toFile().lastModified() + " " + mp4;
            if (there.isNoted(cutscene) && checked.contains(line)) {
                read[0] += mp4.toFile().length();
                continue;
            }
            Sha1.Read far = n -> {
                if (device.stopped()) throw new StoppedException();
                read[0] += n;
                progress.at(Stage.CHECKING, Math.min(read[0], total), total);
            };
            if (!there.isNoted(cutscene)) {
                SmallerCutscenes.Checked found;
                try {
                    found = SmallerCutscenes.check(cutscene, mp4, SmallerCutscenes.FOUND, far);
                } catch (Mp4.Bad e) {
                    continue; // (whoever put it there: it isn't ours)
                }
                while (!device.unlessGameRuns(() -> SmallerCutscenes.put(folder, cutscene, mp4, found))) waitForTheGamesEnd(device, progress);
            } else if (there.damaged(cutscene, far)) {
                changesBegin(device);
                device.smallerIsDamaged(cutscene.file().language()); // (first: cut short after it, nothing is found to do)
                while (!device.unlessGameRuns(() -> SmallerCutscenes.forget(folder, cutscene))) waitForTheGamesEnd(device, progress);
            } else {
                device.addChecked(line);
            }
        }
    }

    /**
     * Deletes the cutscenes that the Player wants gone, each in one step and none under a running game.
     *
     * @return whether anything is left that takes Steam
     */
    private boolean delete(Device device, Progress progress) throws IOException {
        Set<Language> delete = deleting(device);
        boolean alone = alone(device);
        if (delete.isEmpty() && !alone) return true;
        Path folder = folder(device);
        if (!delete.isEmpty()) {
            changesBegin(device);
            Cutscenes there = Cutscenes.look(folder);
            Set<Language> stay = there.present();
            stay.removeAll(delete);
            // (first: beside a stand-in the game plays whole ones only when told, and this may be cut short)
            if (!stay.isEmpty()) tellTheGame(device, progress, there.anySmaller());
            List<Cutscenes.Original> all = Cutscenes.ALL.stream().filter(file -> delete.contains(file.language())).collect(Collectors.toList());
            boolean[] gone = {true};
            for (int i = 0; i < all.size(); i++) {
                if (device.stopped()) throw new StoppedException();
                progress.at(Stage.DELETING, i, all.size());
                Cutscenes.Original file = all.get(i);
                while (!device.unlessGameRuns(() -> {
                    gone[0] &= Cutscenes.putStandIn(folder, file);
                    SmallerCutscenes.delete(folder, file);
                })) waitForTheGamesEnd(device, progress);
            }
            if (!gone[0]) return true; // (the plan sees to those)
            // (what a PC had sent of one that isn't whole, unless it may be one of the other language's, which is wanted)
            while (!cutscenes.wantsSmaller() && !device.unlessGameRuns(() -> PcCutscenes.discard(folder))) waitForTheGamesEnd(device, progress);
            device.flush();
            keep(device, extrasButDelete(device));
        }
        return !alone || !cutscenes.originals().stream().allMatch(Cutscenes.look(folder)::complete);
    }

    /** A game that lacks more than cutscenes by now is made whole all the same. */
    private static boolean alone(Device device) {
        return ofCutscenesAlone(device) && GameFiles.look(device.storage()).state() == GameFiles.State.THERE;
    }

    private static Path folder(Device device) throws GameFilesException {
        GameFiles game = GameFiles.look(device.storage());
        if (!game.state().placed()) throw new GameFilesException("The game's place can't be reached now. Look at Storage in Settings.");
        return Paths.get(game.folder());
    }

    private static void waitForTheGamesEnd(Device device, Progress progress) throws IOException {
        DepotRounds.waitForTheGamesEnd(files(device), progress);
    }

    private void once(Device device, SteamPort steam, SteamAccount account, Progress progress, Told game) throws IOException {
        if (device.stopped()) throw new StoppedException();
        Path folder = folder(device);
        progress.at(Stage.CONNECTING, 0, 0);
        try (SteamPort.Connection connection = account.open(steam);
                SteamPort.Depot depot = connection.depot(SteamAccount.APP, SteamAccount.DEPOT)) {
            List<DepotFile> files = depot.files();
            Checked checked = new Checked(device);
            DepotPlan.Wanted wanted = new DepotPlan.Wanted(cutscenes, deleting(device), alone(device));
            long toRead = DepotPlan.toRead(files, folder, wanted, checked);
            long[] read = {0};
            progress.at(Stage.CHECKING, 0, toRead);
            DepotPlan plan = DepotPlan.make(files, folder, wanted, checked, n -> {
                if (device.stopped()) throw new StoppedException();
                read[0] += n;
                progress.at(Stage.CHECKING, Math.min(read[0], toRead), toRead);
            });
            onlyCutscenesLeft(device, plan.cutscenesAlone());
            far(device, plan.total() - plan.need(), plan.total());
            AtomicLong there = new AtomicLong();
            new DepotDownloader(depot, folder, files(device, new Placed() {
                /** (an App before this told the game at the very end alone, and may have been cut short with some of them there. Under a game this waits for the next one) */
                @Override
                public void begins() throws IOException {
                    Cutscenes now = Cutscenes.look(folder);
                    if (!now.present().isEmpty()) device.unlessGameRuns(() -> game.plays(now.anySmaller()));
                }

                /** (beside a stand-in the game plays whole ones only when told, and it can be played before the last is there) */
                @Override
                public void placing(DepotFile file) throws IOException {
                    if (Cutscenes.is(file)) game.plays(Cutscenes.look(folder).anySmaller());
                }

                @Override
                public void placed(DepotFile file) throws IOException {
                    boolean program = file.name().equalsIgnoreCase(GameFiles.PROGRAM);
                    if (program && plan.bringsCutscenes()) onlyCutscenesLeft(device, true);
                    if (program || Cutscenes.is(file)) far(device, there.get(), plan.total()); // (for an end that nothing announces)
                    Optional<Cutscenes.Original> original = Cutscenes.named(file);
                    if (original.isPresent()) originalIsThere(folder, original.get());
                }
            }), checked, (done, total) -> {
                there.accumulateAndGet(done, Math::max);
                progress.at(Stage.DOWNLOADING, done, total);
            }).run(plan);
        }
    }

    private interface Placed {
        default void begins() throws IOException {}

        default void placing(DepotFile file) throws IOException {}

        default void placed(DepotFile file) throws IOException {}
    }

    private static DepotDownloader.Device files(Device device) {
        return files(device, new Placed() {});
    }

    private static DepotDownloader.Device files(Device device, Placed placed) {
        return new DepotDownloader.Device() {
            @Override
            public void placing(DepotFile file) throws IOException {
                placed.placing(file);
            }

            @Override
            public void placed(DepotFile file) throws IOException {
                placed.placed(file);
            }

            @Override
            public long freeBytes(Path folder) {
                return device.freeBytes(folder);
            }

            @Override
            public long bytesForTheBuild() {
                return device.bytesForTheBuild();
            }

            @Override
            public boolean gameRuns() {
                return device.gameRuns();
            }

            @Override
            public boolean unlessGameRuns(Change change) throws IOException {
                return device.unlessGameRuns(change);
            }

            @Override
            public void write(Change change) throws IOException {
                change.make(); // (a game that starts meanwhile waits for none of them, and nothing else touches these files: DownloadService)
            }

            @Override
            public boolean stopped() {
                return device.stopped();
            }

            @Override
            public boolean mayDownload(long left) {
                return device.mayDownload(left);
            }

            @Override
            public void changesBegin() throws IOException {
                GameDownload.changesBegin(device);
                placed.begins();
            }

            @Override
            public void pause(long millis) {
                device.pause(millis);
            }

            @Override
            public void flush() throws IOException {
                device.flush();
            }
        };
    }

    /** What the Player is told of a run that ended early. */
    public static String problem(IOException e) {
        if (e instanceof SteamException) return ((SteamException) e).text();
        // (what Android says about a file only makes sense with a word about it)
        return e instanceof GameFilesException ? e.getMessage() : "A file of the game couldn't be written: " + e.getMessage();
    }

    /** By path, size and time of the last change, so that a file changed since is read again. */
    private static final class Checked implements DepotPlan.Checked {
        private final Records records;
        private final Set<String> lines = new HashSet<>();

        Checked(Records records) {
            this.records = records;
            for (String line : records.checked().split("\n")) lines.add(line);
        }

        private static String line(DepotFile file, Path there) throws IOException {
            return file.sha1() + " " + file.size() + " " + Files.getLastModifiedTime(there).toMillis() / 1000 + " " + there;
        }

        @Override
        public boolean has(DepotFile file, Path there) throws IOException {
            return lines.contains(line(file, there));
        }

        @Override
        public void add(DepotFile file, Path there) throws IOException {
            String line = line(file, there);
            if (lines.add(line)) records.addChecked(line);
        }
    }
}
