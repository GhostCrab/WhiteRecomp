// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program against the App's side: a transfer that stands or breaks off.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.ModSender.Ran;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PcSenderBreakTest extends PcSenderRig {
    /** Holds the App at the first bytes for a while, as a transfer that stands. */
    private void standFor(long ms) {
        boolean[] once = new boolean[1];
        onReceiving = () -> {
            if (once[0]) return;
            once[0] = true;
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }

    @Test
    void itGivesUpOnAHandheldThatStopsAnswering() throws Exception {
        PcReceiver.beatMs = 3_600_000; // (as a handheld that is gone without a word: a Wi-Fi that was switched off)
        standFor(8_000);

        Process process = start(program, Collections.emptyMap(), send("--mods", "textures", "--silence", "1"));

        boolean over = process.waitFor(6, TimeUnit.SECONDS);
        if (!over) process.destroyForcibly();
        assertTrue(over, "it still waits");
        String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(1, process.exitValue(), said);
        assertTrue(said.contains("stopped answering"), said);
    }

    @Test
    void aHandheldThatStandsAndSaysSoIsWaitedFor() throws Exception {
        PcReceiver.beatMs = 250; // (a pause for the battery: nothing is read, and the App goes on saying that it is there)
        standFor(3_000);

        Ran ran = run(send("--mods", "textures", "--silence", "2"));

        assertEquals(0, ran.code(), ran.said());
    }

    @Test
    void closingTheProgramBreaksOffAndGoingOnSendsOnlyTheRest() throws Exception {
        Object halt = new Object();
        boolean[] halted = new boolean[1], closed = new boolean[1];
        onReceiving = () -> {
            synchronized (halt) {
                halted[0] = true;
                halt.notifyAll();
                while (!closed[0]) {
                    try {
                        halt.wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        };
        Process first = start(program, Collections.emptyMap(), send("--mods", "textures"));
        synchronized (halt) {
            while (!halted[0]) {
                if (!first.isAlive()) throw new AssertionError(new String(first.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
                halt.wait(1000);
            }
            first.destroyForcibly().waitFor();
            closed[0] = true;
            halt.notifyAll();
        }
        long end = System.currentTimeMillis() + 20_000;
        while (ended.isEmpty() || receiver.transferring()) {
            assertTrue(System.currentTimeMillis() < end);
            Thread.sleep(20);
        }
        assertTrue(ended.get(0).startsWith("The connection to the PC broke off"), ended.get(0));
        onReceiving = () -> {};

        Ran second = run(send("--mods", "textures"));

        assertEquals(0, second.code(), second.said());
        assertTrue(second.said().contains("is on the handheld already"), second.said());
        assertTrue(Files.isRegularFile(handheld("hd/sys/white_imgu.win32.bin")));
    }
}
