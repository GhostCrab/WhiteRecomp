// SPDX-License-Identifier: GPL-3.0-or-later
// What the three PcCutscenes*Test classes share, so that they run side by side: a handheld that waits for a PC, and the PC's
// side with made-up MP4s (PcClient, MadeUpMp4), over real sockets on this computer's loopback.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(120)
abstract class PcCutscenesRig {
    static final CutsceneChoice FROM_PC = CutsceneHandheld.FROM_PC;
    /** One cutscene, and three. */
    static final Original SHORT = english("020"), THREE = english("010");

    @TempDir Path temp;
    CutsceneHandheld world;
    PcReceiver receiver;

    static Original english(String number) {
        return Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH && f.number().equals(number)).findFirst().orElseThrow();
    }

    CutsceneHandheld world(String name, Original... originals) throws IOException {
        return new CutsceneHandheld(temp.resolve(name), Language.ENGLISH, originals);
    }

    @BeforeEach
    void aHandheld() throws IOException {
        PcReceiver.playsMs = 0;
        world = world("handheld", THREE, SHORT);
        listen();
    }

    void listen() throws IOException {
        receiver = PcReceiver.open(world, InetAddress.getLoopbackAddress(), 0);
    }

    @AfterEach
    void over() {
        receiver.close();
        Folders.before = () -> {};
        PcReceiver.playsMs = 500;
        PcReceiver.beatMs = 5_000;
        PcReceiver.silentMs = 30_000;
        PcReceiver.lastWordsMs = 3_000;
        PcReceiver.returnMs = 15 * 60_000;
    }

    PcClient client() throws Exception {
        return new PcClient(receiver.port()).connect(receiver.code(), 1, 2);
    }

    /** The PC's side of one file, with all of its cutscenes or those numbers of them. */
    static PcClient.Sent sent(Original file, int... numbers) {
        PcClient.Sent sent = new PcClient.Sent(file.fileName() + ".heads", CutsceneIndex.text(file));
        for (Cutscene cutscene : SmallerCutscenes.of(file)) {
            if (numbers.length == 0 || Arrays.stream(numbers).anyMatch(n -> n == cutscene.number())) sent.add(cutscene.name(), MadeUpMp4.of(cutscene.scene()));
        }
        return sent;
    }

    static void until(BooleanSupplier what) throws InterruptedException {
        long end = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(20);
        while (!what.getAsBoolean()) {
            assertTrue(System.currentTimeMillis() < end, "it didn't come to that");
            Thread.sleep(5);
        }
    }

    /** Every file of the device but the originals and stand-ins themselves, by its path, with its size. */
    TreeMap<String, Long> files() throws IOException {
        TreeMap<String, Long> all = new TreeMap<>();
        for (Path file : Folders.walk(temp)) if (Files.isRegularFile(file)) all.put(temp.relativize(file).toString().replace('\\', '/'), Files.size(file));
        return all;
    }
}
