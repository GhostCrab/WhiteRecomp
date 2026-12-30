// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the Prepare step on a fake server and real folders: both fetched and unpacked, passed over
// when done, taken up again where it was cut short, brought up to date, and what the Player is told when it can't go on.
package io.whiterecomp.android.core;

import static io.whiterecomp.android.core.upstream.SyntheticBundle.file;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.fetch.Download;
import io.whiterecomp.android.core.fetch.FakeGitHub;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.fetch.ToolchainKitFetchTest;
import io.whiterecomp.android.core.upstream.SyntheticBundle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrepareTest {
    @TempDir
    Path tmp;

    private final FakeGitHub github = new FakeGitHub();
    private ReleaseAsset upstream;
    private ReleaseAsset kit;
    private Path folder;
    private Prepare.Progress shown = (stage, done, total) -> {};
    private Runnable beforeFlush = () -> {};

    private final Prepare.Device device = new Prepare.Device() {
        @Override
        public long freeBytes(Path f) {
            return github.freeBytes(f);
        }

        @Override
        public void pause(long millis) {
            github.pause(millis);
        }

        @Override
        public boolean mayDownload(long left) {
            return github.mayDownload(left);
        }

        @Override
        public void flush() {
            beforeFlush.run();
        }
    };

    private static byte[] launcher(String page) throws IOException {
        return SyntheticBundle.launcher(new SyntheticBundle()
                .block(file("gen/src/" + page, "int page;\n"), file("runtime/xrc_android.c", "int android;\n"))
                .block(file("include/xrc.h", "#pragma once\n"), file("vulkan/include/vulkan/vulkan.h", "/* vk */\n"))
                .block(file("pgo/ff13.profdata", "prof"), file("cross/android_arm64/turnip/libvulkan_freedreno.so", "turnip"))
                .bytes());
    }

    @BeforeEach
    void publish() throws IOException {
        folder = tmp.resolve("build");
        upstream = github.publish("v1", "launcher.bin", launcher("page_0001.c"));
        kit = github.publish("kit-v1", "kit.zip", ToolchainKitFetchTest.kit());
    }

    private Prepare prepare() {
        return new Prepare(folder, upstream, kit);
    }

    private void run() throws IOException {
        prepare().run(github, device, shown);
    }

    private String problem() {
        return Prepare.problem(assertThrows(IOException.class, this::run));
    }

    private boolean there(String path) {
        return Files.isRegularFile(folder.resolve(path));
    }

    @Test
    void bothAreFetchedAndUnpackedAndTheDownloadsDeleted() throws Exception {
        assertFalse(prepare().done());
        assertEquals(0, prepare().bytesThere());
        run();
        assertTrue(prepare().done());
        assertTrue(there("bundle/gen/src/page_0001.c"));
        assertTrue(there("kit/bin/clang"));
        assertFalse(Files.exists(folder.resolve("download")));
        assertEquals(prepare().unpackedBytes(), prepare().bytesThere());
    }

    @Test
    void whatIsDoneAlreadyIsPassedOver() throws Exception {
        run();
        github.asked.clear();
        run();
        assertEquals(List.of(), github.asked);
        assertTrue(prepare().done());
    }

    @Test
    void aKitThatCannotBeFetchedKeepsTheBundlesDownload() throws Exception {
        byte[] zip = github.bodies.remove(kit.url()); // (zipped anew, its times and so its SHA-256 could differ)
        assertEquals("GitHub doesn't give out one of the files (HTTP 404). Try again later, or look for a newer WhiteRecomp.", problem());
        assertFalse(prepare().done());
        github.bodies.put(kit.url(), zip);
        github.asked.clear();
        run();
        assertEquals(List.of("kit.zip 0"), github.asked);
        assertTrue(prepare().done());
    }

    /** The App's process killed each time that files are put on the storage: before and after unpacking the Bundle, then the kit. */
    @Test
    void cutShortWhileUnpackingItUnpacksThatOneAgain() throws Exception {
        for (int at = 1; at <= 6; at++) {
            int[] left = {at};
            beforeFlush = () -> {
                if (--left[0] == 0) throw new IllegalStateException("killed");
            };
            try {
                run();
                break;
            } catch (IllegalStateException killed) {
                assertFalse(prepare().done(), "killed at " + at);
            }
        }
        assertTrue(prepare().done());
        beforeFlush = () -> {};
        github.asked.clear();
        run();
        assertEquals(List.of(), github.asked);
    }

    @Test
    void anotherPinnedBundleIsFetchedAloneAndTakesTheOldOnesPlace() throws Exception {
        run();
        upstream = github.publish("v2", "launcher2.bin", launcher("page_0002.c"));
        github.asked.clear();
        assertFalse(prepare().done());
        run();
        assertEquals(List.of("launcher2.bin 0"), github.asked);
        assertTrue(there("bundle/gen/src/page_0002.c"));
        assertFalse(there("bundle/gen/src/page_0001.c"));
        assertTrue(prepare().done());
    }

    @Test
    void anotherPinnedKitIsFetchedAlone() throws Exception {
        run();
        kit = github.publish("kit-v2", "kit2.zip", ToolchainKitFetchTest.zip("bin/clang", "bin/ld.lld", "new.txt"));
        github.asked.clear();
        run();
        assertEquals(List.of("kit2.zip 0"), github.asked);
        assertTrue(there("kit/new.txt"));
        assertFalse(there("kit/KIT.txt"));
    }

    @Test
    void whatWasHalfFetchedOfAnOlderReleaseIsDeleted() throws Exception {
        Files.createDirectories(folder.resolve("download"));
        Files.write(folder.resolve("download/launcher0.bin.part"), new byte[1000]);
        github.bodies.remove(kit.url());
        problem();
        assertFalse(there("download/launcher0.bin.part"));
        assertTrue(there("download/launcher.bin"));
    }

    @Test
    void filesDeletedLaterAreFetchedAgain() throws Exception {
        run();
        Files.delete(folder.resolve("kit/bin/clang"));
        assertFalse(prepare().done());
        github.asked.clear();
        run();
        assertEquals(List.of("kit.zip 0"), github.asked);
        assertTrue(prepare().done());
    }

    @Test
    void withTooLittleRoomNothingIsFetchedAndTheNumbersAreSaid() {
        github.free = 900_000_000L;
        assertEquals("Not enough room on this device's own storage: 1.2 GB needed, 0.9 GB free.", problem());
        assertEquals(List.of(), github.asked);
    }

    @Test
    void aNewKitAloneNeedsLessRoom() throws Exception {
        run();
        kit = github.publish("kit-v2", "kit2.zip", ToolchainKitFetchTest.kit());
        github.free = 500_000_000L;
        run();
        assertTrue(prepare().done());
    }

    @Test
    void aStorageThatFillsWhileUnpackingIsToldAsThat() {
        beforeFlush = () -> {
            github.free = 1000;
            throw new java.io.UncheckedIOException(new IOException("write failed: ENOSPC (No space left on device)"));
        };
        assertEquals("This device's own storage is full. Make some room and try again.", problemOfUnchecked());
    }

    private String problemOfUnchecked() {
        Prepare.Device full = new Prepare.Device() {
            @Override
            public long freeBytes(Path f) {
                return device.freeBytes(f);
            }

            @Override
            public void pause(long millis) {}

            @Override
            public boolean mayDownload(long left) {
                return true;
            }

            @Override
            public void flush() throws IOException {
                try {
                    beforeFlush.run();
                } catch (java.io.UncheckedIOException e) {
                    throw e.getCause();
                }
            }
        };
        return Prepare.problem(assertThrows(IOException.class, () -> prepare().run(github, full, shown)));
    }

    @Test
    void thePlayerIsToldWhatIsWrongWithADownload() {
        github.offline = true;
        assertEquals("WhiteRecomp can't reach the download now. Check the connection and try again: what is here already is kept.", problem());
        github.offline = false;
        byte[] tampered = github.bodies.get(upstream.url()).clone();
        tampered[0] ^= 1;
        github.bodies.put(upstream.url(), tampered);
        assertEquals("The download isn't the file this WhiteRecomp was tested with, so it was deleted. Try again.", problem());
    }

    @Test
    void progressCountsBothDownloadsTogetherThenUnpacks() throws Exception {
        List<Prepare.Stage> stages = new ArrayList<>();
        List<Long> done = new ArrayList<>();
        long both = upstream.size() + kit.size();
        shown = (stage, d, total) -> {
            if (stages.isEmpty() || stages.get(stages.size() - 1) != stage) stages.add(stage);
            if (stage == Prepare.Stage.DOWNLOADING) {
                assertEquals(both, total);
                done.add(d);
            }
        };
        run();
        assertEquals(List.of(Prepare.Stage.DOWNLOADING, Prepare.Stage.UNPACKING), stages);
        assertEquals(done.stream().sorted().toList(), done);
        assertEquals(both, done.get(done.size() - 1));
    }

    @Test
    void stoppedItIsNotDoneAndGoesOnLater() throws Exception {
        shown = (stage, d, total) -> {
            if (d > upstream.size()) throw new StoppedException();
        };
        assertThrows(StoppedException.class, this::run);
        assertFalse(prepare().done());
        shown = (stage, d, total) -> {};
        run();
        assertTrue(prepare().done());
    }

    /** The Player is asked about the whole step, not about each of its two files. */
    @Test
    void theQuestionIsAboutBothDownloadsAndAYesLastsUntilTheStepIsDone() throws Exception {
        List<Long> askedFor = new ArrayList<>();
        MeteredQuestion question = new MeteredQuestion(() -> true, prepare().meteredYes());
        github.mayDownload = question::mayDownload;
        github.whileWaiting = () -> {
            askedFor.add(question.open().getAsLong());
            assertEquals(List.of(), github.asked);
            try {
                question.yes();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        shown = (stage, d, total) -> {
            if (d > upstream.size()) throw new StoppedException();
        };
        assertThrows(StoppedException.class, this::run);
        assertEquals(List.of(upstream.size() + kit.size()), askedFor);
        // (the App was closed)
        shown = (stage, d, total) -> {};
        github.mayDownload = new MeteredQuestion(() -> true, prepare().meteredYes())::mayDownload;
        github.whileWaiting = () -> org.junit.jupiter.api.Assertions.fail("asked again");
        run();
        assertTrue(prepare().done());
        assertFalse(prepare().meteredYes().yes()); // (the next one is another download)
    }

    @Test
    void aStepWithTheFirstFileThereAsksForTheSecondAlone() throws Exception {
        shown = (stage, d, total) -> {
            if (d >= upstream.size()) throw new StoppedException();
        };
        assertEquals(upstream.size() + kit.size(), prepare().bytesToCome());
        assertThrows(StoppedException.class, this::run);
        List<Long> askedFor = new ArrayList<>();
        github.mayDownload = left -> {
            askedFor.add(left);
            return true;
        };
        shown = (stage, d, total) -> {};
        run();
        assertEquals(kit.size(), askedFor.get(0));
        assertEquals(0, prepare().bytesToCome());
    }

    @Test
    void aYesIsNotForAnotherPinnedRelease() throws Exception {
        prepare().meteredYes().keepYes();
        assertTrue(prepare().meteredYes().yes());
        kit = github.publish("kit-v2", "kit2.zip", ToolchainKitFetchTest.zip("bin/clang", "bin/ld.lld", "new.txt"));
        assertFalse(prepare().meteredYes().yes());
    }

    /** What this App release really pins: the same assets that the module's own tests name. */
    @Test
    void theAppPreparesWhatItPins() {
        assertFalse(Prepare.pinned(folder).done());
        assertEquals(112_180_682L, Prepare.pinned(folder).downloadBytes());
    }
}
