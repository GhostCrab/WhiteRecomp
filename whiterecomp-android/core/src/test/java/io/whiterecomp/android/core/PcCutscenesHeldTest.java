// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: a transfer of smaller cutscenes that broke off out of sight is held for the PC to come back.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.State;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class PcCutscenesHeldTest extends PcCutscenesRig {
    // ---- a PC that makes them for hours, and a handheld with its screen off

    /** One came, and the connection broke off after the page was left. */
    private void brokeOffOutOfSight() throws Exception {
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(sent(SHORT));
            assertEquals("", pc.cutscene(0, sent(SHORT).cutscenes.values().iterator().next()));
            receiver.pageLeft();
        }
        until(() -> receiver.waitsForReturn());
    }

    @Test
    void aTransferThatBrokeOffOutOfSightIsHeldForThePcToComeBack() throws Exception {
        brokeOffOutOfSight();
        assertTrue(receiver.listening() && receiver.transferring());
        assertEquals(List.of(), world.ended);
        try (PcClient stranger = new PcClient(receiver.port())) {
            assertThrows(Exception.class, () -> stranger.connect("0000000000", 1, 2)); // (the code is asked for as ever)
        }
        assertTrue(receiver.waitsForReturn());

        try (PcClient pc = client()) {
            assertEquals(107, pc.needs().size()); // (the quality, the voices, and 105 that aren't here)
            assertFalse(receiver.waitsForReturn());
            pc.cutscenes(sent(THREE));
        }

        until(() -> !receiver.listening());
        assertEquals(List.of("4 cutscenes have come and are checked. 4 of 106 are here."), world.ended); // (one before the break)
        assertEquals(State.SMALLER, world.state(THREE));
    }

    @Test
    void aPcThatDoesNotComeBackIsGivenUp() throws Exception {
        PcReceiver.returnMs = 300;
        brokeOffOutOfSight();
        until(() -> !receiver.transferring()); // (over last: it stops listening before the App is told)
        assertEquals(1, world.ended.size());
        assertTrue(world.ended.get(0).contains("broke off"), world.ended.toString());
        assertFalse(receiver.listening());
    }

    @Test
    void whileItIsHeldThePlayerCanCancelAndNoModComes() throws Exception {
        brokeOffOutOfSight();
        try (PcClient pc = new PcClient(receiver.port()).connect(receiver.code(), 1, 1)) {
            pc.send(1, PcClient.offer());
            assertThrows(Exception.class, pc::read);
        } catch (IOException e) {
            // (refused before it was read)
        }
        assertTrue(receiver.waitsForReturn() && receiver.transferring());

        receiver.cancel();

        assertFalse(receiver.listening() || receiver.transferring());
        assertEquals(1, world.ended.size());
        assertTrue(world.ended.get(0).contains("Cancelled on the handheld"), world.ended.toString());
    }

    /** The PC can't be told, and calls again every few seconds: what the Player stopped must not go on by itself, now that the page is seen. */
    @Test
    void cancelledWhileItIsHeldThePcDoesNotComeBack() throws Exception {
        brokeOffOutOfSight();
        receiver.pageBack();

        receiver.cancel();

        assertFalse(receiver.listening() || receiver.transferring());
        assertThrows(IOException.class, () -> client().needs());
        assertEquals(State.ORIGINAL, world.state(THREE));
        assertEquals(1, world.ended.size(), world.ended.toString());
    }

    @Test
    void fiveWrongCodesEndOneThatIsHeld() throws Exception {
        brokeOffOutOfSight();
        for (int i = 0; i < 5; i++) {
            assertTrue(receiver.waitsForReturn());
            try (PcClient stranger = new PcClient(receiver.port())) {
                assertThrows(Exception.class, () -> stranger.connect("0000000000", 1, 2));
            }
        }
        until(() -> !receiver.transferring());
        assertTrue(receiver.locked() && !receiver.waitsForReturn() && !receiver.listening());
        assertEquals(1, world.ended.size(), world.ended.toString());
        assertTrue(world.ended.get(0).contains("a wrong code was typed five times"), world.ended.toString());
    }

    /** It is over by the time, and just then the PC is there again: that is a transfer of its own, and runs. */
    @Test
    void aPcThatComesBackAsItIsGivenUpBeginsAnew() throws Exception {
        PcReceiver.returnMs = 300;
        PcClient[] back = {null};
        world.onEnded = () -> {
            world.onEnded = () -> {};
            try {
                back[0] = client();
                back[0].needs();
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        };
        brokeOffOutOfSight();
        receiver.pageBack();
        until(() -> back[0] != null && world.ended.size() == 1);
        try (PcClient pc = back[0]) {
            Thread.sleep(300);
            assertTrue(receiver.transferring());
            receiver.pageLeft();
            pc.cutscenes(sent(THREE));
        }
        until(() -> !receiver.listening());
        assertEquals(State.SMALLER, world.state(THREE));
    }
}
