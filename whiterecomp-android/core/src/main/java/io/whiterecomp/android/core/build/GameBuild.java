// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import io.whiterecomp.android.core.BuildRecord;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.GameRun;
import io.whiterecomp.android.core.Prepare;
import io.whiterecomp.android.core.build.BuildHistory.Entry;
import io.whiterecomp.android.core.build.BuildHistory.Result;
import io.whiterecomp.android.core.fetch.StoppedException;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.function.Consumer;

/**
 * One **Build** of the game from beginning to end: it carries out the plan (BuildRunner.java) in Prepare's folder, puts the game
 * library in its place, writes the record beside it (BuildRecord.java) and keeps the Build in the history (BuildHistory.java).
 *
 * <p>In {@link #FOLDER} two more files tell the Launcher's process about it: {@code now.txt}, how far it is, and {@code wanted.txt}, there from the moment
 * the Player asks for a Build, or setup does (SetupFlow), until it is done, failed or cancelled. A Build that was cut short, by a crash or a restart
 * of the device, leaves it, and so goes on: with the objects that it had.
 */
public final class GameBuild {
    /** The device round a Build. */
    public interface Device extends BuildRunner.Device {
        /** In milliseconds since 1970. */
        long wallClock();

        /** Whether a game runs now, from the library before. */
        boolean gameRuns();

        /** The App's version and the device, for the head of the log. */
        String describe();
    }

    /** The history's place in the App's private folder. */
    public static final String FOLDER = "builds";

    private final Path files;
    private final BuildRecord make;
    private final GameHooks hooks;
    private final Device device;
    private final Consumer<BuildProgress> shown;
    private final BuildHistory history;
    private final BuildRunner runner;
    private volatile boolean cancelled;
    private BufferedWriter log;

    /**
     * @param files the App's private folder
     * @param make what this App Builds the game from
     * @param launch what starts a program of the kit
     */
    public GameBuild(Path files, BuildRecord make, GameHooks hooks, List<String> launch, ProcessRunner programs, Device device, Consumer<BuildProgress> shown) {
        this.files = files;
        this.make = make;
        this.hooks = hooks;
        this.device = device;
        this.shown = shown;
        history = history(files);
        Path folder = files.resolve(Prepare.FOLDER);
        runner = new BuildRunner(folder, new BuildPlanner(folder, make.options(), make.kitTag(), launch), programs, device, this::log, this::show);
    }

    public static BuildHistory history(Path files) {
        return new BuildHistory(files.resolve(FOLDER));
    }

    // ---- what the Player wants

    private static Path wantedMark(Path files) {
        return files.resolve(FOLDER).resolve("wanted.txt");
    }

    /** The Player asked for a Build. */
    public static void want(Path files) throws IOException {
        Files.createDirectories(files.resolve(FOLDER));
        Files.deleteIfExists(files.resolve(FOLDER).resolve("now.txt")); // (the last one's)
        BuildHistory.write(wantedMark(files), "The Player asked for a Build, and it isn't over.\n");
    }

    /** The Player doesn't want what a Build needs downloaded now: the Build that waited for it isn't asked for any more. */
    public static void unwant(Path files) throws IOException {
        Files.deleteIfExists(wantedMark(files));
    }

    /** Whether one is asked for that isn't over. */
    public static boolean wanted(Path files) {
        return Files.exists(wantedMark(files));
    }

    /** How far the one that runs is. */
    public static BuildProgress progress(Path files) {
        try {
            return BuildProgress.parse(new String(Files.readAllBytes(files.resolve(FOLDER).resolve("now.txt")), StandardCharsets.UTF_8)).orElse(BuildProgress.BEGINNING);
        } catch (IOException e) {
            return BuildProgress.BEGINNING;
        }
    }

    // ---- the Build

    /** The Player doesn't want it any more. What is compiled stays. */
    public void cancel() {
        cancelled = true;
        runner.stop();
    }

    /** Android ends it, and it goes on another time. */
    public void interrupt() {
        runner.stop();
    }

    /** Builds the game. How it ended is in the history too, but for a Build that is to go on ({@link #interrupt}): that one has no result. */
    public Entry run() throws IOException {
        Entry entry = Entry.begun(device.wallClock(), make);
        history.keep(entry);
        Result result;
        String problem = "";
        try (BufferedWriter writer = Files.newBufferedWriter(history.log(entry.began()), StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            log = writer;
            log(device.describe());
            log("The game Built from Upstream's " + make.upstreamTag() + " with " + make.kitTag() + ", " + make.options().words());
            try {
                hooks.writeInto(files.resolve(Prepare.FOLDER).resolve("hooks"));
                putInPlace(runner.run());
                result = Result.DONE;
            } catch (StoppedException e) {
                result = cancelled ? Result.CANCELLED : Result.CUT_SHORT;
            } catch (BuildException e) {
                result = Result.FAILED;
                problem = e.getMessage();
            } catch (IOException | RuntimeException e) {
                result = Result.FAILED;
                problem = "Something went wrong in the Build: " + e.getMessage();
            }
            entry = new Entry(entry.began(), make, runner.compiledHere(), runner.units(), runner.jobs(), runner.millis(), result, problem);
            log(result.label + (entry.times().isEmpty() ? "" : " after " + entry.times()) + (problem.isEmpty() ? "" : "\n" + problem));
        }
        history.keep(entry);
        if (result != Result.CUT_SHORT) Files.deleteIfExists(wantedMark(files));
        return entry;
    }

    /**
     * The record follows the library: cut short between the two, a new game is taken for an out-of-date one, never the reverse.
     * The library before it stays whole for a game that runs from it.
     */
    private void putInPlace(Path library) throws IOException {
        Path place = files.resolve(GameLibrary.PATH);
        Files.createDirectories(place.getParent());
        device.flush();
        Files.move(library, place, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        BuildHistory.write(files.resolve(BuildRecord.PATH), make.text());
        forgetLastGame();
        device.flush();
    }

    /** What Home says of the last game was about the library before. Not of one that still runs: how that ends is yet to be told. */
    private void forgetLastGame() throws IOException {
        Path marks = files.resolve(GameRun.PATH);
        if (!Files.exists(marks) || device.gameRuns()) return;
        try {
            Files.write(marks, GameRun.NEW_LIBRARY.getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        } catch (NoSuchFileException e) {
            // (Play was pressed at this moment, and forgot that game itself)
        }
    }

    private synchronized void log(String line) {
        try {
            log.write(line);
            log.newLine();
            log.flush();
        } catch (IOException e) {
            // (a Build that can go on without its log does)
        }
    }

    private void show(BuildProgress progress) {
        try {
            BuildHistory.write(files.resolve(FOLDER).resolve("now.txt"), progress.text());
        } catch (IOException e) {
            // (the page says a little less than it could)
        }
        shown.accept(progress);
    }
}
