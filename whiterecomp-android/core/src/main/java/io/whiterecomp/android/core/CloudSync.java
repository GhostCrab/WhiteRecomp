// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Conflict.Answer;
import io.whiterecomp.android.core.Conflict.Keep;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Keeps the game's own save folder in step with Steam Cloud, both ways. The automatic one ({@link #sync}) is off until the Player
 * switches it on, on the Saves page or with a yes to setup's question (SavesInSetup). While it is off, only what the Player does on the Saves page connects to Steam's cloud: opening it ({@link #look}, which
 * replaces nothing), and a press there ({@link #syncNow}, {@link #send}, {@link #get}, {@link #settle}). Both kinds share one record of what was
 * last in step, whatever the switch says. Nothing else in the App asks for a cloud.
 *
 * <p>Each save is decided by itself, from three things: what is in it here, what is in it on Steam, and what was in both when
 * they were last in step (SaveSyncRecord). A side that changed alone wins, and a save that one side doesn't have comes from the other:
 * nothing is ever deleted. Everything else is a Conflict, which the Player decides and neither the dates nor this class: it is left
 * alone on both sides, returned with the Result and remembered, until {@link #settle} is given the Player's answer, or a press for that save
 * alone decides it. When the answer is to keep both, this device's gets a free number of its own first, and only then Steam's comes to the old
 * one. In between the record says what was decided, so that the next sync does the rest.
 *
 * <p>Only four methods put something in the place of a save: {@code take}, {@code keepBoth} and {@code restore} here, {@code send} on Steam. Each
 * backs up what is there first (SaveBackups), and looks once more whether that is what it is about to replace. The record is written after each save, so that a sync
 * cut short anywhere is simply done again.
 *
 * <p>While the game runs, saves only go to Steam: the game doesn't expect them to change under it. {@link #gameStarts} sees to that
 * from the moment a game is about to start.
 *
 * <p>After an upload Steam's list may go on naming what that replaced. By the rule above it would come back, so the number is left alone
 * for as long as exactly that one is listed. It can also be another device that has put it back: after an hour the Player is asked.
 *
 * <p>The Shared save folder is the Runtime's: before each game it takes in a save there that arrived later than the time of the
 * one here (docs/upstream-touchpoints.md). To this class that is a change here like any other. For the same reason a save that
 * comes from Steam has the time it came here, not Steam's: the Runtime would put the one it replaced back. A save that waits
 * there for the next game would then count as the older one and be lost to Steam's, so it is looked for first, and nothing is done
 * or asked about its number, on either side, until the game has taken it in. Nothing here ever writes to that folder. When a save from
 * Steam was written, which its file can't say, is in the record.
 */
public final class CloudSync implements RandomizerMod.Guard {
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

        /** Whether the Randomizer is on: nothing is synced by itself then, since the Saves are of a randomized game. */
        default boolean randomized() {
            return false;
        }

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
     * @param conflicts what the Player has to decide: these were left alone on both sides. After an answer only those among the answered
     *     ones, with what they are now
     * @param waiting how many saves on Steam are to come here once no game runs
     * @param notTakenIn how many newer ones are in the Shared save folder, for the next game to take in: these were left alone
     * @param problem what went wrong; empty when nothing did
     */
    public record Result(State state, int toSteam, int fromSteam, List<Conflict> conflicts, int waiting, int notTakenIn, String problem) {
        private static Result of(State state, String problem) {
            return new Result(state, 0, 0, Collections.emptyList(), 0, 0, problem);
        }

        /** What the Player is told. */
        public String text() {
            switch (state) {
                case OFF: return "";
                case OFFLINE: return problem.isEmpty() ? "Steam can't be reached now. Your saves are synced once it can." : problem;
                case STOPPED: return problem.isEmpty() ? "The last sync was cut short. The next one does the rest." : problem;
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
            if (!problem.isEmpty()) text.append(problem).append(' ');
            if (conflicts.size() == 1) text.append(conflicts.get(0).title()).append(" differs here and on Steam: it waits for your decision. ");
            if (conflicts.size() > 1) text.append(conflicts.size()).append(" saves differ here and on Steam: they wait for your decision. ");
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
    private final AtomicInteger changes = new AtomicInteger(); // (of the Randomizer, asked for and not yet over)
    private long startedAt;
    private volatile boolean storageFull;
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
        if (app == null) return null;
        List<Save> dated = new ArrayList<>();
        for (Save s : Save.in(app.resolve(SAVES))) {
            long writtenAt = s.writtenAt();
            if (record().dated(s.name())) {
                try {
                    writtenAt = record().writtenAt(s.name(), Sha1.of(Files.readAllBytes(app.resolve(SAVES).resolve(s.name()))), writtenAt);
                } catch (IOException e) {
                    // (gone meanwhile, or it can't be read: it is listed with its file's time)
                }
            }
            dated.add(new Save(s.name(), s.description(), writtenAt));
        }
        return dated;
    }

    /**
     * The Conflicts that wait for the Player, by number, without asking Steam: its side is as the last sync found it, this device's as it is
     * now. Not what is no Conflict any more by what is known here, nor one that the next sync does the rest of.
     */
    public List<Conflict> conflicts() throws IOException {
        List<Conflict> waiting = new ArrayList<>();
        Path app = device.appFolder();
        if (app == null || !account.signedIn()) return waiting;
        SaveSyncRecord record = record();
        Sides sides = new Sides(app.resolve(SAVES));
        for (String name : record.conflicts()) {
            Look at = sides.look(name, record.conflict(name));
            if (at.standing() == Standing.CONFLICT && sides.decided(at, record.onSteam()) == null) waiting.add(sides.conflict(at, record.onSteam()));
        }
        return waiting;
    }

    /**
     * Each number that has a Save here or on Steam and how the two stand, without asking Steam: its side is as it was at {@link #lookedAt},
     * this device's as it is now. Until Steam was looked at, or with nobody signed in, those here alone. Null when the storage can't be
     * reached now.
     */
    public List<SaveState> states() throws IOException {
        Path app = device.appFolder();
        if (app == null) return null;
        List<SaveState> states = new ArrayList<>();
        if (lookedAt() == 0) {
            for (Save s : saves()) states.add(new SaveState(s.name(), new Conflict.Side("", s.description(), s.writtenAt()), null, Standing.NOT_KNOWN));
            return states;
        }
        SaveSyncRecord record = record();
        Map<String, CloudFile> there = record.steamHas();
        Sides sides = new Sides(app.resolve(SAVES));
        for (String name : sides.names(there)) {
            SaveState state = sides.state(sides.look(name, there.get(name)), record.onSteam());
            if (state.here() != null || state.there() != null) states.add(state);
        }
        return states;
    }

    /** When Steam last said what it has, in milliseconds since 1970; 0 for never, and with nobody signed in. */
    public long lookedAt() {
        return account.signedIn() ? record().looked() : 0;
    }

    /** What the Player has to see to before the automatic sync can go on. Nothing while it is off, nor for being offline. */
    public SyncNeed need() {
        if (!on() || paused()) return SyncNeed.NOTHING;
        if (!account.signedIn()) return SyncNeed.SIGN_IN;
        if (storageFull) return SyncNeed.STORAGE;
        SyncNeed stuck = record().stuck();
        if (stuck != SyncNeed.NOTHING) return stuck;
        try {
            return conflicts().isEmpty() ? SyncNeed.NOTHING : SyncNeed.DECISION;
        } catch (IOException e) {
            return SyncNeed.NOTHING; // (the Saves page says that the storage can't be read)
        }
    }

    private void stuck(SyncNeed why) {
        storageFull = why == SyncNeed.STORAGE;
        try {
            if (record().stuck() != why) change(r -> r.stuck(why));
        } catch (IOException e) {
            // (a full storage takes no record either: then it is known until the App is closed, and found again by the next sync)
        }
    }

    // ---- the switch, and what is known without asking Steam

    public boolean on() {
        return record().on(account.name());
    }

    /** For the account that is signed in now. Nothing is synced by this alone. */
    public void switchOn() throws IOException {
        if (account.signedIn()) switchOn(SavesInSetup.Question.SWITCHED, false);
    }

    private void switchOn(SavesInSetup.Question by, boolean due) throws IOException {
        change(r -> {
            r.switchOn(account.name());
            r.inSetup(by);
            if (due) r.due(true);
        });
    }

    public void switchOff() throws IOException {
        change(r -> {
            r.switchOff();
            r.inSetup(SavesInSetup.Question.SWITCHED);
        });
        cutShort();
    }

    // ---- setup's question about it (SavesInSetup)

    /** The Player's yes. Until a sync has gone through there is one to make up for. */
    void switchOnInSetup() throws IOException {
        if (account.signedIn()) switchOn(SavesInSetup.Question.YES, true);
    }

    boolean maySwitchOn() {
        return account.signedIn() && !on();
    }

    SavesInSetup.Question inSetup() {
        return record().inSetup();
    }

    void inSetup(SavesInSetup.Question now) throws IOException {
        change(r -> {
            r.begin(account.name());
            r.inSetup(now);
        });
    }

    /** Whether that sync went through and found no Save, neither here nor on Steam. */
    boolean noneAnywhere(Result last) {
        try {
            List<SaveState> all = last.state() == State.DONE && last.problem().isEmpty() ? states() : null;
            return all != null && all.isEmpty();
        } catch (IOException e) {
            return false;
        }
    }

    /** Whether the automatic Sync pauses though it is on: the Randomizer is. What the Player presses works all the same. */
    public boolean paused() {
        return device.randomized();
    }

    /** Whether a game has run since everything was last in step, or a sync found no connection. */
    public boolean due() {
        return on() && !paused() && record().due();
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
            return new SaveSyncRecord(records, account.name());
        }
    }

    private void change(Change change) throws IOException {
        synchronized (lock) {
            SaveSyncRecord record = new SaveSyncRecord(records, account.name());
            change.make(record);
            record.write();
        }
    }

    private boolean mayReplace() {
        long since = device.now() - startedAt;
        return !device.gameRuns() && (since < 0 || since > STARTING_MILLIS);
    }

    // ---- what there is of a save on both sides, and what that makes of it

    /**
     * One save as it was at one moment.
     *
     * @param mine what is in its file here; null when there is none
     * @param changedAt its file's time, which the Runtime goes by; 0 when there is none
     * @param sha1 of {@code mine}; empty when that is no whole save
     * @param there null when Steam has none
     */
    private record Look(String name, Path file, byte[] mine, long changedAt, String sha1, CloudFile there, Standing standing) {}

    /** This device's side: the game's save folder and the Shared save folder. */
    private final class Sides {
        private final Path saves;
        final Map<String, Path> here;
        private final Map<String, Path> shared;

        Sides(Path saves) throws IOException {
            this.saves = saves;
            here = Files.exists(saves) ? Save.files(saves) : new TreeMap<>();
            shared = shared();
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

        /** Of all saves, by number. */
        Set<String> names(Map<String, CloudFile> there) {
            Set<String> names = new TreeSet<>(there.keySet());
            names.addAll(here.keySet());
            return names;
        }

        /** @param there null when Steam has none */
        Look look(String name, CloudFile there) throws IOException {
            Path file = here.getOrDefault(name, saves.resolve(name));
            // (the time first: a save that the game writes in between then counts as older than it is, and is looked at again)
            long changedAt = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : 0;
            byte[] mine = Files.exists(file) ? Files.readAllBytes(file) : null;
            String sha1 = mine != null && mine.length == Save.BYTES ? Sha1.of(mine) : "";
            return new Look(name, file, mine, changedAt, sha1, there, standing(name, mine, changedAt, sha1, there));
        }

        private Standing standing(String name, byte[] mine, long changedAt, String sha1, CloudFile there) {
            boolean whole = !sha1.isEmpty();
            if (there != null && there.size() != Save.BYTES) return Standing.STRANGE;
            if (!whole && there == null) return Standing.NOWHERE;
            if (there != null && record().justReplaced(name, there)) return Standing.SENT; // (whatever is here by now)
            if (whole && there != null && there.sha1().equals(sha1)) return Standing.IN_STEP;
            if (isTakenInNext(shared.get(name), mine, changedAt)) return Standing.NOT_TAKEN_IN;
            if (!whole) return Standing.ONLY_THERE;
            if (there == null) return Standing.ONLY_HERE;
            String last = record().synced(name);
            if (sha1.equals(last)) return record().replaced(name, there) ? Standing.CONFLICT : Standing.CHANGED_THERE;
            return there.sha1().equals(last) ? Standing.CHANGED_HERE : Standing.CONFLICT;
        }

        /** @param onSteam the names of all that Steam has */
        Conflict conflict(Look at, Set<String> onSteam) throws IOException {
            SaveState state = state(at, onSteam);
            String moved = movedTo(at);
            return new Conflict(at.name(), state.here(), state.there(), moved == null ? free(onSteam) : Collections.singletonList(moved));
        }

        /** @param onSteam the names of all that Steam has */
        SaveState state(Look at, Set<String> onSteam) throws IOException {
            SaveSyncRecord record = record();
            CloudFile there = at.standing() == Standing.STRANGE ? null : at.there();
            return new SaveState(at.name(),
                    at.sha1().isEmpty() ? null : new Conflict.Side(at.sha1(), SaveDescription.of(at.mine()), record.writtenAt(at.name(), at.sha1(), at.changedAt())),
                    there == null ? null : new Conflict.Side(there.sha1(), record.description(there.sha1()), there.changedAt()),
                    decided(at, onSteam) == null ? at.standing() : Standing.KEPT_BOTH);
        }

        // (both are kept: this device's moves to another number)

        /** The names that nothing has, here, on Steam or in the Shared save folder, by number. */
        private List<String> free(Set<String> onSteam) {
            List<String> free = Save.names();
            free.removeAll(here.keySet());
            free.removeAll(shared.keySet());
            free.removeAll(onSteam);
            return free;
        }

        /** Whether that Save is whole under that name, and the next game doesn't put another one over it. */
        boolean holds(String name, String sha1) throws IOException {
            Look at = look(name, null);
            return at.sha1().equals(sha1) && at.standing() != Standing.NOT_TAKEN_IN;
        }

        boolean canMove(Look at, String to, Set<String> onSteam) throws IOException {
            return free(onSteam).contains(to) || to.equals(movedTo(at));
        }

        /** Where this device's of a Conflict already lies too, since keeping both was cut short; null when it doesn't. */
        String movedTo(Look at) throws IOException {
            SaveSyncRecord.Both both = record().both(at.name());
            return both != null && both.here().equals(at.sha1()) && holds(both.to(), at.sha1()) ? both.to() : null;
        }

        /** Where this device's goes, when the Player has decided to keep both of exactly these two and it can still be done; null otherwise. */
        String decided(Look at, Set<String> onSteam) throws IOException {
            SaveSyncRecord.Both both = record().both(at.name());
            boolean these = at.standing() == Standing.CONFLICT && both != null && both.here().equals(at.sha1()) && both.there().equals(at.there().sha1());
            return these && canMove(at, both.to(), onSteam) ? both.to() : null;
        }

        /** Whether the Runtime puts {@code shared} over the save here before the next game, by its own rule: it counts in whole seconds. */
        private boolean isTakenInNext(Path shared, byte[] mine, long changedAt) {
            try {
                if (shared == null || Files.size(shared) != Save.BYTES) return false;
                if (mine == null || mine.length != Save.BYTES) return true;
                return device.arrivedAt(shared) / 1000 > changedAt / 1000 && !Arrays.equals(mine, Files.readAllBytes(shared));
            } catch (IOException e) {
                return false; // (what the App isn't let read, or is gone again)
            }
        }
    }

    // ---- a sync

    /**
     * The automatic one: whatever isn't a press of the Player's calls this, and with the switch off it does nothing. Waits for Steam's
     * answers, and for a sync under way: not for a thread that draws. It never waits for the Player's.
     */
    public Result sync() {
        return alone(true, run -> on() && !paused() ? everySave(run) : Result.of(State.OFF, ""));
    }

    /** The same at the Player's press, with the switch on or off. */
    public Result syncNow() {
        return alone(run -> {
            Result result = everySave(run);
            // (off, no later one makes up for it)
            return result.state() == State.OFFLINE && (!on() || paused()) ? Result.of(State.OFFLINE, "Steam can't be reached now. Press \u201cSync now\u201d again once it can.") : result;
        });
    }

    private Result everySave(Run run) throws IOException {
        Result result = run.connected(run::everySave);
        if (result.state() == State.OFFLINE && on()) change(r -> r.due(true));
        return result;
    }

    /**
     * The Player has opened the Saves page: asks Steam what it has, for {@link #states}, and fetches what differs from the save here once, to
     * describe it. No save is replaced on either side, with the switch on or off. The Result has no Conflicts: nothing is asked for a look. Waits
     * like {@link #sync}.
     */
    public Result look() {
        return alone(run -> {
            Result result = run.connected(run::look);
            if (result.state() == State.OFFLINE) return Result.of(State.OFFLINE, "Steam can't be reached now.");
            if (result.state() == State.STOPPED) return Result.of(State.STOPPED, "Looking at Steam was cut short.");
            return result;
        });
    }

    /**
     * "Send to Steam", for one save: the press is the Player's decision, also about a Conflict, and also while the game runs. It holds only for
     * the two saves that were shown, like an answer to {@link #settle}, and what it replaces is a Backup first. Waits like {@link #sync}.
     */
    public Result send(SaveState shown) {
        return alone(run -> pressed(run, () -> run.one(shown, false)));
    }

    /** "Get from Steam", likewise, but not while the game runs. */
    public Result get(SaveState shown) {
        return alone(run -> {
            String why = whyNoGet();
            return why.isEmpty() ? pressed(run, () -> run.one(shown, true)) : Result.of(State.FAILED, why);
        });
    }

    private static Result pressed(Run run, Step work) {
        Result result = run.connected(work);
        if (result.state() == State.OFFLINE) return Result.of(State.OFFLINE, "Steam can't be reached now. Try again once it can.");
        if (result.state() == State.STOPPED) return Result.of(State.STOPPED, "That was cut short. Try again.");
        return result;
    }

    /** Why no save can come from Steam now, for the Player; empty when one can. */
    public String whyNoGet() {
        return mayReplace() ? "" : "The game is running. Quit it before you get a save from Steam: it doesn't expect its saves to change.";
    }

    /** Why no Conflict can be decided now, for the Player; empty when one can. */
    public String whyNoAnswer() {
        return mayReplace() ? "" : "The game is running. Quit it before you decide: it doesn't expect its saves to change.";
    }

    /**
     * Does what the Player decided, and touches no other save. An answer holds only for the two saves that were shown: when either is
     * another by now nothing is replaced, and if there is still something to decide the Result has the Conflict as it is now. Waits like
     * {@link #sync}.
     */
    public Result settle(List<Answer> answers) {
        return alone(run -> {
            String why = whyNoAnswer();
            if (!why.isEmpty()) return Result.of(State.FAILED, why);
            Result result = run.connected(() -> run.answered(answers));
            if (result.state() == State.DONE) return result;
            boolean goesOn = goesOn();
            if (goesOn && on()) change(r -> r.due(true));
            String next = !goesOn ? "decide again what still waits." : "the next sync goes on with it." + (conflicts().isEmpty() ? "" : " Decide again what still waits.");
            if (result.state() == State.OFFLINE) return Result.of(State.OFFLINE, "Steam can't be reached now. Once it can, " + next);
            if (result.state() == State.STOPPED) return Result.of(State.STOPPED, "What you decided was cut short: " + next);
            return result;
        });
    }

    /** Whether the next sync does the rest of a decision to keep both. */
    private boolean goesOn() throws IOException {
        Set<String> asked = new HashSet<>();
        for (Conflict c : conflicts()) asked.add(c.save());
        for (String name : record().conflicts()) {
            if (record().both(name) != null && !asked.contains(name)) return true;
        }
        return false;
    }

    private interface Work {
        Result of(Run run) throws IOException;
    }

    private Result alone(Work work) {
        return alone(false, work);
    }

    private Result alone(boolean automatic, Work work) {
        synchronized (oneAtATime) {
            Run run = new Run();
            run.automatic = automatic;
            synchronized (lock) {
                current = run;
            }
            try {
                return work.of(run);
            } catch (IOException e) {
                stuck(SyncNeed.STORAGE);
                return Result.of(State.FAILED, STORAGE_FULL);
            } finally {
                synchronized (lock) {
                    current = null;
                }
            }
        }
    }

    private interface Step {
        void run() throws IOException;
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
        private boolean automatic; // (nobody pressed for it)
        private boolean stopped;
        private SteamPort.Connection connection;
        private Sides sides;
        private SaveBackups backups;
        private SteamPort.Cloud cloud;
        /** What Steam has, by the saves' names in lower case. */
        private Map<String, CloudFile> there;
        private int toSteam;
        private int fromSteam;
        private int waiting;
        private int notTakenIn;
        /** Those that were sent and aren't on Steam's list yet. */
        private int late;
        private int strange;
        private final List<Look> conflicts = new ArrayList<>();
        /** Those that weren't any more what the Player had decided about. */
        private final List<String> changed = new ArrayList<>();
        /** Those of which both were to be kept, whose new number is taken by now. */
        private final List<Conflict> notFree = new ArrayList<>();

        /** With the lock held. */
        void stop() {
            stopped = true;
            if (connection != null) connection.close();
        }

        /** @param work what to do once Steam has said what it has */
        Result connected(Step work) {
            if (!account.signedIn()) return Result.of(State.SIGNED_OUT, new SteamException(SteamException.Kind.SIGNED_OUT, "").text());
            if (!device.online()) return Result.of(State.OFFLINE, "");
            Path app = device.appFolder();
            if (app == null) return Result.of(State.FAILED, "This device's storage can't be reached now.");
            backups = backups(app);
            String name = account.name();
            try (SteamPort.Connection opened = account.open(steam)) {
                synchronized (lock) {
                    if (stopped) return Result.of(State.STOPPED, "");
                    connection = opened;
                }
                if (!record().isOf(name)) change(r -> r.begin(name));
                cloud = opened.cloud(SteamAccount.APP, record().device());
                there = listed();
                sides = new Sides(app.resolve(SAVES));
                work.run();
                return new Result(State.DONE, toSteam, fromSteam, described(), waiting, notTakenIn, problem());
            } catch (Refused e) {
                return Result.of(e.state, e.getMessage());
            } catch (SteamException e) {
                synchronized (lock) {
                    if (stopped) return Result.of(State.STOPPED, "");
                }
                if (e.kind() == SteamException.Kind.NO_CONNECTION) return Result.of(State.OFFLINE, "");
                return Result.of(e.kind() == SteamException.Kind.SIGNED_OUT ? State.SIGNED_OUT : State.FAILED, e.text());
            } catch (IOException e) {
                stuck(SyncNeed.STORAGE);
                return Result.of(State.FAILED, STORAGE_FULL);
            }
        }

        private String problem() {
            StringBuilder text = new StringBuilder();
            for (String name : changed) text.append(Save.title(name)).append(" has changed meanwhile, so it was left as it is. ");
            for (Conflict c : notFree) {
                text.append(c.movesTo().isEmpty() ? "No number is free" : Save.title(c.movesTo()) + " isn't free any more").append(", so ").append(c.title()).append(" was left as it is. ");
            }
            if (late > 0) {
                text.append(late == 1 ? "1 save that was sent isn't on Steam's list yet, and is left alone until it is. "
                        : late + " saves that were sent aren't on Steam's list yet, and are left alone until they are. ");
            }
            if (strange > 0) text.append("Something on Steam that isn't a whole save was left alone.");
            return text.toString().trim();
        }

        /** @return why it can't be; empty when it was done */
        String restore(Path app, Backup backup) throws IOException {
            backups = backups(app);
            Path file = app.resolve(SAVES).resolve(backup.save());
            long changedAt = Files.exists(file) ? Files.getLastModifiedTime(file).toMillis() : 0;
            byte[] mine = Files.exists(file) ? Files.readAllBytes(file) : null;
            Sides now = new Sides(app.resolve(SAVES));
            if (now.isTakenInNext(now.shared.get(backup.save()), mine, changedAt)) {
                return "A newer " + Save.title(backup.save()) + " is in the shared save folder, and the next game takes it in first. Restore this backup after that.";
            }
            byte[] theirs = backups.read(backup);
            // (the same bytes replace nothing; they still go there, for the time that the Runtime goes by)
            Backup made = mine != null && !Arrays.equals(mine, theirs) ? backUp(Why.APP, backup.save(), mine, changedAt) : null;
            // (the one both sides had last would count as unchanged here, and Steam's replace what the Player has just chosen)
            String sha1 = Sha1.of(theirs);
            if (sha1.equals(record().synced(backup.save()))) change(r -> r.notSynced(backup.save()));
            replace(file, mine, theirs);
            try {
                if (backup.about().writtenAt() != 0) date(backup.save(), sha1, backup.about().writtenAt());
            } catch (IOException e) {
                // (it is restored all the same, and shows its file's time)
            }
            backups.thinOut(backup.save(), made);
            return "";
        }

        /**
         * A Save of this device's that is about to be replaced.
         *
         * @return null for what is no whole one
         */
        private Backup backUp(Why why, String save, byte[] mine, long changedAt) throws IOException {
            if (mine.length == Save.BYTES) return backups.keep(why, save, mine, record().writtenAt(save, Sha1.of(mine), changedAt));
            backups.putAside(save, mine);
            return null;
        }

        private Map<String, CloudFile> listed() throws IOException {
            Map<String, CloudFile> found = new TreeMap<>();
            for (CloudFile f : cloud.files()) {
                String name = f.name().substring(Math.max(f.name().lastIndexOf('/'), f.name().lastIndexOf('\\')) + 1);
                if (!Save.isName(name)) continue;
                // (the game names its saves alone. Were they in a folder now, new ones would be put beside them, for no PC to find)
                if (name.length() != f.name().length()) {
                    stuck(SyncNeed.STEAMS_WAY);
                    throw new Refused(State.FAILED, "Steam keeps this game's saves in a way that WhiteRecomp doesn't know. Nothing was changed.");
                }
                found.put(name.toLowerCase(Locale.ROOT), f);
            }
            if (record().stuck() == SyncNeed.STEAMS_WAY) stuck(SyncNeed.NOTHING);
            change(r -> r.steamHas(found, device.now()));
            return found;
        }

        void everySave() throws IOException {
            forgetGone();
            for (String name : record().conflicts()) {
                Look at = sides.look(name, there.get(name));
                String to = sides.decided(at, there.keySet());
                if (to != null && replaceable()) keepBoth(at, to);
            }
            for (String name : sides.names(there)) oneSave(name); // (with those that were just moved)
            wentThrough();
            if (waiting > 0) return;
            synchronized (lock) {
                boolean gameOver = mayReplace();
                boolean on = on();
                change(r -> {
                    if (notTakenIn == 0 && conflicts.isEmpty() && late == 0) r.last(device.now());
                    if (late > 0 && on) r.due(true); // (for the next time the App is opened)
                    else if (gameOver) r.due(false);
                });
            }
        }

        /** A Conflict whose saves are on neither side any more. */
        private void forgetGone() throws IOException {
            for (String name : record().conflicts()) {
                if (!sides.names(there).contains(name)) change(r -> r.noConflict(name));
            }
        }

        /** What was to be replaced was, or there was nothing to: a storage that was full takes Backups again. */
        private void wentThrough() {
            if (storageFull || record().stuck() == SyncNeed.STORAGE) stuck(SyncNeed.NOTHING);
        }

        void look() throws IOException {
            forgetGone();
            for (String name : sides.names(there)) {
                Look at = sides.look(name, there.get(name));
                remember(at);
                if (at.standing() == Standing.IN_STEP) inStep(at);
                else if (at.there() != null && at.standing() != Standing.STRANGE && at.standing() != Standing.SENT && !record().describes(at.there().sha1())) describe(at.there());
            }
        }

        /** One that the Player pressed "Send to Steam" or "Get from Steam" for. */
        void one(SaveState shown, boolean get) throws IOException {
            Look at = sides.look(shown.save(), there.get(shown.save()));
            SaveState now = sides.state(at, there.keySet());
            boolean asShown = shown.isOf(now) && (get ? now.mayGet() : now.maySend());
            Why why = at.standing() == Standing.CONFLICT ? Why.CONFLICT : Why.APP;
            if (asShown && get) take(at, why);
            else if (!asShown || !send(at, why)) leave(shown.save(), true);
            wentThrough();
            if (everythingInStep()) change(r -> r.last(device.now()));
        }

        /** @param another its number holds another save by now than the Player was shown */
        private void leave(String name, boolean another) throws IOException {
            Look now = sides.look(name, there.get(name));
            if (now.standing() == Standing.NOT_TAKEN_IN) notTakenIn++;
            else if (now.standing() == Standing.SENT) late++;
            else if (another) changed.add(name);
            if (now.standing() == Standing.CONFLICT && sides.decided(now, there.keySet()) == null) conflicts.add(now);
            remember(now);
        }

        private void inStep(Look at) throws IOException {
            synced(at.name(), at.sha1());
            // (what a sync that was cut short couldn't write down any more. Steam counts in whole seconds)
            if (at.there().changedAt() / 1000 < record().writtenAt(at.name(), at.sha1(), at.changedAt()) / 1000) date(at.name(), at.sha1(), at.there().changedAt());
        }

        private void oneSave(String name) throws IOException {
            Look at = sides.look(name, there.get(name));
            switch (at.standing()) {
                case IN_STEP: inStep(at); break;
                case ONLY_THERE:
                case CHANGED_THERE:
                    if (replaceable()) take(at, Why.APP);
                    else waiting++;
                    break;
                case ONLY_HERE:
                case CHANGED_HERE:
                    if (send(at, Why.APP)) break;
                    oneSave(name); // (Steam has another one since: from the beginning)
                    return;
                case CONFLICT:
                    if (sides.decided(at, there.keySet()) == null) conflicts.add(at);
                    else waiting++; // (the rest of it, once no game runs)
                    break;
                case NOT_TAKEN_IN: notTakenIn++; break;
                case SENT: late++; break;
                case STRANGE: strange++; break;
                case NOWHERE:
                case NOT_KNOWN:
                case KEPT_BOTH: break; // (what the Player reads, never what two saves are)
            }
            remember(at);
        }

        void answered(List<Answer> answers) throws IOException {
            List<String> moved = new ArrayList<>();
            for (Answer a : answers) {
                String name = a.shown().save();
                Look at = sides.look(name, there.get(name));
                boolean asShown = at.standing() == Standing.CONFLICT && a.shown().isOf(at.sha1(), at.there().sha1());
                if (asShown && a.keep() == Keep.STEAMS) {
                    take(at, Why.CONFLICT);
                    continue;
                }
                if (asShown && a.keep() == Keep.HERE && send(at, Why.CONFLICT)) continue;
                boolean both = asShown && a.keep() == Keep.BOTH;
                if (both) {
                    String already = sides.movedTo(at);
                    String to = already == null ? a.shown().movesTo() : already;
                    if (sides.canMove(at, to, there.keySet())) {
                        keepBoth(at, to);
                        moved.add(to);
                        continue;
                    }
                    notFree.add(a.shown());
                }
                leave(name, !both);
            }
            for (String name : moved) {
                if (sides.look(name, there.get(name)).standing() == Standing.ONLY_HERE) oneSave(name);
            }
            wentThrough();
            if (everythingInStep()) change(r -> r.last(device.now()));
        }

        private boolean everythingInStep() throws IOException {
            if (!record().conflicts().isEmpty()) return false;
            for (String name : sides.names(there)) {
                Standing s = sides.look(name, there.get(name)).standing();
                if (s != Standing.IN_STEP && s != Standing.STRANGE && s != Standing.NOWHERE) return false;
            }
            return true;
        }

        /** Whether this save waits for the Player, for when Steam isn't asked. */
        private void remember(Look at) throws IOException {
            if (at.standing() == Standing.CONFLICT) change(r -> r.conflict(at.name(), at.there()));
            else if (record().conflict(at.name()) != null) change(r -> r.noConflict(at.name()));
        }

        /** What each Conflict's save on Steam says of itself, which only its bytes do: each is fetched once. */
        private List<Conflict> described() throws IOException {
            Set<String> known = new HashSet<>();
            for (CloudFile f : there.values()) known.add(f.sha1());
            if (!record().describesOnly(known)) change(r -> r.describeOnly(known));
            List<Conflict> found = new ArrayList<>();
            for (Look at : conflicts) {
                if (!record().describes(at.there().sha1())) describe(at.there());
                found.add(sides.conflict(at, there.keySet()));
            }
            return found;
        }

        private void describe(CloudFile file) throws IOException {
            byte[] bytes;
            try {
                bytes = cloud.download(file);
            } catch (SteamException e) {
                if (e.kind() == SteamException.Kind.OTHER) return; // (the Player is asked without it, and the next sync tries again)
                throw e;
            }
            if (Sha1.of(bytes).equals(file.sha1())) change(r -> r.describe(file.sha1(), SaveDescription.of(bytes)));
        }

        // ---- the ways to replace a save, beside restore

        /** Steam's comes here. */
        private void take(Look at, Why why) throws IOException {
            byte[] theirs = download(at.name(), at.there());
            bring(at, theirs, at.mine() == null ? null : backUp(why, at.name(), at.mine(), at.changedAt()));
        }

        /**
         * This device's gets another number, and Steam's comes here under the old one. The moved one is then a Save that only this device has,
         * for the caller to send. Cut short before the first record, nothing was decided; after it, the next sync calls this again.
         *
         * @param to free, or what already holds this device's
         */
        private void keepBoth(Look at, String to) throws IOException {
            byte[] theirs = download(at.name(), at.there());
            Backup made = backUp(Why.APP, at.name(), at.mine(), at.changedAt());
            long writtenAt = record().writtenAt(at.name(), at.sha1(), at.changedAt());
            boolean moved = sides.holds(to, at.sha1());
            change(r -> {
                if (!moved) r.notSynced(to); // (what another Save there once was says nothing about this one)
                r.conflict(at.name(), at.there());
                r.both(at.name(), new SaveSyncRecord.Both(to, at.sha1(), at.there().sha1()));
                r.date(to, at.sha1(), writtenAt);
            });
            if (!moved) {
                Path file = sides.saves.resolve(to);
                replace(file, null, at.mine());
                sides.here.put(to, file);
            }
            bring(at, theirs, made);
        }

        /** Steam's, in the place of what is backed up in {@code made}; null for nothing whole. */
        private void bring(Look at, byte[] theirs, Backup made) throws IOException {
            replace(at.file(), at.mine(), theirs);
            fromSteam++;
            sides.here.put(at.name(), at.file());
            date(at.name(), at.there().sha1(), at.there().changedAt());
            settled(at.name(), at.there().sha1(), made, null);
        }

        /**
         * This device's goes to Steam.
         *
         * @return whether it did: not when Steam has another one than was looked at, which {@link #there} then has
         */
        private boolean send(Look at, Why why) throws IOException {
            CloudFile old = at.there();
            Backup made = old == null ? null : backups.keep(why, at.name(), download(at.name(), old), old.changedAt());
            // (another device may have sent one since the list came, and that one is no Backup)
            there = listed();
            CloudFile now = there.get(at.name());
            if (old == null ? now != null : now == null || !now.sha1().equals(old.sha1())) return false;
            synchronized (lock) {
                if (stopped) throw new Refused(State.STOPPED, "");
            }
            String name = old == null ? at.name() : old.name();
            long writtenAt = record().writtenAt(at.name(), at.sha1(), at.changedAt());
            cloud.upload(name, at.mine(), writtenAt);
            there.put(at.name(), new CloudFile(name, at.mine().length, at.sha1(), writtenAt));
            toSteam++;
            settled(at.name(), at.sha1(), made, old);
            return true;
        }

        /**
         * Both sides have that one now.
         *
         * @param made the Backup of the one that was replaced; null for none
         * @param onSteam what an upload has just replaced there; null for nothing
         */
        private void settled(String name, String sha1, Backup made, CloudFile onSteam) throws IOException {
            change(r -> {
                r.synced(name, sha1);
                if (onSteam != null) r.replaced(name, onSteam.sha1(), device.now());
                r.steamHas(name, there.get(name));
                r.noConflict(name);
            });
            backups.thinOut(name, made);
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

        private void date(String name, String sha1, long writtenAt) throws IOException {
            change(r -> r.date(name, sha1, writtenAt));
        }
    }

    // ---- the Randomizer

    /**
     * Every Save is backed up, then the change is made, with no Sync in between: an automatic one under way is cut short, one
     * that the Player pressed is waited for. A Save that waits in the Shared save folder, which the next game takes in, and one
     * there that this device's Save of that number differs from, are backed up too: the randomized game would write over them.
     */
    @Override
    public String backUpThen(RandomizerMod.Change change) throws IOException {
        changes.incrementAndGet();
        try {
            return backedUpThen(change);
        } finally {
            changes.decrementAndGet();
        }
    }

    /** Whether a change of the Randomizer is under way: the game waits for it, as a Sync does. */
    public boolean changing() {
        return changes.get() > 0;
    }

    private String backedUpThen(RandomizerMod.Change change) throws IOException {
        synchronized (lock) {
            if (current != null && current.automatic) current.stop();
        }
        synchronized (oneAtATime) {
            Path app = device.appFolder();
            if (app == null) return "This device's storage can't be reached now.";
            if (!mayReplace()) return "The game is running. Quit it before you change the Randomizer.";
            try {
                backUpEverySave(app);
            } catch (IOException e) {
                return "Your saves couldn't be backed up, so nothing was changed. Is this device's storage full?";
            }
            // (again: the Backups take their time, and a game that began meanwhile may have saved what is in none of them)
            if (!mayReplace()) return "The game is running. Quit it before you change the Randomizer.";
            change.make();
            return "";
        }
    }

    private void backUpEverySave(Path app) throws IOException {
        SaveBackups backups = backups(app);
        Path saves = app.resolve(SAVES);
        if (Files.exists(saves)) {
            for (Path file : Save.files(saves).values()) backUp(backups, file, false);
        }
        Path shared = device.sharedSaves();
        Map<String, Path> others = Collections.emptyMap();
        try {
            if (shared != null && Files.isDirectory(shared)) others = Save.files(shared);
        } catch (IOException e) {
            // (Android doesn't let the App see it: the game takes nothing from it then either)
        }
        for (Path file : others.values()) backUp(backups, file, true);
    }

    private void backUp(SaveBackups backups, Path file, boolean shared) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        long changedAt = Files.getLastModifiedTime(file).toMillis(); // (before its bytes: the game may write it in between)
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length == Save.BYTES) {
            backups.keep(Why.RANDOMIZER, name, bytes, record().writtenAt(name, Sha1.of(bytes), changedAt));
        } else if (!shared) {
            backups.putAside(name, bytes);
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
            if (!app.equals(backupsOf)) {
                backups = new SaveBackups(app.resolve(BACKUPS), device.lastingBackups(), app.resolve(SAVES), device::now,
                        (save, bytes, fileTime) -> record().writtenAt(save, Sha1.of(bytes), fileTime));
            }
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
                return run.restore(app, backup);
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
