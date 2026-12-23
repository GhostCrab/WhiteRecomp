// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveBackups.Why;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.CloudFile;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Keeps the game's own save folder in step with Steam Cloud, both ways. It is off until the Player switches it on, and while
 * it is off nothing here, whatever called it, connects to Steam or writes a save. Nothing else in the App asks for a cloud.
 *
 * <p>Each save is decided by itself, from three things: what is in it here, what is in it on Steam, and what was in both when
 * they were last in step (SaveSyncRecord). A side that changed alone wins. When both changed the newer one does, but on the very
 * first sync Steam's. A save that one side doesn't have comes from the other: nothing is ever deleted. Whatever is about to
 * be replaced, on either side, is backed up first (SaveBackups). The record is written after each save, so that a sync cut short
 * anywhere is simply done again.
 *
 * <p>While the game runs, saves only go to Steam: the game doesn't expect them to change under it. {@link #gameStarts} sees to that
 * from the moment a game is about to start.
 *
 * <p>The Shared save folder is the Runtime's: before each game it takes in a save there that arrived later than the time of the
 * one here (docs/upstream-touchpoints.md). To this class that is a change here like any other. For the same reason a save that
 * comes from Steam has the time it came here, not Steam's: the Runtime would put the one it replaced back. A save that waits
 * there for the next game would then count as the older one and be lost to Steam's, so it is looked for first, and nothing is done
 * about its slot, on either side, until the game has taken it in. Nothing here ever writes to that folder.
 */
public final class CloudSync {
    /** A small text file in the App's private folder (SaveSyncRecord). */
    public interface Records {
        /** Empty when there is none. */
        String read();

        /** All of it anew. */
        void write(String text) throws IOException;
    }

    public interface Device {
        /** The App's folder on shared storage, with the game's saves; null when it can't be reached now. */
        Path appFolder();

        boolean gameRuns();

        /** Whether there is an internet connection. */
        boolean online();

        /** In milliseconds since 1970. */
        long now();

        /** The Shared save folder, only to look at; null when Android doesn't let the App see into it. */
        Path sharedSaves();

        /** Where Backups outlive an uninstall; null where Android has no such folder for an App. */
        SaveBackups.Lasting lastingBackups();

        /** When a file there arrived, as the Runtime counts it: the later of its two times, in milliseconds since 1970. */
        long arrivedAt(Path file) throws IOException;
    }

    public enum State {
        /** Not switched on, or not for the account that is signed in now. */
        OFF,
        /** Steam ended the App's sign-in. */
        SIGNED_OUT,
        /** There is no connection, or it was lost: again once there is one. */
        OFFLINE,
        /** A game started meanwhile. */
        STOPPED,
        FAILED,
        DONE
    }

    /**
     * @param toSteam how many saves went there; {@code fromSteam}: how many came from there
     * @param bothChanged the saves that had changed on both sides, so that one of them was replaced and is a Backup now
     * @param waiting how many saves on Steam are to come here once no game runs
     * @param notTakenIn how many newer ones are in the Shared save folder, for the next game to take in: these were left alone
     * @param problem what went wrong; empty when nothing did
     */
    public record Result(State state, int toSteam, int fromSteam, List<String> bothChanged, int waiting, int notTakenIn, String problem) {
        private static Result of(State state, String problem) {
            return new Result(state, 0, 0, Collections.emptyList(), 0, 0, problem);
        }

        /** What the Player is told. */
        public String text() {
            switch (state) {
                case OFF: return "";
                case OFFLINE: return "Steam can't be reached now. Your saves are synced once it can.";
                case STOPPED: return "The last sync was cut short. The next one does the rest.";
                case SIGNED_OUT:
                case FAILED: return problem;
                default: break;
            }
            StringBuilder text = new StringBuilder();
            if (fromSteam > 0) text.append(count(fromSteam)).append(" came from Steam. ");
            if (toSteam > 0) text.append(count(toSteam)).append(" went to Steam. ");
            if (waiting > 0) text.append(count(waiting)).append(" on Steam comes here once the game has ended. ");
            if (notTakenIn > 0) {
                text.append(notTakenIn == 1 ? "1 newer save is" : notTakenIn + " newer saves are").append(" in the shared save folder: the next game takes ")
                        .append(notTakenIn == 1 ? "it in, and it is" : "them in, and they are").append(" synced after that. ");
            }
            for (String save : bothChanged) text.append(Save.title(save)).append(" had changed here and on Steam: the one that was replaced is among the backups. ");
            text.append(problem);
            if (text.length() == 0) text.append("Your saves are the same here and on Steam.");
            return text.toString().trim();
        }

        private static String count(int saves) {
            return saves == 1 ? "1 save" : saves + " saves";
        }
    }

    /** Where the Runtime has the game keep its saves, in the App's folder on shared storage. */
    public static final String SAVES = "cdrive/Users/Player/AppData/Local/SquareEnix/FinalFantasyXIII/save";
    /** The Backups, likewise, that can't lie in the lasting folder. */
    public static final String BACKUPS = "save-backups";

    private static final String STORAGE_FULL = "A save can't be read or written on this device: its storage may be full.";
    /** Until Android lists the process of a game that is starting. */
    private static final long STARTING_MILLIS = 10_000;

    private final Device device;
    private final Records records;
    private final SteamPort steam;
    private final SteamAccount account;
    /** Held for a whole sync, or while a Backup is restored. */
    private final Object oneAtATime = new Object();
    /** Held only for a moment: for the record, and while a save here is replaced. */
    private final Object lock = new Object();
    private Run current;
    private long startedAt;
    private SaveBackups backups;
    private Path backupsOf;

    public CloudSync(Device device, Records records, SteamPort steam, SteamAccount account) {
        this.device = device;
        this.records = records;
        this.steam = steam;
        this.account = account;
    }

    /**
     * The game's Saves on this device, with the sync on or off and signed in or not; null when the storage can't be reached now.
     * Read anew each time.
     */
    public List<Save> saves() throws IOException {
        Path app = device.appFolder();
        return app == null ? null : Save.in(app.resolve(SAVES));
    }

    // ---- the switch, and what is known without asking Steam

    public boolean on() {
        return record().on(account.name());
    }

    /** For the account that is signed in now. Nothing is synced by this alone. */
    public void switchOn() throws IOException {
        if (account.signedIn()) change(r -> r.switchOn(account.name()));
    }

    public void switchOff() throws IOException {
        change(SaveSyncRecord::switchOff);
        cutShort();
    }

    /** Whether a game has run since everything was last in step, or a sync found no connection. */
    public boolean due() {
        return on() && record().due();
    }

    /** When everything was last in step, in milliseconds since 1970; 0 for never. */
    public long lastSynced() {
        return record().last();
    }

    /**
     * A game is about to start. From when this returns no save here is replaced any more, by a sync under way or a later one, until
     * that game has ended; and with the sync on there is something to sync then.
     */
    public void gameStarts() throws IOException {
        synchronized (lock) {
            startedAt = device.now();
        }
        cutShort();
        if (on()) change(r -> r.due(true));
    }

    private void cutShort() {
        synchronized (lock) {
            if (current != null) current.stop();
        }
    }

    private interface Change {
        void make(SaveSyncRecord record);
    }

    private SaveSyncRecord record() {
        synchronized (lock) {
            return new SaveSyncRecord(records);
        }
    }

    private void change(Change change) throws IOException {
        synchronized (lock) {
            SaveSyncRecord record = new SaveSyncRecord(records);
            change.make(record);
            record.write();
        }
    }

    private boolean mayReplace() {
        long since = device.now() - startedAt;
        return !device.gameRuns() && (since < 0 || since > STARTING_MILLIS);
    }

    // ---- a sync

    /** Waits for Steam's answers, and for a sync under way: not for a thread that draws. */
    public Result sync() {
        synchronized (oneAtATime) {
            Run run = new Run();
            synchronized (lock) {
                current = run;
            }
            try {
                Result result = run.sync();
                if (result.state() == State.OFFLINE) change(r -> r.due(true));
                return result;
            } catch (IOException e) {
                return Result.of(State.FAILED, STORAGE_FULL);
            } finally {
                synchronized (lock) {
                    current = null;
                }
            }
        }
    }

    /** Ends a sync that can't go on. */
    private static final class Refused extends IOException {
        final State state;

        Refused(State state, String text) {
            super(text);
            this.state = state;
        }
    }

    private final class Run {
        private boolean stopped;
        private SteamPort.Connection connection;
        private Path saves;
        private SaveBackups backups;
        private SteamPort.Cloud cloud;
        private int toSteam;
        private int fromSteam;
        private int waiting;
        private int notTakenIn;
        private int strange;
        private final List<String> bothChanged = new ArrayList<>();

        /** With the lock held. */
        void stop() {
            stopped = true;
            if (connection != null) connection.close();
        }

        Result sync() {
            if (!on()) return Result.of(State.OFF, "");
            if (!account.signedIn()) return Result.of(State.SIGNED_OUT, new SteamException(SteamException.Kind.SIGNED_OUT, "").text());
            if (!device.online()) return Result.of(State.OFFLINE, "");
            Path app = device.appFolder();
            if (app == null) return Result.of(State.FAILED, "This device's storage can't be reached now.");
            saves = app.resolve(SAVES);
            backups = backups(app);
            try (SteamPort.Connection opened = account.open(steam)) {
                synchronized (lock) {
                    if (stopped) return Result.of(State.STOPPED, "");
                    connection = opened;
                }
                cloud = opened.cloud(SteamAccount.APP, record().device());
                everySave();
                return new Result(State.DONE, toSteam, fromSteam, bothChanged, waiting, notTakenIn,
                        strange == 0 ? "" : "Something on Steam that isn't a whole save was left alone.");
            } catch (Refused e) {
                return Result.of(e.state, e.getMessage());
            } catch (SteamException e) {
                synchronized (lock) {
                    if (stopped) return Result.of(State.STOPPED, "");
                }
                if (e.kind() == SteamException.Kind.NO_CONNECTION) return Result.of(State.OFFLINE, "");
                return Result.of(e.kind() == SteamException.Kind.SIGNED_OUT ? State.SIGNED_OUT : State.FAILED, e.text());
            } catch (IOException e) {
                return Result.of(State.FAILED, STORAGE_FULL);
            }
        }

        void restore(Path app, Backup backup) throws IOException {
            backups = backups(app);
            Path file = app.resolve(SAVES).resolve(backup.save());
            long changedAt = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : 0;
            byte[] mine = Files.exists(file) ? Files.readAllBytes(file) : null;
            byte[] theirs = backups.read(backup);
            // (the same bytes replace nothing; they still go there, for the time that the Runtime goes by)
            if (mine != null && !Arrays.equals(mine, theirs)) backUp(Why.APP, backup.save(), mine, changedAt);
            replace(file, mine, theirs);
            backups.thinOut(backup.save());
        }

        /** A Save of this device's that is about to be replaced. */
        private void backUp(Why why, String save, byte[] mine, long changedAt) throws IOException {
            if (mine.length == Save.BYTES) backups.keep(why, save, mine, changedAt);
            else backups.putAside(save, mine);
        }

        private void everySave() throws IOException {
            Map<String, CloudFile> there = new TreeMap<>();
            for (CloudFile f : cloud.files()) {
                String name = f.name().substring(Math.max(f.name().lastIndexOf('/'), f.name().lastIndexOf('\\')) + 1);
                if (!Save.isName(name)) continue;
                // (the game names its saves alone. Were they in a folder now, new ones would be put beside them, for no PC to find)
                if (name.length() != f.name().length()) throw new Refused(State.FAILED, "Steam keeps this game's saves in a way that WhiteRecomp doesn't know. Nothing was changed.");
                there.put(name.toLowerCase(Locale.ROOT), f);
            }
            Map<String, Path> here = Files.exists(saves) ? Save.files(saves) : new TreeMap<>();
            Map<String, Path> shared = shared();
            TreeSet<String> names = new TreeSet<>(there.keySet());
            names.addAll(here.keySet());
            boolean first = !record().begun();
            for (String name : names) oneSave(name, here.getOrDefault(name, saves.resolve(name)), there.get(name), shared.get(name), first);
            if (waiting > 0) return;
            synchronized (lock) {
                boolean gameOver = mayReplace();
                change(r -> {
                    if (notTakenIn == 0) r.last(device.now());
                    if (gameOver) r.due(false);
                });
            }
        }

        /** Those of the Shared save folder; none where Android doesn't let the App see them. */
        private Map<String, Path> shared() {
            Path folder = device.sharedSaves();
            try {
                return folder != null && Files.isDirectory(folder) ? Save.files(folder) : Collections.emptyMap();
            } catch (IOException e) {
                return Collections.emptyMap();
            }
        }

        /** Whether the Runtime puts {@code shared} over the save here before the next game, by its own rule: it counts in whole seconds. */
        private boolean isTakenInNext(Path shared, byte[] mine, long changedAt) {
            try {
                if (Files.size(shared) != Save.BYTES) return false;
                if (mine == null || mine.length != Save.BYTES) return true;
                return device.arrivedAt(shared) / 1000 > changedAt / 1000 && !Arrays.equals(mine, Files.readAllBytes(shared));
            } catch (IOException e) {
                return false; // (what the App isn't let read, or is gone again)
            }
        }

        /** @param shared the one in the Shared save folder; null when there is none */
        private void oneSave(String name, Path file, CloudFile there, Path shared, boolean first) throws IOException {
            if (there != null && there.size() != Save.BYTES) {
                strange++;
                return;
            }
            // (the time first: a save that the game writes in between then counts as older than it is, and is looked at again)
            long changedAt = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : 0;
            byte[] mine = Files.exists(file) ? Files.readAllBytes(file) : null;
            boolean whole = mine != null && mine.length == Save.BYTES;
            if (!whole && there == null) return;
            String sha1 = whole ? Sha1.of(mine) : "";
            if (there != null && there.sha1().equals(sha1)) {
                synced(name, sha1);
                return;
            }
            String last = record().synced(name);
            // (on the first sync Steam's wins over it anyway, and the Runtime then puts it aside)
            boolean steams = there != null && last == null && first;
            if (shared != null && !steams && isTakenInNext(shared, mine, changedAt)) {
                notTakenIn++;
                return;
            }
            boolean changedHere = !sha1.equals(last);
            boolean changedThere = there != null && !there.sha1().equals(last);
            boolean both = whole && there != null && changedHere && changedThere;
            boolean take;
            if (!whole) take = true;
            else if (there == null) take = false;
            else if (both) take = steams || there.changedAt() > changedAt;
            else take = changedThere;

            if (take && !replaceable()) {
                waiting++;
                return;
            }
            if (take) {
                byte[] theirs = download(name, there);
                if (mine != null) backUp(changedHere ? Why.CONFLICT : Why.APP, name, mine, changedAt);
                replace(file, mine, theirs);
                fromSteam++;
            } else {
                if (there != null) backups.keep(changedThere ? Why.CONFLICT : Why.APP, name, download(name, there), there.changedAt());
                cloud.upload(there == null ? name : there.name(), mine, changedAt);
                toSteam++;
            }
            synced(name, take ? there.sha1() : sha1);
            backups.thinOut(name);
            if (both) bothChanged.add(name);
        }

        private byte[] download(String name, CloudFile file) throws IOException {
            byte[] bytes = cloud.download(file);
            if (!Sha1.of(bytes).equals(file.sha1())) throw new Refused(State.FAILED, Save.title(name) + " didn't arrive whole from Steam. Nothing was replaced. Try again.");
            return bytes;
        }

        private boolean replaceable() {
            synchronized (lock) {
                return !stopped && mayReplace();
            }
        }

        /** @param mine what was backed up, so that nothing else is replaced; null when there was no file */
        private void replace(Path file, byte[] mine, byte[] theirs) throws IOException {
            Files.createDirectories(file.getParent());
            // (on the same volume, or it couldn't be moved in one step, and not among the game's Saves)
            Path spare = file.getParent().resolveSibling(file.getFileName() + ".new");
            try {
                SaveBackups.write(spare, theirs);
                synchronized (lock) {
                    boolean asItWas = mine == null ? !Files.exists(file) : Files.exists(file) && Arrays.equals(mine, Files.readAllBytes(file));
                    if (stopped || !mayReplace() || !asItWas) throw new Refused(State.STOPPED, "");
                    Files.move(spare, file, StandardCopyOption.ATOMIC_MOVE);
                }
            } finally {
                Files.deleteIfExists(spare);
            }
        }

        private void synced(String name, String sha1) throws IOException {
            if (!sha1.equals(record().synced(name))) change(r -> r.synced(name, sha1));
        }
    }

    // ---- the Backups

    /** With the sync on or off and signed in or not; null when the storage can't be reached now. */
    public SaveBackups backups() {
        Path app = device.appFolder();
        return app == null ? null : backups(app);
    }

    /** The same one each time, since it lets only one at a time change something. */
    private SaveBackups backups(Path app) {
        synchronized (lock) {
            if (!app.equals(backupsOf)) backups = new SaveBackups(app.resolve(BACKUPS), device.lastingBackups(), app.resolve(SAVES), device::now);
            backupsOf = app;
            return backups;
        }
    }

    /** Why no Backup can be restored now, for the Player; empty when one can. */
    public String whyNoRestore() {
        return mayReplace() ? "" : "The game is running. Quit it before you restore a backup: it doesn't expect its saves to change.";
    }

    /**
     * The Backup's Save is the game's again, under its own number, and the one it replaces is backed up first. To the next sync it is
     * a change here, so it goes to Steam too. Waits for a sync under way: not for a thread that draws.
     *
     * @return why it can't be; empty when it was done
     */
    public String restore(Backup backup) {
        synchronized (oneAtATime) {
            Path app = device.appFolder();
            if (app == null) return "This device's storage can't be reached now.";
            Run run = new Run();
            synchronized (lock) {
                if (!mayReplace()) return whyNoRestore();
                current = run;
            }
            try {
                run.restore(app, backup);
                return "";
            } catch (Refused e) {
                return "The game started meanwhile, and its saves are as they were.";
            } catch (SaveBackups.Damaged e) {
                return "That backup is damaged. Your saves are as they were.";
            } catch (IOException e) {
                return "That backup can't be restored: this device's storage may be full. Your saves are as they were.";
            } finally {
                synchronized (lock) {
                    current = null;
                }
            }
        }
    }
}
