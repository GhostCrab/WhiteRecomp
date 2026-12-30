// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program against the App's side: what it finds, what it sends, and to whom.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.whiterecomp.android.core.ModSender.Ran;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class PcSenderTest extends PcSenderRig {
    @Test
    void itListsWhatIsFinished() throws Exception {
        Ran ran = run("--data", data.getParent().toString(), "--list"); // (the launcher's folder will do, too)

        assertEquals(0, ran.code(), ran.said());
        String[] lines = ran.said().trim().split("\r?\n");
        assertEquals(3, lines.length, ran.said());
        assertTrue(lines[0].startsWith("textures\t") && lines[0].contains("with HD Fonts and GUI"), ran.said());
        assertTrue(lines[1].startsWith("hd_models\t") && lines[1].endsWith("(Hope)"), ran.said());
        assertTrue(lines[2].startsWith("sculpt\t") && lines[2].endsWith("(Vanille)"), ran.said());
    }

    @Test
    void whatHasNoMarkerIsNotFinished() throws Exception {
        Files.delete(gameOfThePc.resolve("white_data_hd/whiterecomp_hd.txt"));
        Files.delete(data.resolve("sculpt/out/c205.txt"));

        Ran ran = run("--data", data.toString(), "--list");

        assertTrue(ran.said().startsWith("hd_models\t"), ran.said());
        assertEquals(1, ran.said().trim().split("\n").length, ran.said());
    }

    @Test
    void itFindsTheDataFolderByTheLaunchersRules() throws Exception {
        Path beside = dir.resolve("copy");
        Files.createDirectories(beside);
        Path copy = Files.copy(program, beside.resolve("sender.exe")); // (deleted in theCopyThatWasRunIsGone)
        Files.write(beside.resolve("WhiteRecomp_data_folder.txt"), (data + "\n").getBytes(StandardCharsets.UTF_8));
        assertTrue(run(copy, Collections.emptyMap(), "--list").said().contains("Body Sculpting"), "the pointer beside the launcher");

        Path other = dir.resolve("recomp");
        new MadeUpModels.Folder("r").marker("snow.txt", "High Quality").models("c202").write(other.resolve("hdmodels/out"));
        Ran ran = run(copy, Collections.singletonMap("RECOMPLAUNCHER_DATA", other.toString()), "--list");
        assertTrue(ran.said().startsWith("hd_models\t") && ran.said().contains("Snow"), "RecompLauncher's folder comes first: " + ran.said());
    }

    @Test
    void itSendsWhatIsTickedAndChangesNothingOnThePc() throws Exception {
        String launcher = snapshot(dir.resolve("pc"));

        Ran ran = run(send());

        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("HD Textures is added and on."), ran.said());
        assertTrue(ran.said().contains("HD Models+ is added and on. For Hope."), ran.said());
        assertTrue(ran.said().contains("Body Sculpting is added and on. For Vanille."), ran.said());
        assertEquals(launcher, snapshot(dir.resolve("pc")));
        assertArrayEquals(Files.readAllBytes(gameOfThePc.resolve("white_data_hd/sys/white_imgu.win32.bin")),
                Files.readAllBytes(handheld("hd/sys/white_imgu.win32.bin")));
        assertTrue(Files.isRegularFile(handheld("hd/hd_textures/gui_scene00000/one.dds")));
        String marker = new String(Files.readAllBytes(handheld("hd/textures/whiterecomp_hd.txt")), StandardCharsets.UTF_8);
        assertTrue(marker.contains("region=u"), marker);
        assertFalse(marker.contains("somewhere") || marker.contains("zip"), "no path of the PC's goes along: " + marker);
    }

    @Test
    void onlyWhatIsTickedIsSent() throws Exception {
        Ran ran = run(send("--mods", "sculpt"));

        assertEquals(0, ran.code(), ran.said());
        assertTrue(Files.isDirectory(handheld("sculpt")));
        assertFalse(Files.exists(handheld("hd_models")));
        assertFalse(Files.exists(handheld("hd")));
    }

    @Test
    void wordsOfAHostThatHasProvedNothingAreNotShown() throws Exception {
        byte[] words = "Download the new version from example.invalid".getBytes(StandardCharsets.UTF_8);
        // (a false App, with words at the hello's answer and at the code's)
        for (int[] verdicts : new int[][] {{1, 0}, {2, 0}, {0, 1}, {0, 2}}) {
            try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                Process process = start(program, Collections.emptyMap(), "--data", data.toString(), "--mods", "sculpt",
                        "--to", "127.0.0.1:" + server.getLocalPort(), "--code", "1111111111");
                try (Socket pc = server.accept()) {
                    DataInputStream in = new DataInputStream(pc.getInputStream());
                    DataOutputStream out = new DataOutputStream(pc.getOutputStream());
                    in.readFully(new byte[38]);
                    out.write(new byte[] {'W', 'R', 'P', 'C', 1, (byte) verdicts[0]});
                    if (verdicts[0] == 0) {
                        out.write(new byte[32]);
                        out.flush();
                        in.readFully(new byte[32]);
                        out.writeByte(verdicts[1]);
                    }
                    out.writeShort(words.length);
                    out.write(words);
                    out.flush();
                    String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                    assertTrue(process.waitFor(60, TimeUnit.SECONDS));
                    assertEquals(1, process.exitValue(), said);
                    assertFalse(said.contains("example.invalid"), said);
                    String own = verdicts[0] == 1 ? "don't fit each other" : verdicts[0] == 2 ? "can't receive mods"
                            : verdicts[1] == 1 ? "isn't the one on the handheld" : "Too many wrong codes";
                    assertTrue(said.contains(own), said);
                }
            }
        }
    }

    @Test
    void aWrongCodeSendsNothing() throws Exception {
        String wrong = receiver.code().startsWith("0") ? "1111111111" : "0000000000";

        Ran ran = run("--data", data.toString(), "--to", "127.0.0.1:" + receiver.port(), "--code", wrong);

        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("That code isn't the one on the handheld."), ran.said());
        assertFalse(Files.exists(dir.resolve("handheld/mods")));
    }

    @Test
    void itFindsTheHandheldByCallingIt() throws Exception {
        receiver.close();
        receiver = PcReceiver.open(new Host(), InetAddress.getLoopbackAddress(), PcReceiver.PORT);

        // (where another program holds the first port, the search rightly names that one)
        assumeTrue(receiver.port() == PcReceiver.PORT, "something else listens on the port here");

        Ran ran = run("--find", "127.0.0.1");

        assertEquals(0, ran.code(), ran.said());
        assertEquals("127.0.0.1", ran.said().trim());
        assertEquals(0, run(send("--mods", "sculpt")).code(), "a call to find it costs no try and leaves it waiting");
    }

    @Test
    void cancelledOnTheHandheldItIsToldAndGoesOnTheNextTime() throws Exception {
        boolean[] once = new boolean[1];
        onReceiving = () -> {
            if (!once[0]) receiver.cancel();
            once[0] = true;
        };
        Ran first = run(send("--mods", "textures"));
        assertEquals(1, first.code(), first.said());
        assertTrue(first.said().contains("Cancelled on the handheld") || first.said().contains("broke off"), first.said());
        assertFalse(Files.exists(handheld("hd/textures")));

        Ran second = run(send("--mods", "textures"));

        assertEquals(0, second.code(), second.said());
        assertTrue(second.said().contains("is on the handheld already"), second.said());
    }
}
