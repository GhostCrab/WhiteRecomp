// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): a pinned asset downloaded over a fake server, whole, resumed, refused and cut short.
package io.whiterecomp.android.core.fetch;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DownloadTest {
    @TempDir
    Path dir;

    private final FakeGitHub github = new FakeGitHub();
    private final byte[] body = bytes(300_000);
    private final ReleaseAsset asset = github.publish("v1", "kit.zip", body);

    private static byte[] bytes(int n) {
        byte[] b = new byte[n];
        for (int i = 0; i < n; i++) b[i] = (byte) (i * 31 % 251);
        return b;
    }

    private Path download() throws IOException {
        return new Download(github, github).get(asset, dir, (done, total) -> {});
    }

    private TreeSet<String> files() throws IOException {
        try (var all = Files.list(dir)) {
            return all.map(p -> p.getFileName().toString()).collect(java.util.stream.Collectors.toCollection(TreeSet::new));
        }
    }

    private FetchException.Reason refusal() {
        return assertThrows(FetchException.class, this::download).reason();
    }

    @Test
    void anAssetWithThePinnedSha256IsKept() throws Exception {
        assertArrayEquals(body, Files.readAllBytes(download()));
        assertEquals(List.of("kit.zip 0"), github.asked);
        assertEquals(new TreeSet<>(List.of("kit.zip")), files());
    }

    @Test
    void anAssetWithAnotherSha256IsRefusedAndNothingOfItIsKept() throws Exception {
        byte[] tampered = body.clone();
        tampered[100] ^= 1;
        github.bodies.put(asset.url(), tampered);
        assertEquals(FetchException.Reason.CHECKSUM_MISMATCH, refusal());
        assertEquals(new TreeSet<>(), files());
    }

    @Test
    void aDroppedConnectionGoesOnWhereItStopped() throws Exception {
        for (boolean silently : new boolean[] {false, true}) {
            github.dropsSilently = silently;
            github.asked.clear();
            github.drops.addAll(List.of(100_000, 70_000));
            Path got = download();
            assertArrayEquals(body, Files.readAllBytes(got));
            assertEquals(List.of("kit.zip 0", "kit.zip 100000", "kit.zip 170000"), github.asked);
            Files.delete(got);
        }
    }

    /** From byte 100,000 on the connection is a metered one, until the download has waited three times. */
    @Test
    void aConnectionThatMayNotBeUsedIsLeftAndWaitedFor() throws Exception {
        List<Long> askedFor = new ArrayList<>();
        github.mayDownload = left -> {
            if (left > 200_000 || github.pauses.size() >= 3) return true;
            askedFor.add(left);
            return false;
        };
        assertArrayEquals(body, Files.readAllBytes(download()));
        assertEquals(2, github.asked.size(), "a connection was opened meanwhile: " + github.asked);
        long there = 300_000 - askedFor.get(0);
        assertEquals("kit.zip " + there, github.asked.get(1));
        assertTrue(there >= 100_000 && there < 170_000, "it went on up to " + there);
    }

    @Test
    void oneThatMayNotBeUsedFromTheStartIsNeverOpenedAndTheWorkCanEndMeanwhile() throws Exception {
        github.mayDownload = left -> {
            assertEquals(300_000, left);
            return false;
        };
        assertThrows(StoppedException.class, () -> new Download(github, github).get(asset, dir, (done, total) -> {
            if (github.pauses.size() == 5) throw new StoppedException();
        }));
        assertEquals(List.of(), github.asked);
        assertEquals(new TreeSet<>(), files());
    }

    @Test
    void whatIsThereAlreadyNeedsNoConnection() throws Exception {
        download();
        github.mayDownload = left -> false;
        download();
    }

    @Test
    void aServerThatCannotResumeSendsItAllAgain() throws Exception {
        github.resumes = false;
        github.drops.add(100_000);
        assertArrayEquals(body, Files.readAllBytes(download()));
    }

    @Test
    void aConnectionThatStaysAwayEndsTheDownloadAndTheNextOneGoesOn() throws Exception {
        github.drops.add(100_000);
        github.drops.addAll(List.of(0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        assertEquals(FetchException.Reason.CUT_OFF, refusal());
        assertTrue(github.pauses.size() >= 3 && github.pauses.stream().mapToLong(p -> p).sum() <= 30_000, "tries again for a while: " + github.pauses);
        assertEquals(new TreeSet<>(List.of("kit.zip.part")), files());

        github.drops.clear();
        github.asked.clear();
        assertArrayEquals(body, Files.readAllBytes(download()));
        assertEquals(List.of("kit.zip 100000"), github.asked);
    }

    @Test
    void aServerThatCannotResumeAndKeepsDroppingIsGivenUp() {
        github.resumes = false;
        for (int i = 0; i < 100; i++) github.drops.addAll(List.of(50_000, 100_000));
        assertEquals(FetchException.Reason.CUT_OFF, refusal());
        assertTrue(github.asked.size() < 10, "asked " + github.asked.size() + " times");
    }

    @Test
    void withNoConnectionItSaysSoAfterAFewTries() {
        github.offline = true;
        assertEquals(FetchException.Reason.CUT_OFF, refusal());
    }

    @Test
    void aFileThatTheServerDoesNotHaveIsNotAskedForAgain() {
        github.bodies.clear();
        assertEquals(FetchException.Reason.REFUSED, refusal());
        assertEquals(1, github.asked.size());
    }

    @Test
    void withTooLittleRoomNothingIsAskedFor() throws Exception {
        github.free = 299_999;
        assertEquals(FetchException.Reason.NO_ROOM, refusal());
        assertEquals(List.of(), github.asked);
    }

    @Test
    void whatIsThereAlreadyNeedsNoRoom() throws Exception {
        Files.write(dir.resolve("kit.zip.part"), java.util.Arrays.copyOf(body, 200_000));
        github.free = 100_000;
        assertArrayEquals(body, Files.readAllBytes(download()));
    }

    @Test
    void itStopsBeforeTheStorageIsFullWhenTheRoomGoesMeanwhile() throws Exception {
        Files.write(dir.resolve("kit.zip.part"), java.util.Arrays.copyOf(body, 100_000));
        github.freeAfterServing = 10_000;
        assertEquals(FetchException.Reason.NO_ROOM, refusal());
        assertEquals(100_000, Files.size(dir.resolve("kit.zip.part")), "keeps what it has");
    }

    @Test
    void anIntactEarlierDownloadIsKeptWithoutAskingAgain() throws Exception {
        Files.write(dir.resolve("kit.zip"), body);
        assertEquals(dir.resolve("kit.zip"), download());
        assertEquals(List.of(), github.asked);
    }

    @Test
    void aDamagedEarlierDownloadIsReplaced() throws Exception {
        Files.write(dir.resolve("kit.zip"), new byte[] {1, 2, 3});
        assertArrayEquals(body, Files.readAllBytes(download()));
    }

    @Test
    void aWholeButUncheckedDownloadIsCheckedWithoutAskingAgain() throws Exception {
        Files.write(dir.resolve("kit.zip.part"), body);
        assertArrayEquals(body, Files.readAllBytes(download()));
        assertEquals(List.of(), github.asked);
    }

    @Test
    void aServerThatSendsTooMuchCannotFillTheStorage() throws Exception {
        github.bodies.put(asset.url(), java.util.Arrays.copyOf(bytes(300_000), 5_000_000));
        assertArrayEquals(body, Files.readAllBytes(download())); // (the pinned bytes, and not one more)
    }

    @Test
    void progressOnlyGrowsAndEndsWhole() throws Exception {
        github.drops.add(100_000);
        List<Long> seen = new ArrayList<>();
        new Download(github, github).get(asset, dir, (done, total) -> {
            assertEquals(300_000, total);
            seen.add(done);
        });
        assertEquals(seen.stream().sorted().toList(), seen);
        assertEquals(300_000, seen.get(seen.size() - 1));
    }

    @Test
    void theOneWhoWatchesCanEndItAndItGoesOnLater() throws Exception {
        assertThrows(StoppedException.class, () -> new Download(github, github).get(asset, dir, (done, total) -> {
            if (done > 100_000) throw new StoppedException();
        }));
        github.asked.clear();
        assertArrayEquals(body, Files.readAllBytes(download()));
        assertTrue(!github.asked.get(0).equals("kit.zip 0"), github.asked.toString());
    }
}
