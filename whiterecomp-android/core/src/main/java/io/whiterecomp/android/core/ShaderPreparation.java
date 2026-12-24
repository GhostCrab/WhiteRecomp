// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.Closeable;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Compiles what is missing of the known combinations, without the game being played: reads the shaders they need out of the game's files, and
 * gives them to the game's library in a process of its own, batch by batch (game-hooks/prepare.c). After each batch the library has saved
 * the driver's cache, and this notes what is in it (ShaderPack), so that being cut short at any moment costs what wasn't saved yet: a batch,
 * or with the device's own driver some seconds of work (ShaderPack).
 *
 * <p>The list of what the game's files hold ({@link Needed}, GameCombinations) is made first where there is none, and every shader that is read
 * for it is kept for the compiling: one reading of the files does for both.
 *
 * <p>A batch that ends the process is tried again in halves until the one pixel shader is found, which is left out for this driver version.
 * Where one of its vertex shaders has compiled in nothing yet, that is tried with another pixel shader first, and left out with all its
 * combinations if it ends that process too. A process that Android ends for its memory is started again without a word; a shader that always
 * ends it so is put behind all others, and left out only when nothing else is left to make. A batch of which the library made less than was
 * listed is tried once more in halves, and what still isn't made counts as left out. Nothing runs beside a game, a Build or an update
 * ({@link Device#busy}).
 */
public final class ShaderPreparation {
    /** The device round it. */
    public interface Device {
        /** Why nothing may be prepared now, in a sentence for the Player; null when nothing is in the way. */
        String busy();

        /** The battery is low, and no charger is plugged in. */
        boolean batteryLow();

        /** Where the packs are. */
        long freeBytes();

        /** In milliseconds from any beginning. */
        long now();

        /** In milliseconds since 1970. */
        long wallClock();

        void pause(long millis) throws InterruptedException;

        /** The Player wants it to end. */
        boolean stopped();

        /** It has to end at once, as the game is to start: nothing is waited for. */
        default boolean hurried() {
            return false;
        }
    }

    /** The game's files. */
    public interface Source {
        /**
         * Gives each of those shaders once, and ends when all are given. What it doesn't find it doesn't give.
         *
         * @return false when a file of the game's couldn't be read: what wasn't found may be there
         * @throws Stopped when {@code sink} or {@code progress} threw it
         */
        boolean read(Set<Long> vertex, Set<Long> pixel, Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) throws IOException;
    }

    /** What is to be made: all the combinations that the options need (ShaderNeeds), some of them known only once the game's files are read. */
    public interface Needed {
        /** Whether the game's files have to be read for their list first (GameCombinations). */
        default boolean unread() throws IOException {
            return false;
        }

        /**
         * Reads them for it, and gives every shader of the game once.
         *
         * @return false when a file of the game's couldn't be read
         * @throws Stopped when {@code sink} or {@code progress} threw it
         */
        default boolean read(Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) throws IOException {
            return true;
        }

        /** What changes with the game's files; empty when it isn't known. Asked after {@link #read}. */
        default String files() throws IOException {
            return "";
        }

        /** In the order in which they are to be compiled. */
        List<ShaderList.Combination> combinations() throws IOException;
    }

    /** Starts the game's library on a list of combinations. */
    public interface Compiler {
        /** Null when it can't be started now: Android starts it only with the App in front. */
        Session start(ShaderList todo) throws IOException;
    }

    /** One process of the game's library that compiles. */
    public interface Session {
        /** Puts bytes into the stream; an IOException when the process is gone. */
        void send(byte[] bytes) throws IOException;

        /** The status, or null before there is one. */
        PrepareStatus status();

        /** True also while it is still starting. */
        boolean alive();

        /** How it ended; only once it is not {@link #alive}. */
        End end();

        /** Ends it at once. */
        void kill();
    }

    /** How a process ended. */
    public enum End {
        /** By itself, with a fault: a signal or the Runtime's crash handler. */
        CRASHED,
        /** Android ended it for memory. */
        NO_MEMORY,
        /** Nobody says why, or somebody ended it. */
        UNKNOWN
    }

    /**
     * How a process ended, from Android's record of it (ApplicationExitInfo's reason and status, as LastGame.java reads them); UNKNOWN when it
     * has none.
     */
    public static End end(int reason, int status) {
        switch (reason) {
            case 4: case 5: case 6: case 7: // (crash, native crash, not responding, failed to start)
                return End.CRASHED;
            case 1: // (it ended itself: 3 is the Runtime's own crash handler)
                return status == 0 ? End.UNKNOWN : End.CRASHED;
            case 2: // (a signal; 9 is nearly always memory)
                return status == 9 ? End.NO_MEMORY : End.CRASHED;
            case 3:
                return End.NO_MEMORY;
            default:
                return End.UNKNOWN;
        }
    }

    public enum Stage { READING, STARTING, COMPILING, WAITING, PAUSED }

    /**
     * How far it is.
     *
     * @param done combinations made of {@code total}, those made before this run among them; while {@link Stage#READING}, files looked at
     * @param secondsLeft about how long it still takes; -1 before anything can be said
     */
    public record Progress(Stage stage, long done, long total, long secondsLeft) {
        public int percent() {
            return total <= 0 ? 0 : (int) (done * 100 / total);
        }

        /** In a line for the Player, in the notification, in the manner of a Build's (BuildProgress). */
        public String line() {
            if (stage == Stage.READING) return step() + " " + percent() + " %";
            if (stage != Stage.COMPILING) return step();
            return percent() + " %, " + step() + (timeLeft().isEmpty() ? "" : ", " + timeLeft());
        }

        /** What is being done, for the page, which has the share and the time left in places of their own. */
        public String step() {
            switch (stage) {
                case READING: return "Reading the game's files first\u2026";
                case STARTING: return "Starting\u2026";
                case WAITING: return "Waiting: open WhiteRecomp to go on.";
                case PAUSED: return "Paused: the battery is low. It goes on once a charger is plugged in.";
                default: return String.format(Locale.US, "%,d of %,d combinations", done, total);
            }
        }

        /** Empty while nothing can be said. */
        public String timeLeft() {
            if (stage != Stage.COMPILING || secondsLeft < 0) return "";
            return secondsLeft < 60 ? "less than a minute left" : "about " + (secondsLeft + 30) / 60 + " min left";
        }
    }

    public enum Kind { DONE, STOPPED, PROBLEM }

    /** @param problem a sentence for the Player; empty unless it is a PROBLEM */
    public record Result(Kind kind, String problem) {}

    /** Thrown through the reading of the game's files when the Player wants it to end. */
    public static final class Stopped extends RuntimeException {}

    /** Combinations in a batch at least: at some hundred a second, what a cut costs is a second or two. */
    static final int BATCH = 150;
    /** What a reading for the list takes: the code of all the game's shaders, 80 MB, and the list, 15 MB. */
    static final long LIST_BYTES = 150_000_000;
    private static final String NO_MEMORY = "Not enough memory to compile. Close other apps and try again.";
    private static final String UNREADABLE = "A file of the game couldn't be read. Check the game's files on the Storage page.";
    /** What stays free. */
    static final long SPARE_BYTES = 200_000_000;
    /** A process that makes no progress for this long hangs. */
    static final long HANG_MILLIS = 120_000;
    /** How long the library may take over its last saving, of a cache of hundreds of megabytes. */
    private static final long SAVE_MILLIS = 30_000;
    private static final long LOOK_MILLIS = 200;
    private static final long WAIT_MILLIS = 1000;

    private final Device device;
    private final Source source;
    private final Compiler compiler;
    private final ShaderPack pack;
    private final Consumer<Progress> shown;
    private final Needed needs;
    private List<ShaderList.Combination> needed;
    private final String antiAliasing;
    private Code code; // (the shaders read so far)
    private boolean allRead; // (every shader of the game has been read: what isn't here isn't in the files)
    private int startStrikes;
    private boolean deferredSinceSuccess; // (a shader was put behind the others for memory, and no batch has been made since)
    private final Set<Long> proven = new HashSet<>(); // (vertex shaders that have compiled in this run)
    private long compileMillis;
    private long compiled;

    /**
     * @param pack of the driver to prepare for, in its present version
     * @param needed what the options need
     * @param antiAliasing the option's value that it is for
     */
    public ShaderPreparation(Device device, Source source, Compiler compiler, ShaderPack pack, Needed needed, String antiAliasing, Consumer<Progress> shown)
            throws IOException {
        this.device = device;
        this.source = source;
        this.compiler = compiler;
        this.pack = pack;
        this.needs = needed;
        this.antiAliasing = antiAliasing;
        this.shown = shown;
        pack.see();
    }

    public Result run() throws IOException, InterruptedException {
        try (Code read = new Code(pack.scratch())) {
            code = read;
            boolean whole = true;
            if (needs.unread()) {
                if (device.stopped()) return stopped();
                String why = device.busy();
                if (why != null) return problem(why);
                if (device.freeBytes() < LIST_BYTES + SPARE_BYTES) return noSpace(LIST_BYTES + SPARE_BYTES);
                waitForPower(() -> new ShaderPack.Standing(0, 0, 0, 0, new ShaderList()));
                whole = needs.read(this::keep, this::reading);
                allRead = whole;
            }
            needed = needs.combinations();
            pack.files(needs.files());
            while (true) {
                if (device.stopped()) return stopped();
                ShaderPack.Standing now = pack.standing(needed);
                if (now.missing().size() == 0) {
                    if (!whole) return problem(UNREADABLE); // (the list may lack some: the earlier version's pack stays too)
                    if (now.known() > 0) pack.finished(antiAliasing); // (with no list to go by, an earlier version's pack stays)
                    return new Result(Kind.DONE, "");
                }
                String why = device.busy();
                if (why != null) return problem(why);
                // (an earlier version's pack stays meanwhile, and takes its room already)
                long space = pack.roomFor(now.missing().size()) + SPARE_BYTES;
                if (device.freeBytes() < space) return noSpace(space);
                waitForPower(() -> now);
                if (!read(now)) return problem(UNREADABLE);
                ShaderPack.Standing rest = pack.standing(needed);
                if (rest.missing().size() == 0) continue;
                String failed = compile(rest);
                if (failed != null) return problem(failed);
            }
        } catch (Stopped e) {
            return stopped();
        }
    }

    private static Result stopped() {
        return new Result(Kind.STOPPED, "");
    }

    private static Result problem(String why) {
        return new Result(Kind.PROBLEM, why);
    }

    private Result noSpace(long space) throws IOException {
        return problem(noSpaceSentence(space));
    }

    private String noSpaceSentence(long space) throws IOException {
        return "Not enough free space. Preparing needs about " + StorageChoice.sizeRoundedUp(space) + " free; make some room and try again."
                + (pack.earlier().isPresent() ? " Purge would delete the pack of the earlier driver version." : "");
    }

    /** A shader as it is read. */
    private void keep(GameShaders.Shader shader) {
        code.put(shader);
        if (device.stopped()) throw new Stopped();
    }

    private void reading(int done, int of) {
        if (device.stopped()) throw new Stopped();
        shown.accept(new Progress(Stage.READING, done, of, -1));
    }

    /** @param standing asked for only while paused: it goes through the whole list */
    private void waitForPower(Supplier<ShaderPack.Standing> standing) throws InterruptedException {
        if (!device.batteryLow()) return;
        ShaderPack.Standing now = standing.get();
        do {
            shown.accept(new Progress(Stage.PAUSED, now.ready(), now.known(), -1));
            device.pause(WAIT_MILLIS * 2);
            if (device.stopped()) throw new Stopped();
        } while (device.batteryLow());
    }

    /** The shaders that the missing combinations need and that aren't here yet. */
    private boolean read(ShaderPack.Standing now) throws IOException {
        Set<Long> vertex = new HashSet<>();
        Set<Long> pixel = new HashSet<>();
        for (ShaderList.Combination c : now.missing().combinations()) {
            if (!code.has(c.vertex())) vertex.add(c.vertex());
            if (!code.has(c.pixel())) pixel.add(c.pixel());
        }
        if (vertex.isEmpty() && pixel.isEmpty()) return true;
        // (the Runtime's own shaders, on the recorded lists, mustn't cost a second reading of the files)
        boolean whole = allRead || source.read(vertex, pixel, this::keep, this::reading);
        vertex.removeIf(code::has);
        pixel.removeIf(code::has);
        if (vertex.isEmpty() && pixel.isEmpty()) return true;
        if (!whole) return false;
        Set<Long> absent = new HashSet<>(vertex);
        absent.addAll(pixel);
        pack.absent(absent);
        return true;
    }

    /** One process's worth: until all is made, or it ends. @return a problem that ends the preparing, or null to go on */
    private String compile(ShaderPack.Standing now) throws IOException, InterruptedException {
        List<ShaderList.Combination> missing = now.missing().combinations();
        List<List<ShaderList.Combination>> batches = batches(missing);
        if (device.stopped()) throw new Stopped();
        shown.accept(new Progress(Stage.STARTING, now.ready(), now.known(), -1));
        Session session = compiler.start(ShaderList.of(batches.stream().flatMap(List::stream).collect(Collectors.toList())));
        if (session == null) {
            shown.accept(new Progress(Stage.WAITING, now.ready(), now.known(), -1));
            device.pause(WAIT_MILLIS);
            return null;
        }
        try {
            long madeBefore = 0;
            long failedBefore = 0;
            try {
                session.send(PrepareStream.start());
            } catch (IOException gone) {
                PrepareStatus status = session.status();
                return status != null && status.state().equals("failed") ? sentence(status.why()) : startFailed(session);
            }
            report(now, 0);
            Set<Long> vertices = new HashSet<>(); // (those this process has)
            int sent = 0;
            int handled = 0; // (of the missing ones: counted here, as the whole list is too long to go through after every batch)
            ArrayDeque<Compiled> unsaved = new ArrayDeque<>(); // (compiled, and not yet on the storage for good)
            for (List<ShaderList.Combination> batch : batches) {
                if (device.stopped()) {
                    finish(session, unsaved, sent);
                    throw new Stopped();
                }
                String why = device.busy();
                if (why != null) return why;
                waitForPower(() -> pack.standing(needed));
                // (Mesa drops what it can't write without a word: nothing is begun that there mightn't be room for)
                long room = SPARE_BYTES + pack.roomFor(batch.size());
                if (device.freeBytes() < room) {
                    finish(session, unsaved, sent);
                    return noSpaceSentence(SPARE_BYTES + pack.roomFor(missing.size() - handled));
                }
                long began = device.now();
                try {
                    for (ShaderList.Combination c : batch) {
                        if (vertices.add(c.vertex())) session.send(PrepareStream.shader(code.get(c.vertex(), false)));
                    }
                    for (long p : pixels(batch)) session.send(PrepareStream.shader(code.get(p, true)));
                    session.send(PrepareStream.endOfBatch());
                } catch (IOException gone) {
                    // (how it ended says why)
                }
                sent++;
                Outcome outcome = await(session, sent);
                if (outcome.kind == OutcomeKind.STOPPED) {
                    finish(session, unsaved, sent - 1); // (this one isn't noted: it may have been cut short)
                    throw new Stopped();
                }
                if (outcome.kind == OutcomeKind.PROBLEM) return outcome.why;
                if (outcome.kind == OutcomeKind.SHORT_OF_MEMORY) {
                    // (the library saved what it had and ended: another goes on with the rest)
                    PrepareStatus last = session.status();
                    boolean compiledToo = last.batches() >= sent; // (else it ended before this batch)
                    int noted = sent - 1;
                    if (compiledToo) {
                        int refused = refused(batch, last.made() - madeBefore, last.failed() - failedBefore);
                        if (refused >= 0) {
                            unsaved.add(new Compiled(batch, refused));
                            noted = sent;
                        }
                    }
                    note(unsaved, noted, last.saved());
                    return last.saved() > 0 || ++startStrikes < 3 ? null : NO_MEMORY;
                }
                if (outcome.kind != OutcomeKind.MADE) {
                    PrepareStatus status = session.status();
                    if (sent == 1 && (status == null || status.state().equals("starting"))) return startFailed(session);
                    batchEnded(batch, outcome.end);
                    return startStrikes >= 3 ? NO_MEMORY : null;
                }
                // (the storage filled while it was at work: what it says is made may not be there)
                if (device.freeBytes() < SPARE_BYTES / 2) return noSpaceSentence(SPARE_BYTES + pack.roomFor(missing.size() - handled));
                PrepareStatus status = session.status();
                if (sent == 1 && status.made() + status.failed() == 0 && pack.madeCount() == 0 && !pack.retried().containsAll(pixels(batch))) {
                    return "The game's library compiled nothing. A new Build may help.";
                }
                int refused = refused(batch, status.made() - madeBefore, status.failed() - failedBefore);
                if (refused < 0) {
                    end(session, unsaved, sent - 1);
                    return null;
                }
                madeBefore = status.made();
                failedBefore = status.failed();
                unsaved.add(new Compiled(batch, refused));
                startStrikes = 0;
                deferredSinceSuccess = false;
                batch.forEach(c -> proven.add(c.vertex()));
                compileMillis += device.now() - began;
                compiled += batch.size();
                if (!pack.suspects().isEmpty() && pack.suspects().get(0).equals(new ArrayList<>(pixels(batch)))) {
                    pack.probe(0);
                    pack.halving(pack.suspects().subList(1, pack.suspects().size()), 0);
                }
                note(unsaved, sent, status.saved());
                handled += batch.size();
                report(now, handled);
            }
            end(session, unsaved, sent);
            return null;
        } finally {
            session.kill();
        }
    }

    /**
     * How many of a compiled batch count as not taken: those the driver refused, and those the library passed over without a word (a
     * combination it can't use, a shader it couldn't translate). The first time something is passed over, the batch isn't noted and its
     * halves are put first, for another process to try once more: -1.
     *
     * @param made and {@code failed}: by the batch
     */
    private int refused(List<ShaderList.Combination> batch, long made, long failed) throws IOException {
        long passedOver = Math.max(0, batch.size() - made - failed);
        List<Long> pixels = new ArrayList<>(pixels(batch));
        if (passedOver == 0 || pack.retried().containsAll(pixels)) return (int) (failed + passedOver);
        List<List<Long>> groups = new ArrayList<>(pack.suspects());
        if (!groups.isEmpty() && groups.get(0).equals(pixels)) groups.remove(0);
        halve(groups, pixels);
        pack.retry(pixels);
        pack.probe(0);
        pack.halving(groups, 0);
        return -1;
    }

    /** Puts the group first, in halves where it can be halved. */
    private static void halve(List<List<Long>> groups, List<Long> pixels) {
        if (pixels.size() < 2) {
            groups.add(0, pixels);
            return;
        }
        groups.add(0, pixels.subList(pixels.size() / 2, pixels.size()));
        groups.add(0, pixels.subList(0, pixels.size() / 2));
    }

    /** A status's reason as the Player reads it. */
    private static String sentence(String why) {
        if (why.contains("not the pinned release")) {
            return "This isn't the release of the game that WhiteRecomp knows, so its shaders can't be prepared.";
        }
        return "The game's library couldn't compile: " + why + ".";
    }

    /**
     * Ends the stream, at which the library saves what it hasn't yet, and notes what it says is saved. What isn't noted is made again.
     */
    private void end(Session session, ArrayDeque<Compiled> unsaved, int sent) throws IOException, InterruptedException {
        try {
            session.send(PrepareStream.end());
            for (long from = device.now(); session.alive() && !device.hurried() && device.now() - from < SAVE_MILLIS;) device.pause(LOOK_MILLIS);
        } catch (IOException gone) {
            // (as above)
        }
        PrepareStatus last = session.status();
        if (last != null) note(unsaved, sent, last.state().equals("done") ? sent : last.saved());
    }

    /** When the Player stops it: only where something compiled waits to be saved is the library given the time. */
    private void finish(Session session, ArrayDeque<Compiled> unsaved, int noted) throws IOException, InterruptedException {
        if (!unsaved.isEmpty() && !device.hurried()) end(session, unsaved, noted);
    }

    private record Compiled(List<ShaderList.Combination> batch, int refused) {}

    /** Notes the batches that are saved by now: the first {@code saved} of the {@code sent}. */
    private void note(ArrayDeque<Compiled> unsaved, int sent, long saved) throws IOException {
        while (!unsaved.isEmpty() && sent - unsaved.size() < saved) {
            Compiled done = unsaved.removeFirst();
            pack.made(ShaderList.of(done.batch), done.refused, device.wallClock());
        }
    }

    private String startFailed(Session session) {
        return ++startStrikes >= 3 ? "The game's library can't start to compile. Build the game again, or try later." : null;
    }

    private void report(ShaderPack.Standing now, int handled) {
        int missing = now.missing().size() - handled;
        long left = compiled == 0 ? -1 : missing * compileMillis / compiled / 1000;
        shown.accept(new Progress(Stage.COMPILING, now.known() - now.leftOut() - missing, now.known() - now.leftOut(), left));
    }

    private enum OutcomeKind { MADE, ENDED, SHORT_OF_MEMORY, STOPPED, PROBLEM }

    private static final class Outcome {
        final OutcomeKind kind;
        final End end;
        final String why;

        Outcome(OutcomeKind kind, End end, String why) {
            this.kind = kind;
            this.end = end;
            this.why = why;
        }
    }

    /** Until the batch is made, or the process is over. */
    private Outcome await(Session session, int batch) throws InterruptedException {
        long changed = device.now();
        PrepareStatus last = null;
        while (true) {
            boolean alive = session.alive(); // (asked before the status: what a process wrote as it ended counts)
            PrepareStatus status = session.status();
            if (status != null && status.state().equals("memory")) return new Outcome(OutcomeKind.SHORT_OF_MEMORY, null, "");
            if (status != null && status.batches() >= batch) return new Outcome(OutcomeKind.MADE, null, "");
            if (status != null && status.state().equals("failed")) {
                if (status.why().equals("no memory")) return new Outcome(OutcomeKind.ENDED, End.NO_MEMORY, "");
                if (!status.why().equals("the stream ended early")) {
                    return new Outcome(OutcomeKind.PROBLEM, null, sentence(status.why()));
                }
                return new Outcome(OutcomeKind.ENDED, End.UNKNOWN, "");
            }
            // (a process that was ended because the Player wants it so says nothing against a shader)
            if (!alive) return device.stopped() ? new Outcome(OutcomeKind.STOPPED, null, "") : new Outcome(OutcomeKind.ENDED, session.end(), "");
            if (device.stopped()) return new Outcome(OutcomeKind.STOPPED, null, "");
            if (status != null && !status.equals(last)) {
                last = status;
                changed = device.now();
            }
            if (device.now() - changed > HANG_MILLIS) {
                session.kill();
                return new Outcome(OutcomeKind.ENDED, End.CRASHED, "");
            }
            device.pause(LOOK_MILLIS);
        }
    }

    /**
     * What to do about a batch whose process ended: a fault halves it, and a single shader that has ended two processes is left out, unless one
     * of its vertex shaders is still to be cleared. Memory gets a second try as it is first.
     */
    private void batchEnded(List<ShaderList.Combination> batch, End end) throws IOException {
        List<Long> pixels = new ArrayList<>(pixels(batch));
        List<List<Long>> groups = new ArrayList<>(pack.suspects());
        boolean same = !groups.isEmpty() && groups.get(0).equals(pixels);
        if (same) groups.remove(0);
        int strikes = (same ? pack.strikes() : 0) + 1;
        int split = end == End.CRASHED ? 1 : 2;
        int out = end == End.CRASHED ? 2 : 3;
        if (pixels.size() > 1 && strikes >= split) {
            halve(groups, pixels);
            pack.probe(0);
            strikes = 0;
        } else if (strikes < out) {
            groups.add(0, pixels);
        } else if (end == End.NO_MEMORY) {
            strikes = 0;
            forMemory(pixels.get(0), groups);
        } else if (same && pack.probe() != 0) {
            // (the vertex shader ended the process with another pixel shader too)
            pack.leaveOutVertex(pack.probe());
            pack.probe(0);
            strikes = 0;
        } else {
            blame(batch, pixels.get(0), groups);
            strikes = 0;
        }
        pack.halving(groups, strikes);
    }

    /** A pixel shader alone has ended two processes: it is left out, or first one of its vertex shaders is tried with another. */
    private void blame(List<ShaderList.Combination> batch, long pixel, List<List<Long>> groups) throws IOException {
        Set<Long> cleared = new HashSet<>(proven);
        needed.stream().filter(pack::isMade).forEach(c -> cleared.add(c.vertex()));
        long vertex = batch.stream().map(ShaderList.Combination::vertex).filter(v -> !cleared.contains(v)).findFirst().orElse(0L);
        if (vertex == 0) {
            pack.leaveOut(pixel);
            return;
        }
        // (the other pixel shader is one that isn't under suspicion itself, where there is such a one)
        Set<Long> suspected = groups.stream().flatMap(List::stream).collect(Collectors.toSet());
        List<Long> others = pack.standing(needed).missing().combinations().stream().filter(c -> c.vertex() == vertex && c.pixel() != pixel)
                .map(ShaderList.Combination::pixel).collect(Collectors.toList());
        Long other = others.stream().filter(p -> !suspected.contains(p)).findFirst().orElse(others.isEmpty() ? null : others.get(0));
        if (other == null) {
            pack.leaveOutVertex(vertex);
            return;
        }
        groups.add(0, Collections.singletonList(pixel));
        groups.add(0, Collections.singletonList(other));
        pack.probe(vertex);
    }

    /**
     * A pixel shader alone has ended three processes for memory. It goes behind all others; when only such are left, and others have been
     * made, it is left out. Two put behind with nothing made between them say that the memory is short, not that a shader needs too much.
     */
    private void forMemory(long pixel, List<List<Long>> groups) throws IOException {
        boolean before = pack.deferred().contains(pixel);
        boolean onlySuchLeft = pack.standing(needed).missing().combinations().stream().allMatch(c -> pack.deferred().contains(c.pixel()));
        if (before && onlySuchLeft && pack.madeCount() > 0) {
            pack.leaveOut(pixel);
        } else if (before && onlySuchLeft || !before && deferredSinceSuccess) {
            groups.add(0, Collections.singletonList(pixel));
            startStrikes = 3;
        } else {
            pack.defer(pixel);
            deferredSinceSuccess = true;
        }
    }

    private static Set<Long> pixels(List<ShaderList.Combination> batch) {
        return batch.stream().map(ShaderList.Combination::pixel).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    /**
     * Those being halved first, each alone; then the rest, all of a pixel shader's together, {@link #BATCH} or more to a batch; behind them
     * those that ended a process for memory, each alone. A large cache takes long to save, so the batches grow with what is in it.
     */
    private List<List<ShaderList.Combination>> batches(List<ShaderList.Combination> missing) {
        Map<Long, List<ShaderList.Combination>> byPixel = new LinkedHashMap<>();
        for (ShaderList.Combination c : missing) byPixel.computeIfAbsent(c.pixel(), p -> new ArrayList<>()).add(c);
        List<List<ShaderList.Combination>> batches = new ArrayList<>();
        long trial = pack.probe();
        for (List<Long> group : pack.suspects()) {
            List<ShaderList.Combination> batch = new ArrayList<>();
            for (long p : group) {
                List<ShaderList.Combination> its = byPixel.get(p);
                if (its == null) continue;
                long probe = trial;
                if (probe != 0) {
                    // (of the first alone, only what the vertex shader on trial draws with)
                    List<ShaderList.Combination> tried = its.stream().filter(c -> c.vertex() == probe).collect(Collectors.toList());
                    if (!tried.isEmpty()) {
                        batch.addAll(tried);
                        List<ShaderList.Combination> rest = its.stream().filter(c -> c.vertex() != probe).collect(Collectors.toList());
                        byPixel.put(p, rest);
                        if (rest.isEmpty()) byPixel.remove(p);
                        continue;
                    }
                }
                batch.addAll(its);
                byPixel.remove(p);
            }
            trial = 0;
            if (!batch.isEmpty()) batches.add(batch);
        }
        List<List<ShaderList.Combination>> last = new ArrayList<>();
        for (long p : pack.deferred()) {
            List<ShaderList.Combination> its = byPixel.remove(p);
            if (its != null) last.add(its);
        }
        int before = pack.madeCount();
        List<ShaderList.Combination> batch = new ArrayList<>();
        for (List<ShaderList.Combination> its : byPixel.values()) {
            batch.addAll(its);
            if (batch.size() >= Math.max(BATCH, before / 25)) {
                batches.add(batch);
                before += batch.size();
                batch = new ArrayList<>();
            }
        }
        if (!batch.isEmpty()) batches.add(batch);
        batches.addAll(last);
        return batches;
    }

    /** The shaders read from the game's files, kept in a file while they are being compiled: all of them are too much to hold. */
    private static final class Code implements Closeable {
        private final Path path;
        private final RandomAccessFile file;
        private final Map<Long, long[]> at = new HashMap<>(); // (each one's place and length)

        Code(Path path) throws IOException {
            this.path = path;
            Files.createDirectories(path.getParent());
            Files.deleteIfExists(path);
            file = new RandomAccessFile(path.toFile(), "rw");
        }

        boolean has(long hash) {
            return at.containsKey(hash);
        }

        void put(GameShaders.Shader shader) {
            try {
                at.put(shader.hash(), new long[] {file.length(), shader.code().length});
                file.seek(file.length());
                file.write(shader.code());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        GameShaders.Shader get(long hash, boolean pixel) throws IOException {
            long[] place = at.get(hash);
            byte[] code = new byte[(int) place[1]];
            file.seek(place[0]);
            file.readFully(code);
            return new GameShaders.Shader(hash, pixel, code);
        }

        @Override
        public void close() throws IOException {
            file.close();
            Files.deleteIfExists(path);
        }
    }
}
