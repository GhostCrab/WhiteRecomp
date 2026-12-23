// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.StorageChoice;
import io.whiterecomp.android.core.build.BuildPlan.Kind;
import io.whiterecomp.android.core.build.BuildPlan.Unit;
import io.whiterecomp.android.core.build.BuildProgress.Step;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Carries out a BuildPlan: asks whether the compiler can read the Bundle's profile, compiles what isn't compiled yet, several
 * files at once, and links the game library. One object serves one run, which {@link #stop} ends from another thread.
 *
 * <p>An object gets its own name only once it is whole and on the storage itself, so a run cut short at any moment, a power cut
 * included, leaves nothing that the next one could take for finished. A compiler that ends without a word was most likely killed for its
 * memory: it runs again after the rest, alone, as in Upstream's launcher. While the battery is low with no charger plugged in,
 * no new compiler starts.
 */
final class BuildRunner {
    /** The device round a Build. */
    interface Device {
        /** Every core, those that are parked now too. */
        int cores();

        /** In bytes. */
        long availableMemory();

        /** At {@code folder}; -1 when nobody can say. */
        long freeBytes(Path folder);

        /** The battery is low, and no charger is plugged in. */
        boolean batteryLow();

        /** In milliseconds from any beginning, going on while the device sleeps. */
        long now();

        void pause(long millis) throws InterruptedException;

        /** Whatever was written so far is on the storage itself. */
        void flush() throws IOException;
    }

    /** What a whole Build's objects and library take: 184 + 67 MB (docs/milestone-0-report.md), with a margin. */
    private static final long BUILD_BYTES = 300_000_000L;
    /** With less than this free, a program that failed failed for that. */
    private static final long FULL_BYTES = 16_000_000L;
    /** How often it looks whether the battery is still low. */
    private static final long BATTERY_MILLIS = 2000;
    /** What the headers count for beside a file's own size: on the Nova 0.8 s each, at 3.5 s for a megabyte of C (ticket 19). */
    private static final long LEAST_WEIGHT = 225_000;

    private final Path folder;
    private final Path objects;
    private final BuildPlanner planner;
    private final ProcessRunner programs;
    private final Device device;
    private final Consumer<String> log;
    private final Consumer<BuildProgress> shown;
    private final ExecutorService workers = Executors.newCachedThreadPool();
    private volatile boolean stopped;

    // ---- how far it is (all of it guarded by this)
    private final Map<Step, Long> millis = new EnumMap<>(Step.class);
    private Step step = Step.PREPARE;
    private long stepBegan;
    private int units;
    private int compiled;
    private int compiledHere;
    private int jobs;
    private long wholeWeight = 1;
    private long doneWeight; // (an earlier run's objects count too)
    private long doneHere;
    private long runningWeight;
    private int running;
    private int percent;
    private boolean paused;
    private long pausedAt;
    private long pausedMillis; // (in this step)

    /**
     * @param log each line of what it does, for the Player to share when it fails
     * @param shown told how far it is, one call at a time
     */
    BuildRunner(Path folder, BuildPlanner planner, ProcessRunner programs, Device device, Consumer<String> log, Consumer<BuildProgress> shown) {
        this.folder = folder;
        this.objects = folder.resolve("obj");
        this.planner = planner;
        this.programs = programs;
        this.device = device;
        this.log = log;
        this.shown = shown;
    }

    /** What every step took so far, pauses left out. */
    synchronized Map<Step, Long> millis() {
        return new EnumMap<>(millis);
    }

    synchronized int jobs() {
        return jobs;
    }

    synchronized int compiled() {
        return compiled;
    }

    /** Without those of an earlier run. */
    synchronized int compiledHere() {
        return compiledHere;
    }

    synchronized int units() {
        return units;
    }

    /** Ends the run as soon as it can: its programs are killed, and {@link #run} throws StoppedException. */
    void stop() {
        stopped = true;
        workers.shutdownNow();
    }

    /**
     * @return the game library, in the Build's own folder
     * @throws BuildException for whatever the Player should read
     * @throws StoppedException after {@link #stop}
     */
    Path run() throws IOException {
        try {
            return onWorkers(this::build);
        } catch (RejectedExecutionException e) { // (the workers are gone: stopped)
            throw new StoppedException();
        } catch (IOException e) {
            if (stopped) throw new StoppedException();
            if (e instanceof BuildException) throw e;
            throw new BuildException(full() ? FULL : "The Build can't go on: " + e.getMessage(), e);
        } finally {
            end();
            workers.shutdownNow();
            allGone();
        }
    }

    /** A program that is still ending could write over what the next run makes. */
    private void allGone() {
        try {
            workers.awaitTermination(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Path build() throws IOException, InterruptedException {
        begin(Step.PREPARE);
        Files.createDirectories(objects);
        for (String half : Arrays.asList(".part", ".tmp")) { // (Clang writes into a .tmp of its own first)
            for (Path left : Folders.list(objects, half)) Files.delete(left);
        }
        waitForPower();
        boolean profile = canReadTheProfile();
        int side = BuildPlanner.jobs(device.cores(), device.availableMemory());
        BuildPlan plan = planner.plan(profile, side);
        List<Unit> left = plan.toCompile();
        needRoom();
        synchronized (this) {
            jobs = side;
            units = plan.units().size();
            compiled = units - left.size();
            for (Unit u : plan.units()) wholeWeight += weight(u);
            doneWeight = wholeWeight;
            for (Unit u : left) doneWeight -= weight(u);
        }
        log.accept(units + " files, " + left.size() + " of them to compile, " + side + " at a time (" + device.cores() + " cores, "
                + (device.availableMemory() >> 20) + " MB of memory free)" + (profile ? "" : "; without the profile, which this compiler can't read"));
        begin(Step.COMPILE);
        compile(plan, left, side);
        begin(Step.LINK);
        Path library = link(plan);
        return library;
    }

    // ---- compiling

    private boolean canReadTheProfile() throws IOException, InterruptedException {
        Path source = objects.resolve("pgo_probe.c");
        Path said = objects.resolve("pgo_probe.err");
        Files.write(source, "int pgo_probe(int x) { return x + 1; }\n".getBytes(StandardCharsets.UTF_8));
        boolean reads = programs.run(planner.probe(path(source), path(objects.resolve("pgo_probe.o"))), said) == 0;
        if (!reads) logWhatItSaid(said);
        return reads;
    }

    private void compile(BuildPlan plan, List<Unit> left, int side) throws IOException {
        List<Unit> order = new ArrayList<>(left); // (the longest first: one begun last would run alone at the end)
        order.sort(Comparator.comparingLong(BuildRunner::weight).reversed());
        Queue<Unit> waiting = new ConcurrentLinkedQueue<>(order);
        Queue<Unit> again = new ConcurrentLinkedQueue<>();
        List<Future<?>> all = new ArrayList<>();
        for (int i = 0; i < Math.min(side, left.size()); i++) {
            all.add(workers.submit(() -> {
                try {
                    while (!waiting.isEmpty()) {
                        waitForPower();
                        Unit u = waiting.poll();
                        if (u != null && !compile(plan, u)) again.add(u);
                    }
                } catch (Exception e) {
                    waiting.clear(); // (the others end with what they are at)
                    throw e;
                }
                return null;
            }));
        }
        for (Future<?> one : all) result(one);
        if (!again.isEmpty()) log.accept("Compilers that stopped without a message: " + again.size() + ". They run again, one at a time.");
        for (Unit u : again) {
            onWorkers(() -> {
                waitForPower();
                if (compile(plan, u)) return null;
                throw new BuildException(full() ? FULL : "The compiler was stopped at " + u.name()
                        + ", most likely because this device ran out of memory. Close other apps and try again.");
            });
        }
    }

    /** False when the compiler ended without a word. */
    private boolean compile(BuildPlan plan, Unit u) throws IOException, InterruptedException {
        if (stopped) throw new StoppedException();
        Path object = Paths.get(u.object());
        Path part = Paths.get(u.object() + ".part");
        Path said = Paths.get(u.object() + ".err");
        long began = device.now();
        change(1, weight(u));
        boolean done = false;
        try {
            int status = programs.run(plan.compile(u, path(part)), said);
            if (status != 0) {
                Files.deleteIfExists(part);
                if (onlyKilled(said)) return false;
                log.accept(u.name() + " doesn't compile:");
                logWhatItSaid(said);
                throw new BuildException(full() ? FULL : u.name() + " doesn't compile. The log has what the compiler said.");
            }
            try (FileChannel whole = FileChannel.open(part, StandardOpenOption.WRITE)) {
                whole.force(true);
            }
            Files.move(part, object, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(said);
            done = true;
        } finally {
            if (done) finished(u);
            change(-1, -weight(u));
        }
        log.accept(String.format(Locale.ROOT, "%d/%d %s %.1f s", compiled(), units(), u.name(), (device.now() - began) / 1000.0));
        report();
        return true;
    }

    /**
     * Whether a program that failed says nothing about why. One that was killed leaves no more than its driver's own words for
     * that (game_build.sh, "worker").
     */
    private static boolean onlyKilled(Path said) throws IOException {
        for (String line : text(said).split("\n")) {
            if (!line.trim().isEmpty() && !line.contains("unable to execute command: Killed") && !line.contains("failed due to signal")) return false;
        }
        return true;
    }

    // ---- the link

    private Path link(BuildPlan plan) throws IOException, InterruptedException {
        waitForPower();
        Path list = objects.resolve("link.rsp");
        Path library = objects.resolve("libmain.so");
        Path said = objects.resolve("link.err");
        Files.write(list, plan.linkList().getBytes(StandardCharsets.UTF_8));
        Files.deleteIfExists(library);
        boolean linked = false;
        if (programs.run(plan.askForLink(path(list), path(library)), said) == 0) {
            Optional<List<String>> command = plan.link(text(said));
            linked = command.isPresent() && programs.run(command.get(), said) == 0 && Files.exists(library);
        }
        if (linked) return library;
        log.accept("The link failed:");
        logWhatItSaid(said);
        throw new BuildException(full() ? FULL : onlyKilled(said) ? "The linker was stopped, most likely because this device ran out of memory. Close other apps and try again."
                : "The game can't be put together. The log has what the linker said.");
    }

    // ---- the battery

    private void waitForPower() throws InterruptedException {
        while (device.batteryLow()) {
            boolean begins;
            synchronized (this) {
                begins = running == 0 && !paused; // (what runs already runs to its end)
                if (begins) {
                    paused = true;
                    pausedAt = device.now();
                }
            }
            if (begins) {
                log.accept("Paused: the battery is low, and no charger is plugged in.");
                report();
            }
            device.pause(BATTERY_MILLIS);
        }
        synchronized (this) {
            if (!paused) return;
            paused = false;
            pausedMillis += device.now() - pausedAt;
        }
        log.accept("Goes on.");
        report();
    }

    // ---- how far it is

    private static long weight(Unit u) {
        return u.bytes() * (u.kind() == Kind.PAGE ? 1 : 5) + LEAST_WEIGHT; // (a page is 3.5 s of simple code for each megabyte, the Runtime denser)
    }

    /** The link takes a second, but with link-time optimization twice as long as compiling (the Nova, ticket 19). */
    private long linkWeight() {
        return planner.linkTime() ? 2 * wholeWeight : wholeWeight / 100;
    }

    private void begin(Step next) {
        synchronized (this) {
            end();
            step = next;
            stepBegan = device.now();
            pausedMillis = 0;
        }
        report();
    }

    /** The step's time, once it is over. */
    private synchronized void end() {
        if (stepBegan != 0) millis.put(step, millisInStep());
        stepBegan = 0;
    }

    private long millisInStep() {
        return device.now() - stepBegan - pausedMillis;
    }

    private synchronized void change(int programs, long weight) {
        running += programs;
        runningWeight += weight;
    }

    private synchronized void finished(Unit u) {
        compiled++;
        compiledHere++;
        doneWeight += weight(u);
        doneHere += weight(u);
    }

    private synchronized void report() {
        if (step == Step.COMPILE) millis.put(step, millisInStep());
        percent = Math.max(percent, step == Step.PREPARE ? 0 : (int) Math.min(99, doneWeight * 100 / (wholeWeight + linkWeight())));
        shown.accept(new BuildProgress(step, compiled, units, percent, secondsLeft(), paused));
    }

    private long secondsLeft() {
        long half = runningWeight / 2; // (what runs now is half done, one with the other)
        long left = wholeWeight + linkWeight() - doneWeight - half;
        long time = millisInStep();
        return step != Step.COMPILE || doneHere == 0 || time < 10_000 ? -1 : left * time / (doneHere + half) / 1000;
    }

    // ---- helpers

    private static final String FULL = "This device's own storage is full. Make some room and try again.";

    private boolean full() {
        long free = device.freeBytes(folder);
        return free >= 0 && free < FULL_BYTES;
    }

    private void needRoom() throws IOException {
        long needed = BUILD_BYTES - Folders.bytes(objects); // (what is compiled already is there)
        long free = device.freeBytes(folder);
        if (free >= 0 && free < needed) {
            throw new BuildException("Not enough room on this device's own storage: " + StorageChoice.sizeRoundedUp(needed) + " needed, " + StorageChoice.size(free) + " free.");
        }
    }

    private void logWhatItSaid(Path said) throws IOException {
        String[] lines = text(said).split("\n");
        for (String line : Arrays.copyOf(lines, Math.min(lines.length, 200))) log.accept("  " + line);
    }

    private static String text(Path file) throws IOException {
        return Files.exists(file) ? new String(Files.readAllBytes(file), StandardCharsets.UTF_8) : "";
    }

    private static String path(Path file) {
        return file.toString().replace(File.separatorChar, '/');
    }

    /** On a worker, so that {@link #stop} reaches whatever it waits for. */
    private <T> T onWorkers(Callable<T> work) throws IOException {
        return result(workers.submit(work));
    }

    private static <T> T result(Future<T> work) throws IOException {
        try {
            return work.get();
        } catch (InterruptedException e) {
            throw new StoppedException();
        } catch (ExecutionException e) {
            Throwable why = e.getCause();
            if (why instanceof InterruptedException) throw new StoppedException();
            if (why instanceof IOException) throw (IOException) why;
            if (why instanceof RuntimeException) throw (RuntimeException) why;
            throw new IllegalStateException(why);
        }
    }
}
