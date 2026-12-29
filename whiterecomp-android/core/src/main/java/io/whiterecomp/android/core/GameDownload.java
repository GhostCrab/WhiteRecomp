// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The game's download from Steam, and its repair, which is the same over files that are there: from the Player's wish until every
 * file is as Steam has it (DepotPlan, DepotDownloader). The wish is kept in a record, so that a download goes on after the App or
 * the device was closed, unless the Player paused it. A connection that is lost is waited for, and so is the end of a game that
 * runs: nothing is downloaded, and no file changes, meanwhile. Before anything is downloaded over a
 * metered connection, the Player is asked (MeteredQuestion), once Steam has said how much it is.
 *
 * <p>Another choice of cutscenes over a whole game is one too ({@link #change}): the originals that the Player has deleted go first, without
 * Steam, and it is only asked when something has to come from it.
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
    }

    /** Told how far it is, by many threads: bytes read while CHECKING, bytes of the game that are there while DOWNLOADING. */
    public interface Progress {
        void at(Stage stage, long done, long total);
    }

    private static final long RETRY_MILLIS = 30_000;
    /** How often in a row it is tried again without a single new byte. */
    static final int ROUNDS = 40;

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
     * @param delete the languages whose originals go, which the Player has said yes to
     * @param thenAsk the language whose originals the Player is asked about once this is done ({@link #asksAbout}); null for none
     */
    public static void change(Records records, CutsceneChoice cutscenes, Set<Language> delete, Language thenAsk) throws IOException {
        boolean alone = !unfinished(records).isPresent() || !extra(records, ALONE).isEmpty();
        begin(records, cutscenes, delete, (alone ? ALONE + "\n" : "") + (thenAsk == null ? "" : ASK + CutsceneChoice.names(EnumSet.of(thenAsk)) + "\n"));
    }

    /**
     * Another choice over a game that is there, for which nothing is downloaded or deleted here: the cutscenes are made smaller
     * (CutsceneConversion). From then on a repair goes by it.
     *
     * @return false, with nothing changed, while a download isn't over
     */
    static boolean choose(Records records, CutsceneChoice cutscenes) throws IOException {
        if (unfinished(records).isPresent()) return false;
        new GameDownload(cutscenes, State.DONE).keep(records, "");
        return true;
    }

    private static void begin(Records records, CutsceneChoice cutscenes, Set<Language> delete, String more) throws IOException {
        Optional<GameDownload> before = last(records);
        Optional<GameDownload> now = unfinished(records);
        Set<Language> all = deleting(records); // (what an earlier change hasn't come to goes too, unless it is wanted again)
        all.addAll(delete);
        all.removeAll(cutscenes.originals());
        String kept;
        if (now.isPresent()) {
            boolean moreThanBefore = !now.get().cutscenes().originals().containsAll(cutscenes.originals()); // (the yes was to less)
            kept = extra(records, NOTHING_CHANGED) + (moreThanBefore ? "" : extra(records, METERED_YES));
        } else {
            records.clearChecked();
            kept = NOTHING_CHANGED + before.map(d -> d.cutscenes().text()).orElse(NO_RECORD) + "\n";
        }
        new GameDownload(cutscenes, State.RUNNING).keep(records, kept + (all.isEmpty() ? "" : DELETE + CutsceneChoice.names(all) + "\n") + more);
    }

    /** Whether it is about the cutscenes alone, over a game that is whole. */
    public static boolean ofCutscenesAlone(Records records) {
        return unfinished(records).isPresent() && !extra(records, ALONE).isEmpty();
    }

    /** The languages whose originals are still to be deleted, which takes no sign-in. */
    public static Set<Language> deleting(Records records) {
        return CutsceneChoice.languages(value(records.download(), DELETE));
    }

    /** The language whose originals the Player is to be asked about, since those of another one were fetched for new voices. */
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
        String choice = value(before, NOTHING_CHANGED);
        if (choice.equals(NO_RECORD)) records.download("");
        else new GameDownload(CutsceneChoice.parse(choice.equals("with") ? "yes" : choice), State.DONE).keep(records, ""); // ("with" and "without": an older App's words)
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

    // ---- the record: the choice and the state, and up to five lines more

    private static final String CUTSCENES = "cutscenes=";
    /** Begun, and nothing changed yet: the choice there was before, which a no to a metered connection goes back to. */
    private static final String NOTHING_CHANGED = "nothing changed since=";
    private static final String NO_RECORD = "none";
    private static final String METERED_YES = "metered=yes";
    private static final String DELETE = "delete=";
    private static final String ALONE = "cutscenes alone=yes";
    /** Stays once it is done, until the Player has answered. */
    private static final String ASK = "then ask about=";

    private void keep(Records records, String more) throws IOException {
        records.download(CUTSCENES + cutscenes.text() + "\nstate=" + state + "\n" + more);
    }

    /** What goes along with it to its end. */
    private static String extras(Records records) {
        return extra(records, METERED_YES) + extra(records, DELETE) + extra(records, ALONE) + extra(records, ASK);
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
        GameDownload wish = unfinished(device).orElseThrow(StoppedException::new);
        boolean more = wish.delete(device, progress);
        long[] most = {-1};
        for (int round = 1; more; round++) {
            long before = most[0];
            try {
                wish.once(device, steam, account, (stage, done, total) -> {
                    if (stage == Stage.DOWNLOADING) {
                        synchronized (most) {
                            most[0] = Math.max(most[0], done);
                        }
                    }
                    progress.at(stage, done, total);
                });
                break;
            } catch (DepotDownloader.GameRunsException e) {
                waitForTheGamesEnd(device, progress); // (with no connection open: a game can take hours)
                round = 0;
            } catch (DepotDownloader.MeteredException e) { // (it asks with no connection open, like the wait for a game's end)
                while (!device.mayDownload(e.left)) {
                    progress.at(Stage.METERED, 0, e.left);
                    DepotDownloader.waitFor(files(device), 1000);
                }
                round = 0;
            } catch (SteamException e) {
                if (e.kind() != SteamException.Kind.NO_CONNECTION) throw e;
                if (most[0] > before && before >= 0) round = 1;
                if (round == ROUNDS) throw e;
                progress.at(Stage.WAITING, 0, 0);
                DepotDownloader.waitFor(files(device), RETRY_MILLIS);
            }
        }
        Path folder = folder(device);
        // (stand-ins that were there already may be of an App that wrote no index)
        while (!device.unlessGameRuns(() -> CutsceneIndex.completeAll(folder))) waitForTheGamesEnd(device, progress);
        Cutscenes there = Cutscenes.look(folder);
        if (!there.present().isEmpty() || there.anySmaller()) tellTheGame(device, progress, there.anySmaller());
        device.clearChecked(); // (the next repair reads everything)
        new GameDownload(wish.cutscenes(), State.DONE).keep(device, extra(device, ASK));
    }

    /** That it plays the cutscenes that are there. (the game's own process writes its options while it runs) */
    private static void tellTheGame(Device device, Progress progress, boolean smaller) throws IOException {
        while (!device.unlessGameRuns(() -> device.cutscenesAreThere(smaller))) waitForTheGamesEnd(device, progress);
    }

    /**
     * Deletes the originals that the Player wants gone, each in one step and none under a running game.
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
                while (!device.unlessGameRuns(() -> gone[0] &= Cutscenes.putStandIn(folder, file))) waitForTheGamesEnd(device, progress);
            }
            if (!gone[0]) return true; // (the plan sees to those)
            device.flush();
            keep(device, extra(device, METERED_YES) + extra(device, ALONE) + extra(device, ASK));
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

    private static void waitForTheGamesEnd(Device device, Progress progress) throws StoppedException {
        progress.at(Stage.GAME_RUNS, 0, 0);
        while (device.gameRuns()) DepotDownloader.waitFor(files(device), 1000);
    }

    private void once(Device device, SteamPort steam, SteamAccount account, Progress progress) throws IOException {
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
            new DepotDownloader(depot, folder, files(device), checked, (done, total) -> progress.at(Stage.DOWNLOADING, done, total)).run(plan);
        }
    }

    private static DepotDownloader.Device files(Device device) {
        return new DepotDownloader.Device() {
            @Override
            public long freeBytes(Path folder) {
                return device.freeBytes(folder);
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
