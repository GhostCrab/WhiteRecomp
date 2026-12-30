// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.DepotPlan.Item;
import io.whiterecomp.android.core.DepotPlan.Kind;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.DepotFile.Chunk;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Carries out a DepotPlan: the stand-ins first, then one file after the other in its order, always eight chunks at a time. Each chunk is checked by its SHA-1 before it
 * is written, and each file by its own once it is whole on the storage; only then it gets its name. Whatever ends it, the next
 * plan finds every chunk that was written.
 *
 * <p>A game that runs has its files open, and the device to itself: nothing is put aside, renamed or downloaded then, cutscenes neither (the
 * spec of the smaller cutscenes).
 */
final class DepotDownloader {
    interface Device {
        /** -1 when it isn't known. */
        long freeBytes(Path folder);

        /** GameDownload.Device's. */
        default long bytesForTheBuild() {
            return 0;
        }

        boolean gameRuns();

        /** Makes the change and gives true, or false while a game runs. None starts before the change is made. */
        boolean unlessGameRuns(GameDownload.Change change) throws IOException;

        /** Writes a piece into the part of a file: where nothing may change beside something else, it throws {@link GameRunsException} then. */
        void write(GameDownload.Change change) throws IOException;

        /** The work has to end as soon as it can. */
        boolean stopped();

        /** Whether the connection there is now may be used for the {@code left} bytes still to come (MeteredQuestion). */
        boolean mayDownload(long left);

        /** The file is about to get its name, whole. Under the same lock as that. */
        default void placing(DepotFile file) throws IOException {}

        /** The file has its name now, whole. Under the same lock as that. */
        default void placed(DepotFile file) throws IOException {}

        /** The game's folder is about to be changed. */
        void changesBegin() throws IOException;

        void pause(long millis);

        /** Whatever was written so far is on the storage itself. */
        void flush() throws IOException;
    }

    /** Told how much of the game is there, by many threads. */
    interface Progress {
        void at(long done, long total);
    }

    static final int WORKERS = 8;
    /** How often one chunk is asked for, with pauses of 1, 2, 4 ... and at most 30 s between: about 3 minutes in all. */
    static final int TRIES = 10;
    /** What stays free on the storage whatever happens; the plan asks for StorageChoice's margin. */
    private static final long LEAST_FREE = 64_000_000L;

    private final SteamPort.Depot depot;
    private final Path folder;
    private final Device device;
    private final DepotPlan.Checked checked;
    private final Progress progress;
    private final AtomicLong done = new AtomicLong();
    private long total;

    DepotDownloader(SteamPort.Depot depot, Path folder, Device device, DepotPlan.Checked checked, Progress progress) {
        this.depot = depot;
        this.folder = folder;
        this.device = device;
        this.checked = checked;
        this.progress = progress;
    }

    /** The game runs: what is left waits for its end. */
    static final class GameRunsException extends IOException {}

    /** The connection may not be used for the rest: the Player has to be asked. */
    static final class MeteredException extends IOException {
        final long left;

        MeteredException(long left) {
            this.left = left;
        }
    }

    /**
     * @throws GameRunsException when a game runs and something is left to do
     * @throws MeteredException before anything is changed, or as soon as the connection has become one that may not be used
     */
    void run(DepotPlan plan) throws IOException {
        total = plan.total();
        done.set(plan.total() - plan.need());
        progress.at(done.get(), total);
        long free = device.freeBytes(folder);
        long build = plan.need() == 0 ? 0 : device.bytesForTheBuild();
        long wanted = plan.need() + StorageChoice.MARGIN_BYTES + build;
        if (free >= 0 && plan.need() > 0 && free < wanted) throw new GameFilesException("The rest of the download needs " + StorageChoice.sizeRoundedUp(wanted)
                + " free in the game's place" + (build > 0 ? ", what the Build needs there included" : "") + ", and there are " + StorageChoice.size(free) + ". Make some room and try again.");
        if (plan.need() > 0) checkConnection();
        device.changesBegin();
        // (first, so that from here on the folder doesn't look like the whole game. With a game running, each file asks for it again)
        device.unlessGameRuns(() -> putProgramAside(plan));
        boolean gameRan = false;
        ExecutorService workers = Executors.newFixedThreadPool(WORKERS);
        try {
            // (a chunk for each stand-in, of which it keeps 4 KB: one after the other, 36 of them took over half a minute)
            together(workers, plan.items(), item -> {
                if (item.kind() == Kind.STAND_IN) standIn(item);
                if (item.kind() == Kind.START) start(item);
            });
            for (Item item : plan.items()) {
                checkStopped();
                if (item.kind() != Kind.WHOLE) continue;
                if (gameRan && isProgram(item)) break; // (it says that all before it are there, and the cutscenes come after it)
                try {
                    fetch(plan, item, workers);
                } catch (GameRunsException e) {
                    gameRan = true;
                }
            }
        } finally {
            workers.shutdown();
        }
        if (gameRan) throw new GameRunsException();
    }

    private static boolean isProgram(Item item) {
        return item.file().name().equalsIgnoreCase(GameFiles.PROGRAM);
    }

    private void putProgramAside(DepotPlan plan) throws IOException {
        for (Item item : plan.items()) {
            if (item.aside() && isProgram(item)) putAside(item);
        }
    }

    private void change(GameDownload.Change change) throws IOException {
        if (!device.unlessGameRuns(change)) throw new GameRunsException();
    }

    private void putAside(Item item) throws IOException {
        Path there = DepotPlan.path(folder, item.file());
        if (Files.exists(there)) Files.move(there, DepotPlan.part(there), StandardCopyOption.REPLACE_EXISTING);
    }

    private void standIn(Item item) throws IOException {
        Path there = DepotPlan.path(folder, item.file());
        Path part = DepotPlan.part(there);
        byte[] start = chunk(item.missing().get(0));
        Files.createDirectories(there.getParent());
        needRoom();
        Files.write(part, java.util.Arrays.copyOf(start, DepotPlan.STAND_IN_BYTES)); // (over what was there of the whole one)
        Optional<Cutscenes.Original> known = Cutscenes.named(item.file());
        change(() -> {
            if (known.isPresent()) CutsceneIndex.put(folder, known.get());
            Folders.move(part, there);
        });
        progress.at(done.addAndGet(item.need()), total);
    }

    /** The stand-in of a cutscene that comes whole later. Its first chunk is kept in the part, so that it isn't fetched twice. */
    private void start(Item item) throws IOException {
        Path there = DepotPlan.path(folder, item.file());
        Path part = DepotPlan.part(there);
        Path made = there.resolveSibling(there.getFileName() + ".start"); // (one left by a cut is written over: without its stand-in, a cutscene comes here again)
        byte[] first = item.missing().isEmpty() ? null : chunk(item.missing().get(0));
        Files.createDirectories(there.getParent());
        needRoom();
        Optional<Cutscenes.Original> known = Cutscenes.named(item.file());
        change(() -> {
            if (item.aside()) putAside(item);
            if (first != null) {
                try (FileChannel out = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                    for (ByteBuffer buf = ByteBuffer.wrap(first); buf.hasRemaining(); ) out.write(buf, buf.position());
                }
            }
            byte[] head = new byte[DepotPlan.STAND_IN_BYTES]; // (a cutscene is larger than that)
            try (DataInputStream in = new DataInputStream(Files.newInputStream(part))) {
                in.readFully(head);
            }
            Files.write(made, head);
            if (known.isPresent()) CutsceneIndex.put(folder, known.get());
            Folders.move(made, there);
        });
        progress.at(done.addAndGet(item.need()), total);
    }

    private void fetch(DepotPlan plan, Item item, ExecutorService workers) throws IOException {
        DepotFile file = item.file();
        Path there = DepotPlan.path(folder, file);
        Path part = DepotPlan.part(there);
        Files.createDirectories(there.getParent());
        if (!Cutscenes.is(file)) {
            change(() -> {
                putProgramAside(plan);
                if (item.aside()) putAside(item);
            });
        }
        device.write(() -> FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE).close());
        try (FileChannel out = FileChannel.open(part, StandardOpenOption.WRITE)) {
            together(workers, item.missing(), chunk -> {
                byte[] bytes = chunk(chunk);
                needRoom();
                ByteBuffer buf = ByteBuffer.wrap(bytes);
                device.write(() -> {
                    while (buf.hasRemaining()) out.write(buf, chunk.offset() + buf.position());
                });
                progress.at(done.addAndGet(bytes.length), total);
            });
            if (out.size() > file.size()) device.write(() -> out.truncate(file.size())); // (a damaged file can be longer than the whole one)
            out.force(true);
        }
        if (file.size() > 0 && !Sha1.of(part, n -> checkStopped()).equals(file.sha1())) {
            device.write(() -> Files.delete(part));
            throw new GameFilesException("A file isn't as Steam has it, though every part of it was: " + file.name() + ". The storage may be failing. Try again.");
        }
        if (isProgram(item)) device.flush(); // (it says that all the others are there)
        change(() -> {
            device.placing(file);
            Folders.move(part, there);
            device.placed(file);
        });
        checked.add(file, there);
    }

    private interface Job<T> {
        void run(T what) throws IOException;
    }

    /** The first failure ends it, once what is under way is done: nobody writes any more when this returns. */
    private static <T> void together(ExecutorService workers, List<T> all, Job<T> job) throws IOException {
        AtomicReference<IOException> failed = new AtomicReference<>();
        List<Future<?>> jobs = new ArrayList<>();
        for (T one : all) {
            jobs.add(workers.submit(() -> {
                if (failed.get() != null) return;
                try {
                    job.run(one);
                } catch (IOException e) {
                    failed.compareAndSet(null, e);
                }
            }));
        }
        for (Future<?> f : jobs) {
            try {
                await(f);
            } catch (IOException e) { // (a defect in one: the others are waited for all the same)
                failed.compareAndSet(null, e);
            }
        }
        if (failed.get() != null) throw failed.get();
    }

    private static void await(Future<?> job) throws IOException {
        try {
            job.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StoppedException();
        } catch (ExecutionException e) {
            throw new IOException("a defect in the download", e.getCause());
        }
    }

    /** From one of Steam's servers after the other, until one gives it whole. */
    private byte[] chunk(Chunk chunk) throws IOException {
        for (int tried = 1; ; tried++) {
            checkStopped();
            if (device.gameRuns()) throw new GameRunsException();
            checkConnection();
            SteamException wrong;
            try {
                byte[] bytes = depot.chunk(chunk);
                if (bytes.length == chunk.size() && Sha1.of(bytes).equals(chunk.sha1())) return bytes;
                wrong = new SteamException(SteamException.Kind.NO_CONNECTION, "a chunk came damaged");
            } catch (SteamException e) {
                wrong = e;
            }
            if (tried == TRIES) throw wrong;
            waitFor(device, Math.min(30_000L, 1000L << (tried - 1)));
        }
    }

    static void waitFor(Device device, long millis) throws StoppedException {
        for (long left = millis; left > 0; left -= 250) {
            if (device.stopped()) throw new StoppedException();
            device.pause(Math.min(left, 250));
        }
    }

    private void checkStopped() throws StoppedException {
        if (device.stopped()) throw new StoppedException();
    }

    private void checkConnection() throws MeteredException {
        long left = total - done.get();
        if (!device.mayDownload(left)) throw new MeteredException(left);
    }

    /** Asked before every write: another app can take the room meanwhile. */
    private void needRoom() throws GameFilesException {
        long free = device.freeBytes(folder);
        if (free >= 0 && free < LEAST_FREE) throw new GameFilesException("The game's place has no room left for the rest of the download. Make some room and try again.");
    }
}
