// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.fetch.Download;
import io.whiterecomp.android.core.fetch.FetchException;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.fetch.HttpPort;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.fetch.ToolchainKitFetch;
import io.whiterecomp.android.core.upstream.UpstreamFetch;
import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Setup's Prepare step: what a **Build** needs, fetched and unpacked into a folder of the App's private storage. That is
 * {@code bundle/}, the Build parts of **Upstream**'s **Bundle** (UpstreamFetch.java), and {@code kit/}, the **Toolchain kit**
 * (ToolchainKitFetch.java): the layout device-checks/game_build.sh Builds in.
 *
 * <p>Both are downloaded first, into {@code download/}, then unpacked, so that the connection is needed for one stretch only. A
 * record, {@code prepared.txt}, names the SHA-256 that each folder was unpacked from. Its line goes before the folder is touched
 * and comes back once every file is on the storage, so {@link #run} cut short at any moment goes on from there: a folder with
 * its line is whole and passed over, and one without is unpacked again. An App that pins another release finds another SHA-256
 * there, and does that one anew.
 */
public final class Prepare {
    /** The device round the step. */
    public interface Device extends Download.Device {
        /** Whatever was written so far is on the storage itself, and a power cut can't take it back. */
        void flush() throws IOException;
    }

    public enum Stage {
        /** Counted in bytes, both downloads together. */
        DOWNLOADING,
        /** Seconds long, and not counted. */
        UNPACKING
    }

    public interface Progress {
        /** Throwing StoppedException ends the step, which can go on later. */
        void at(Stage stage, long done, long total) throws IOException;
    }

    /** The folder's place in the App's private folder. */
    public static final String FOLDER = "build";

    // What v0.0.44's Build parts (du on the Nova) and toolchain-kit-v0 (on the Thor Max) take on the device; new pins: measure again
    private static final long BUNDLE_BYTES = 690_000_000L;
    private static final long KIT_BYTES = 151_000_000L;
    /** The launcher out of Upstream's archive, there only while the Bundle is unpacked from it. */
    private static final long LAUNCHER_BYTES = 62_400_000L;
    /** With less than this free, a write that failed failed for that. */
    private static final long FULL_BYTES = 16_000_000L;

    private interface Fetch {
        Path download(Download download, Path dir, Download.Progress progress) throws IOException;
    }

    private interface Unpack {
        void unpack(Path asset, Path workDir, Path dir) throws IOException;
    }

    /** One of the two: its folder's name, which is its name in the record too, and how it gets there. */
    private record Part(String name, ReleaseAsset asset, long unpackedBytes, long workBytes, List<String> proof, Fetch fetch, Unpack unpack) {}

    private final Path folder;
    private final List<Part> parts;

    /** @param folder the step's own folder, on case-sensitive storage (docs/android-constraints.md) */
    public Prepare(Path folder, ReleaseAsset upstream, ReleaseAsset kit) {
        this.folder = folder;
        parts = Arrays.asList(
                new Part("bundle", upstream, BUNDLE_BYTES, LAUNCHER_BYTES, UpstreamFetch.BUILD_PARTS,
                        (download, dir, progress) -> new UpstreamFetch(upstream, download).download(dir, progress),
                        UpstreamFetch::unpackBuildParts),
                new Part("kit", kit, KIT_BYTES, 0, ToolchainKitFetch.PROGRAMS,
                        (download, dir, progress) -> new ToolchainKitFetch(kit, download).download(dir, progress),
                        (zip, workDir, dir) -> ToolchainKitFetch.unpack(zip, dir)));
    }

    /** The step with what this App release pins. */
    public static Prepare pinned(Path folder) {
        return new Prepare(folder, UpstreamRelease.PINNED, ToolchainKitFetch.PINNED);
    }

    /** The Player's yes to a metered connection, for these two releases: it goes once they are here. */
    public MeteredYes meteredYes() {
        return new MeteredYes(folder.resolve("metered.txt"), parts.stream().map(Prepare::line).collect(Collectors.joining("\n")));
    }

    /** Both downloads together. */
    public long downloadBytes() {
        return parts.stream().mapToLong(p -> p.asset().size()).sum();
    }

    /** Those of them that aren't done yet, whole. */
    public long bytesToCome() {
        return parts.stream().filter(p -> !done(p)).mapToLong(p -> p.asset().size()).sum();
    }

    /** What is there afterwards, for good. */
    public long unpackedBytes() {
        return parts.stream().mapToLong(Part::unpackedBytes).sum();
    }

    /** How much of that is there now, as far as it is done. */
    public long bytesThere() {
        return parts.stream().filter(this::done).mapToLong(Part::unpackedBytes).sum();
    }

    /** Whether everything is there, from the releases asked for, and the downloads are gone. */
    public boolean done() {
        return parts.stream().allMatch(this::done) && !Files.exists(downloads());
    }

    private boolean done(Part part) {
        return record().contains(line(part)) && part.proof().stream().allMatch(p -> Files.exists(folder.resolve(part.name()).resolve(p)));
    }

    private Path downloads() {
        return folder.resolve("download");
    }

    /**
     * Fetches and unpacks what isn't there yet.
     *
     * @throws StoppedException when {@code progress} ended it
     * @throws IOException for {@link #problem} to put into words; the next run goes on
     */
    public void run(HttpPort http, Device device, Progress progress) throws IOException {
        Part[] left = parts.stream().filter(p -> !done(p)).toArray(Part[]::new);
        try {
            if (left.length > 0) {
                Files.createDirectories(downloads());
                keepOnly(left);
                needRoom(left, device);
                long total = Arrays.stream(left).mapToLong(p -> p.asset().size()).sum();
                Path[] assets = new Path[left.length];
                long before = 0;
                for (int i = 0; i < left.length; i++) {
                    long base = before;
                    long after = total - base - left[i].asset().size();
                    Download download = new Download(http, withMoreToCome(device, after));
                    assets[i] = left[i].fetch().download(download, downloads(), (done, ofThis) -> progress.at(Stage.DOWNLOADING, base + done, total));
                    before += left[i].asset().size();
                }
                progress.at(Stage.UNPACKING, 0, 0);
                for (int i = 0; i < left.length; i++) {
                    unpack(left[i], assets[i], device);
                }
            }
            Folders.delete(downloads());
            meteredYes().forget();
        } catch (FetchException | StoppedException e) {
            throw e;
        } catch (IOException e) {
            long free = device.freeBytes(folder);
            if (free >= 0 && free < FULL_BYTES) {
                throw new FetchException(FetchException.Reason.NO_ROOM, "This device's own storage is full. Make some room and try again.", e);
            }
            throw e;
        }
    }

    /** The device round one of the downloads, with {@code after} bytes of others to come: the Player is asked about all of them at once. */
    private static Download.Device withMoreToCome(Device device, long after) {
        return new Download.Device() {
            @Override
            public long freeBytes(Path folder) {
                return device.freeBytes(folder);
            }

            @Override
            public void pause(long millis) {
                device.pause(millis);
            }

            @Override
            public boolean mayDownload(long left) {
                return device.mayDownload(left + after);
            }
        };
    }

    private void unpack(Part part, Path asset, Device device) throws IOException {
        Set<String> record = record();
        record.removeIf(l -> l.startsWith(part.name() + "="));
        write(record);
        device.flush(); // (or a power cut could keep the old record, over a folder that is being written)
        part.unpack().unpack(asset, downloads(), folder.resolve(part.name()));
        device.flush();
        record.add(line(part));
        write(record);
        Files.delete(asset);
    }

    /** Deletes what a run cut short left there of anything else: an older release's download, a launcher half unpacked. */
    private void keepOnly(Part[] left) throws IOException {
        Set<Path> keep = new HashSet<>();
        for (Part p : left) {
            keep.add(downloads().resolve(p.asset().assetName()));
            keep.add(downloads().resolve(p.asset().assetName() + ".part"));
        }
        for (Path p : Folders.walk(downloads())) {
            if (Files.isRegularFile(p) && !keep.contains(p)) Files.delete(p);
        }
    }

    /** Refuses before anything is fetched when it couldn't be unpacked. What is there already, in whatever state, is written over and needs no more. */
    private void needRoom(Part[] left, Device device) throws IOException {
        long needed = StorageChoice.MARGIN_BYTES;
        for (Part p : left) {
            needed += p.asset().size() + p.workBytes() + Math.max(0, p.unpackedBytes() - Folders.bytes(folder.resolve(p.name())));
        }
        needed -= Folders.bytes(downloads());
        long free = device.freeBytes(folder);
        if (free >= 0 && free < needed) {
            throw new FetchException(FetchException.Reason.NO_ROOM, "Not enough room on this device's own storage: "
                    + StorageChoice.sizeRoundedUp(needed) + " needed, " + StorageChoice.size(free) + " free.");
        }
    }

    // ---- the record

    private static String line(Part part) {
        return part.name() + "=" + part.asset().sha256();
    }

    private Path recordFile() {
        return folder.resolve("prepared.txt");
    }

    /** Its lines; none when there is no record, or none that can be read. */
    private Set<String> record() {
        try {
            return new HashSet<>(Files.readAllLines(recordFile(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new HashSet<>();
        }
    }

    private void write(Set<String> lines) throws IOException {
        Path whole = folder.resolve("prepared.txt.new");
        Files.write(whole, lines, StandardCharsets.UTF_8);
        Files.move(whole, recordFile(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    // ---- for the Player

    /** What ended {@link #run}, in a sentence or two for the Player. */
    public static String problem(IOException e) {
        if (!(e instanceof FetchException)) return "What the Build needs couldn't be unpacked: " + e.getMessage();
        switch (((FetchException) e).reason()) {
            case CUT_OFF: return "WhiteRecomp can't reach the download now. Check the connection and try again: what is here already is kept.";
            case CHECKSUM_MISMATCH: return "The download isn't the file this WhiteRecomp was tested with, so it was deleted. Try again.";
            case REFUSED:
                if (((FetchException) e).status() == 401) return "GitHub doesn't take the token any more. Enter a new one in Settings, under Updates, then try again.";
                return "GitHub doesn't give out one of the files (HTTP " + ((FetchException) e).status() + "). Try again later, or look for a newer WhiteRecomp.";
            default: return e.getMessage();
        }
    }
}
