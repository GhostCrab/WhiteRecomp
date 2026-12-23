// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The game's download from Steam, and its repair, which is the same over files that are there: from the Player's wish until every
 * file is as Steam has it (DepotPlan, DepotDownloader). The wish is kept in a record, so that a download goes on after the App or
 * the device was closed, unless the Player paused it. A connection that is lost is waited for, and so is the end of a game that
 * runs: its files don't change under it. Only cutscenes go on meanwhile (DepotDownloader). Before anything is downloaded over a
 * metered connection, the Player is asked (MeteredQuestion), once Steam has said how much it is.
 *
 * @param cutscenes they are wanted whole
 */
public record GameDownload(boolean cutscenes, State state) {
    public enum State {
        /** To be gone on with by itself. */
        RUNNING,
        /** To be gone on with when the Player says so. */
        PAUSED,
        DONE
    }

    public enum Stage {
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

        /** Whole cutscenes are there: the game is told to play them (OptionsTable.playWholeCutscenes). */
        void cutscenesAreThere() throws IOException;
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
            if (text.contains("state=" + state + "\n")) return Optional.of(new GameDownload(text.contains(WITH_CUTSCENES), state));
        }
        return Optional.empty();
    }

    /** One that isn't over. */
    public static Optional<GameDownload> unfinished(Records records) {
        return last(records).filter(d -> d.state() != State.DONE);
    }

    /**
     * The Player wants the game, or wants it repaired, and {@link #run} then does it. Every file that is there is read anew, but
     * for those found whole by a download that isn't over, whose choice of cutscenes this changes.
     */
    public static void begin(Records records, boolean cutscenes) throws IOException {
        Optional<GameDownload> before = last(records);
        Optional<GameDownload> now = unfinished(records);
        String more;
        if (now.isPresent()) {
            more = cutscenes && !now.get().cutscenes() ? extra(records, NOTHING_CHANGED) : extras(records); // (the yes was to less)
        } else {
            records.clearChecked();
            more = NOTHING_CHANGED + (before.isPresent() ? before.get().cutscenes() ? "with\n" : "without\n" : "none\n");
        }
        new GameDownload(cutscenes, State.RUNNING).keep(records, more);
    }

    /** The Player pauses it, or goes on with it. */
    public static void pause(Records records, boolean paused) throws IOException {
        Optional<GameDownload> now = unfinished(records);
        if (now.isPresent()) new GameDownload(now.get().cutscenes(), paused ? State.PAUSED : State.RUNNING).keep(records, extra(records, METERED_YES));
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
        if (before.endsWith("=none\n")) records.download("");
        else new GameDownload(before.endsWith("=with\n"), State.DONE).keep(records, "");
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
                if (now.isPresent() && !yes()) now.get().keep(records, extras(records) + METERED_YES + "\n");
            }
        };
    }

    // ---- the record: the two choices, and up to two lines more

    private static final String WITH_CUTSCENES = "cutscenes=yes\n";
    /** Begun, and nothing changed yet: what there was before, which a no to a metered connection goes back to. */
    private static final String NOTHING_CHANGED = "nothing changed since=";
    private static final String METERED_YES = "metered=yes";

    private void keep(Records records, String more) throws IOException {
        records.download((cutscenes ? WITH_CUTSCENES : "cutscenes=no\n") + "state=" + state + "\n" + more);
    }

    private static String extras(Records records) {
        return extra(records, NOTHING_CHANGED) + extra(records, METERED_YES);
    }

    /** The whole line that starts so; empty when there is none. */
    private static String extra(Records records, String start) {
        for (String line : records.download().split("\n")) {
            if (line.startsWith(start)) return line + "\n";
        }
        return "";
    }

    /** From here on a no only pauses it. */
    private static void changesBegin(Records records) throws IOException {
        Optional<GameDownload> now = unfinished(records);
        if (now.isPresent() && !extra(records, NOTHING_CHANGED).isEmpty()) now.get().keep(records, extra(records, METERED_YES));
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
        long[] most = {-1};
        for (int round = 1; ; round++) {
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
        // (the game's own process writes its options while it runs)
        while (wish.cutscenes() && !device.unlessGameRuns(device::cutscenesAreThere)) waitForTheGamesEnd(device, progress);
        device.clearChecked(); // (the next repair reads everything)
        new GameDownload(wish.cutscenes(), State.DONE).keep(device, "");
    }

    private static void waitForTheGamesEnd(Device device, Progress progress) throws StoppedException {
        progress.at(Stage.GAME_RUNS, 0, 0);
        while (device.gameRuns()) DepotDownloader.waitFor(files(device), 1000);
    }

    private void once(Device device, SteamPort steam, SteamAccount account, Progress progress) throws IOException {
        if (device.stopped()) throw new StoppedException();
        GameFiles game = GameFiles.look(device.storage());
        if (!game.state().placed()) throw new GameFilesException("The game's place can't be reached now. Look at Storage in Settings.");
        progress.at(Stage.CONNECTING, 0, 0);
        Path folder = Paths.get(game.folder());
        try (SteamPort.Connection connection = account.open(steam);
                SteamPort.Depot depot = connection.depot(SteamAccount.APP, SteamAccount.DEPOT)) {
            List<DepotFile> files = depot.files();
            Checked checked = new Checked(device);
            long toRead = DepotPlan.toRead(files, folder, checked);
            long[] read = {0};
            progress.at(Stage.CHECKING, 0, toRead);
            DepotPlan plan = DepotPlan.make(files, folder, cutscenes, checked, n -> {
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

    /** Whether something of the game's cutscenes was left out in {@code folder}: there is a stand-in for one. */
    public static boolean cutscenesLeftOut(Path folder) {
        try (java.util.stream.Stream<Path> all = Files.list(folder.resolve(DepotPlan.CUTSCENES))) {
            return all.anyMatch(p -> p.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".wmp") && p.toFile().length() == DepotPlan.STAND_IN_BYTES);
        } catch (IOException | java.io.UncheckedIOException e) {
            return false;
        }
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
