// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: a transfer of smaller cutscenes that breaks off, stands, or is cancelled.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PcCutscenesBreakTest extends PcCutscenesRig {
    // ---- broken off

    @Test
    void aTransferThatBrokeOffGoesOnWhereItWasAfterEitherSideWasClosed() throws Exception {
        PcClient.Sent sent = sent(THREE);
        List<byte[]> contents = new ArrayList<>(sent.cutscenes.values());
        long first = contents.get(0).length, second = contents.get(1).length;
        long before = 0;
        for (long cut : new long[] {700, first, first + 5, first + second + 1}) {
            int done = before >= first + second ? 2 : before >= first ? 1 : 0;
            long[] at = {0, first, first + second};
            try (PcClient pc = client()) {
                pc.needs();
                PcClient.Sent rest = sent(THREE, java.util.stream.IntStream.rangeClosed(done + 1, 3).toArray());
                pc.offerCutscenes(rest);
                pc.piece = 500;
                pc.cutAfter = cut - before;
                assertEquals(before - at[done], pc.file(0, PcClient.sha(contents.get(done))), "what came is still there at " + cut);
                pc.socket.close();
            }
            int runs = world.ended.size();
            until(() -> !receiver.transferring());
            try (PcClient pc = client()) {
                pc.needs();
                pc.offerCutscenes(sent(THREE, java.util.stream.IntStream.rangeClosed(done + 1, 3).toArray()));
                pc.piece = 500;
                pc.cutAfter = cut - before;
                assertThrows(PcClient.Cut.class, () -> {
                    for (int i = done; i < 3; i++) pc.cutscene(i - done, contents.get(i));
                });
            }
            until(() -> world.ended.size() > runs && !receiver.transferring());
            assertTrue(world.ended.get(world.ended.size() - 1).contains("broke off"), world.ended.toString());
            assertEquals(State.ORIGINAL, world.state(THREE), "cut at " + cut);
            before = cut;
            receiver.close(); // (the App was closed and opened again)
            listen();
        }
        try (PcClient pc = client()) {
            pc.needs();
            pc.cutscenes(sent(THREE, 3));
        }
        assertEquals(State.SMALLER, world.state(THREE));
    }

    // ---- a PC that has the code and means no good (the security review)

    /** The App's signs of life, which this PC doesn't read, until one of them stands in its write. */
    private PcClient onePcThatReadsNothing() throws Exception {
        PcReceiver.beatMs = 1;
        world.plays = true; // (it says so each time, which fills the connection sooner)
        PcClient pc = new PcClient(receiver.port(), 1024).connect(receiver.code(), 1, 2);
        for (int stands = 0; stands < 8; Thread.sleep(20)) {
            boolean writes = Thread.getAllStackTraces().entrySet().stream().anyMatch(t -> t.getKey().getName().equals("pc-beat")
                    && Arrays.stream(t.getValue()).anyMatch(at -> at.getMethodName().equals("implWrite")));
            stands = writes ? stands + 1 : 0;
        }
        return pc;
    }

    @Test
    void aPcThatReadsNothingDoesntOutlastACancel() throws Exception {
        try (PcClient pc = onePcThatReadsNothing()) {
            PcReceiver.lastWordsMs = 200;
            receiver.cancel();
            until(() -> !world.ended.isEmpty() && !receiver.transferring());
            assertTrue(world.ended.get(0).contains("Cancelled on the handheld"), world.ended.get(0));
            assertFalse(pc.socket.isClosed());
        }
    }

    @Test
    void cancelledTwiceThePcIsStillToldSo() throws Exception {
        try (PcClient pc = client()) {
            pc.needs();
            world.plays = true; // (so that it stands, and isn't in a read: Windows doesn't end one for that, as Android does)
            pc.offerCutscenes(sent(SHORT));
            until(() -> world.paused > 3);
            receiver.cancel();
            receiver.cancel(); // (the service asks again and again)
            assertTrue(assertThrows(PcClient.Said.class, pc::verdict).getMessage().contains("Cancelled on the handheld"));
        }
    }

    @Test
    @SuppressWarnings({"deprecation", "removal"}) // (Thread.suspend: the moment between the two sessions is too short to be met otherwise)
    void theEndOfOneConnectionLeavesTheNextAlone() throws Exception {
        try (PcClient first = onePcThatReadsNothing(); PcClient second = client()) { // (it has proved itself, and waits its turn)
            Thread standing = Thread.getAllStackTraces().keySet().stream().filter(t -> t.getName().equals("pc-beat")).findFirst().orElseThrow();
            PcReceiver.beatMs = 5_000;
            first.raw(new byte[64]); // (no frame: the first one's session ends, and its sign of life still stands)
            standing.suspend();
            try {
                world.plays = false;
                second.needs();
            } finally {
                standing.resume();
            }
            standing.join(10_000); // (its write failed, now that the second one is served)
            assertFalse(standing.isAlive());
            assertEquals(List.of(""), second.cutscenes(sent(SHORT)));
        }
        until(() -> world.ended.size() == 2);
        assertTrue(world.ended.get(1).startsWith("1 cutscene has come"), world.ended.toString());
    }

    @Test
    void aGameThatWasMovedJustBeforeGetsThemInItsNewPlace() throws Exception {
        Path old = world.game;
        Path moved = temp.resolve("card/FINAL FANTASY XIII");
        world.onBegin = () -> {
            try {
                Files.createDirectories(moved.getParent());
                Folders.move(old, moved);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            world.game = moved;
        };
        try (PcClient pc = client()) {
            pc.needs();
            assertEquals(List.of(""), pc.cutscenes(sent(SHORT)));
        }
        assertEquals(State.SMALLER, world.state(SHORT));
        assertFalse(Files.exists(old));
    }

    // ---- for a PC that makes them meanwhile

    @Test
    void anotherOfferMayFollowAndAPcThatIsStillMakingOneIsWaitedFor() throws Exception {
        PcReceiver.silentMs = 300;
        try (PcClient pc = client()) {
            pc.needs();
            pc.send(1, PcClient.offerOf("good", sent(SHORT)));
            assertEquals("", pc.cutscene(0, sent(SHORT).cutscenes.values().iterator().next()));
            for (int i = 0; i < 4; i++) {
                Thread.sleep(110);
                pc.send(9, new byte[0]);
            }
            assertEquals(List.of("", "", ""), pc.cutscenes(sent(THREE)));
        }
        String record = new String(Files.readAllBytes(world.game.resolve(SmallerCutscenes.RECORD)), StandardCharsets.UTF_8);
        assertTrue(record.startsWith("z020_us.win32.mp4 ") && record.split("\n")[0].endsWith(" good") && record.split("\n")[1].endsWith(" found"), record);
    }

    @Test
    void stoppedOnThePcInTheMiddleOfOneIsNoBreak() throws Exception {
        byte[] content = sent(SHORT).cutscenes.values().iterator().next();
        try (PcClient pc = client()) {
            pc.needs();
            receiver.pageLeft();
            pc.offerCutscenes(sent(SHORT));
            assertEquals(0, pc.file(0, PcClient.sha(content)));
            pc.send(5, Arrays.copyOf(content, 500));
            pc.send(10, new byte[0]);
            until(() -> !world.ended.isEmpty());
        }
        assertTrue(world.ended.get(0).contains("Stopped on the PC"), world.ended.toString());
        until(() -> !receiver.listening());
    }

    @Test
    void cancelledOnTheHandheldWhatCameIsKept() throws Exception {
        world.onReceiving = () -> {
            if (world.done > 0) world.stopped = true;
        };
        try (PcClient pc = client()) {
            pc.needs();
            pc.piece = 100;
            pc.offerCutscenes(sent(SHORT));
            assertThrows(IOException.class, () -> pc.cutscene(0, sent(SHORT).cutscenes.values().iterator().next()));
        }
        until(() -> !world.ended.isEmpty());
        assertTrue(world.ended.get(0).contains("Cancelled on the handheld"), world.ended.get(0));
        assertTrue(PcCutscenes.bytes(world.game) > 0);
        PcCutscenes.discard(world.game);
        assertEquals(0, PcCutscenes.bytes(world.game));
        assertFalse(Files.exists(world.game.resolve("white_data/movie/received")));
    }
}
