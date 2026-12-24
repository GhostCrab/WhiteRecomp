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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Compiles what is missing of the known combinations, without the game being played: reads the shaders they need out of the game's files, and
 * gives them to the game's library in a process of its own, batch by batch (game-hooks/prepare.c). After each batch the library has saved
 * the driver's cache, and this notes what is in it (ShaderPack), so that being cut short at any moment costs one batch at most.
 *
 * <p>A batch that ends the process is tried again in halves until the one pixel shader is found, which is left out for this driver version.
 * A process that Android ends for its memory is started again without a word. Nothing runs beside a game, a Build or an update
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
    /** A combination's share of the cache, measured 18.5 KB (ticket 69), and what stays free. */
    static final long BYTES_EACH = 20_000, SPARE_BYTES = 200_000_000;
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
    private final List<ShaderList.Combination> needed;
    private final String antiAliasing;
    private Code code; // (the shaders read so far)
    private int startStrikes;
    private long compileMillis;
    private long compiled;

    /**
     * @param pack of the driver to prepare for, in its present version
     * @param needed the combinations that the options need (ShaderNeeds)
     * @param antiAliasing the option's value that they are for
     */
    public ShaderPreparation(Device device, Source source, Compiler compiler, ShaderPack pack, List<ShaderList.Combination> needed, String antiAliasing, Consumer<Progress> shown)
            throws IOException {
        this.device = device;
        this.source = source;
        this.compiler = compiler;
        this.pack = pack;
        this.needed = needed;
        this.antiAliasing = antiAliasing;
        this.shown = shown;
        pack.see();
    }

    public Result run() throws IOException, InterruptedException {
        try (Code read = new Code(pack.scratch())) {
            code = read;
            while (true) {
                if (device.stopped()) return stopped();
                ShaderPack.Standing now = pack.standing(needed);
                if (now.missing().size() == 0) {
                    if (now.known() > 0) pack.finished(antiAliasing); // (with no list to go by, an earlier version's pack stays)
                    return new Result(Kind.DONE, "");
                }
                String why = device.busy();
                if (why != null) return problem(why);
                // (an earlier version's pack stays meanwhile, and takes its room already)
                long space = pack.writtenBytes() + now.missing().size() * BYTES_EACH + SPARE_BYTES;
                if (device.freeBytes() < space) {
                    return problem("Not enough free space. Preparing needs about " + StorageChoice.sizeRoundedUp(space) + " free; make some room and try again."
                            + (pack.earlier().isPresent() ? " Purge would delete the pack of the earlier driver version." : ""));
                }
                waitForPower(now);
                if (!read(now)) return problem("A file of the game couldn't be read. Check the game's files on the Storage page.");
                now = pack.standing(needed);
                if (now.missing().size() == 0) continue;
                String failed = compile(now);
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

    private void waitForPower(ShaderPack.Standing now) throws InterruptedException {
        while (device.batteryLow()) {
            shown.accept(new Progress(Stage.PAUSED, now.ready(), now.known(), -1));
            device.pause(WAIT_MILLIS * 2);
            if (device.stopped()) throw new Stopped();
        }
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
        boolean whole = source.read(vertex, pixel, s -> {
            code.put(s);
            if (device.stopped()) throw new Stopped();
        }, (done, of) -> {
            if (device.stopped()) throw new Stopped();
            shown.accept(new Progress(Stage.READING, done, of, -1));
        });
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
        shown.accept(new Progress(Stage.STARTING, now.ready(), now.known(), -1));
        Session session = compiler.start(ShaderList.of(batches.stream().flatMap(List::stream).collect(Collectors.toList())));
        if (session == null) {
            shown.accept(new Progress(Stage.WAITING, now.ready(), now.known(), -1));
            device.pause(WAIT_MILLIS);
            return null;
        }
        try {
            long failedBefore = 0;
            try {
                session.send(PrepareStream.start());
                Set<Long> vertex = missing.stream().map(ShaderList.Combination::vertex).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
                for (long v : vertex) session.send(PrepareStream.shader(code.get(v, false)));
            } catch (IOException gone) {
                return startFailed(session);
            }
            report(pack.standing(needed), 0);
            int sent = 0;
            ArrayDeque<Compiled> unsaved = new ArrayDeque<>(); // (compiled, and not yet on the storage for good)
            for (List<ShaderList.Combination> batch : batches) {
                if (device.stopped()) {
                    finish(session, unsaved, sent);
                    throw new Stopped();
                }
                String why = device.busy();
                if (why != null) return why;
                waitForPower(pack.standing(needed));
                long began = device.now();
                try {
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
                    if (compiledToo) unsaved.add(new Compiled(batch, (int) (last.failed() - failedBefore)));
                    note(unsaved, compiledToo ? sent : sent - 1, last.saved());
                    return last.saved() > 0 || ++startStrikes < 3 ? null : "Not enough memory to compile. Close other apps and try again.";
                }
                if (outcome.kind != OutcomeKind.MADE) {
                    PrepareStatus status = session.status();
                    if (sent == 1 && (status == null || status.state().equals("starting"))) return startFailed(session);
                    batchEnded(batch, outcome.end);
                    return startStrikes >= 3 ? "Not enough memory to compile. Close other apps and try again." : null;
                }
                PrepareStatus status = session.status();
                if (sent == 1 && status.made() + status.failed() == 0) return "The game's library compiled nothing. A new Build may help.";
                unsaved.add(new Compiled(batch, (int) (status.failed() - failedBefore)));
                failedBefore = status.failed();
                startStrikes = 0;
                compileMillis += device.now() - began;
                compiled += batch.size();
                if (!pack.suspects().isEmpty() && pack.suspects().get(0).equals(new ArrayList<>(pixels(batch)))) {
                    pack.halving(pack.suspects().subList(1, pack.suspects().size()), 0);
                }
                note(unsaved, sent, status.saved());
                report(pack.standing(needed), unsaved.stream().mapToInt(c -> c.batch.size()).sum());
            }
            end(session, unsaved, sent);
            return null;
        } finally {
            session.kill();
        }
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

    private void report(ShaderPack.Standing now, int unsaved) {
        int missing = now.missing().size() - unsaved;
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
                    return new Outcome(OutcomeKind.PROBLEM, null, "The game's library couldn't compile: " + status.why() + ".");
                }
                return new Outcome(OutcomeKind.ENDED, End.UNKNOWN, "");
            }
            if (!alive) return new Outcome(OutcomeKind.ENDED, session.end(), "");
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
     * What to do about a batch whose process ended: a fault halves it, and a single shader that has ended two processes is left out. Memory gets
     * a second try as it is first, and is never a shader's fault.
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
            groups.add(0, pixels.subList(pixels.size() / 2, pixels.size()));
            groups.add(0, pixels.subList(0, pixels.size() / 2));
            strikes = 0;
        } else if (strikes >= out && end != End.NO_MEMORY) {
            pack.leaveOut(pixels.get(0));
            strikes = 0;
        } else {
            groups.add(0, pixels);
            if (end == End.NO_MEMORY && strikes >= out) startStrikes = 3;
        }
        pack.halving(groups, strikes);
    }

    private static Set<Long> pixels(List<ShaderList.Combination> batch) {
        return batch.stream().map(ShaderList.Combination::pixel).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    /**
     * Those being halved first, each alone; then the rest, all of a pixel shader's together, {@link #BATCH} or more to a batch. A large cache
     * takes long to save, so the batches grow with what is in it.
     */
    private List<List<ShaderList.Combination>> batches(List<ShaderList.Combination> missing) {
        Map<Long, List<ShaderList.Combination>> byPixel = new LinkedHashMap<>();
        for (ShaderList.Combination c : missing) byPixel.computeIfAbsent(c.pixel(), p -> new ArrayList<>()).add(c);
        List<List<ShaderList.Combination>> batches = new ArrayList<>();
        for (List<Long> group : pack.suspects()) {
            List<ShaderList.Combination> batch = new ArrayList<>();
            for (long p : group) {
                List<ShaderList.Combination> its = byPixel.remove(p);
                if (its != null) batch.addAll(its);
            }
            if (!batch.isEmpty()) batches.add(batch);
        }
        int before = pack.made().size();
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
