// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program (mod-sender/) and the smaller cutscenes: a made-up game on this PC with originals that have the places of real ones, MP4s
// beside them, and the App's side over this computer's loopback. ("on the PC the game's folder is only read, and nothing is left behind")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.CutsceneIndex.Scene;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(120)
class PcSenderCutscenesTest {
    @TempDir static Path built;
    @TempDir Path dir;

    private static Path program;
    private static final Original SHORT = english("020"), THREE = english("010"), OPENING = english("000");

    private CutsceneHandheld handheld;
    private PcReceiver receiver;
    private Path game, movies;

    private static Original english(String number) {
        return Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH && f.number().equals(number)).findFirst().orElseThrow();
    }

    @BeforeAll
    static void build() throws Exception {
        program = ModSender.build(built);
    }

    @AfterAll
    static void theProgramThatWasRunIsGone() throws Exception {
        if (program != null) ModSender.deleteOnceFree(program);
    }

    @BeforeEach
    void aGameOnThePcAndAHandheld() throws IOException {
        game = dir.resolve("pc/Steam/FINAL FANTASY XIII");
        movies = Files.createDirectories(game.resolve("white_data/movie"));
        Files.createDirectories(game.resolve(GameFiles.PROGRAM).getParent());
        Files.write(game.resolve(GameFiles.PROGRAM), new byte[9]);
        original(THREE);
        original(SHORT);
        Files.write(movies.resolve("z010_1_us.win32.wmp"), "WMP\0Ver:0.01\0\0\0\0".getBytes(StandardCharsets.US_ASCII)); // (a placeholder of the game's)
        for (Cutscene cutscene : SmallerCutscenes.of(THREE)) Files.write(movies.resolve(cutscene.name()), MadeUpMp4.of(cutscene.scene()));
        Files.write(movies.resolve("z020_us.win32.mp4"), MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0)));
        handheld = new CutsceneHandheld(dir.resolve("handheld"), THREE);
        PcReceiver.playsMs = 0;
        receiver = PcReceiver.open(handheld, InetAddress.getLoopbackAddress(), 0);
    }

    @AfterEach
    void over() {
        receiver.close();
        PcReceiver.playsMs = 500;
        PcReceiver.beatMs = 5_000;
    }

    /** One with the headers of the real one at their places, and nothing between them (a sparse file). */
    private void original(Original file) throws IOException {
        try (FileChannel out = FileChannel.open(movies.resolve(file.fileName()), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, StandardOpenOption.SPARSE)) {
            out.write(ByteBuffer.wrap("WMP\0Ver:0.01\0\0\0\0".getBytes(StandardCharsets.US_ASCII)), 0);
            List<Scene> scenes = CutsceneIndex.scenes(file);
            for (int i = 0; i < scenes.size(); i++) {
                Scene scene = scenes.get(i);
                long end = i + 1 < scenes.size() ? scenes.get(i + 1).place() : file.bytes();
                ByteBuffer head = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN).put("KB2i".getBytes(StandardCharsets.US_ASCII)).putInt((int) (end - scene.place() - 8))
                        .putInt(scene.frames()).putInt(168_656).putInt(scene.frames()).putInt(1280).putInt(736).putInt(scene.otherRate() ? 5_000_000 : 10_000_000)
                        .putInt(scene.otherRate() ? 166_833 : 333_667);
                ((java.nio.Buffer) head).position(0);
                out.write(head, scene.place());
            }
        }
    }

    private ModSender.Ran run(String... args) throws Exception {
        List<String> all = new ArrayList<>(Arrays.asList("--cutscenes", "--game", game.toString()));
        all.addAll(Arrays.asList(args));
        return ModSender.run(program, Collections.emptyMap(), all.toArray(new String[0]));
    }

    private String[] send(String... more) {
        List<String> args = new ArrayList<>(Arrays.asList("--to", "127.0.0.1:" + receiver.port(), "--code", receiver.code()));
        args.addAll(Arrays.asList(more));
        return args.toArray(new String[0]);
    }

    /** Names, sizes and times: the originals are too large to be read each time. */
    private String snapshot() throws IOException {
        StringBuilder all = new StringBuilder();
        for (Path path : Folders.walk(dir.resolve("pc"))) all.append(path).append(' ').append(Files.size(path)).append(' ').append(Files.getLastModifiedTime(path)).append('\n');
        return all.toString();
    }

    // ---- the list

    @Test
    void itListsWhatIsFinishedAndNothingThatAConversionLeft() throws Exception {
        List<Cutscene> three = SmallerCutscenes.of(THREE);
        byte[] second = Files.readAllBytes(movies.resolve(three.get(1).name()));
        Files.write(movies.resolve(three.get(1).name()), Arrays.copyOf(second, second.length - 1)); // (cut off)
        Files.write(movies.resolve(three.get(2).name()), new MadeUpMp4(three.get(2).scene().frames() - 1).bytes()); // (not all of its pictures)
        original(OPENING); // (as the owner's folder has them after a Convert Movies that was stopped)
        for (String left : new String[] {"z000_us.win32.mp4.video.tmp.mp4", "z000_us.win32.mp4.track0.tmp.pcm"}) Files.write(movies.resolve(left), second);
        Files.write(movies.resolve("z020.win32.mp4"), second); // (Japanese)
        String before = snapshot();

        ModSender.Ran ran = run("--list");

        assertEquals(0, ran.code(), ran.said());
        String[] lines = ran.said().trim().split("\r?\n");
        assertEquals(2, lines.length, ran.said());
        assertTrue(lines[0].startsWith("z010_us\t" + Files.size(movies.resolve(three.get(0).name())) + "\t1\t") && lines[0].endsWith("(1 of 3 cutscenes, 2 not whole)"), ran.said());
        assertTrue(lines[1].startsWith("z020_us\t") && lines[1].endsWith("(1 cutscene)"), ran.said());
        assertEquals(before, snapshot());
    }

    @Test
    void itFindsTheGameByTheLaunchersSetting() throws Exception {
        Path data = Files.createDirectories(dir.resolve("launcher/WhiteRecomp_data"));
        Files.write(data.resolve("settings.txt"), ("settings_version 4\ngame_dir " + game + "\n").getBytes(StandardCharsets.UTF_8));

        ModSender.Ran ran = ModSender.run(program, Collections.emptyMap(), "--cutscenes", "--data", data.toString(), "--list");

        assertTrue(ran.said().startsWith("z010_us\t"), ran.said());
    }

    // ---- the way over

    @Test
    void itSendsWhatIsNeededAndChangesNothingOnThePc() throws Exception {
        String before = snapshot();

        ModSender.Ran ran = run(send());

        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("4 cutscenes are on the handheld now."), ran.said());
        assertEquals(State.SMALLER, handheld.state(THREE));
        assertEquals(State.SMALLER, handheld.state(SHORT));
        for (Cutscene cutscene : SmallerCutscenes.of(THREE)) assertArrayEquals(Files.readAllBytes(movies.resolve(cutscene.name())), Files.readAllBytes(cutscene.in(handheld.game)));
        assertEquals(before, snapshot());

        ModSender.Ran again = run(send());
        assertEquals(0, again.code(), again.said());
        assertTrue(again.said().contains("The handheld needs nothing of this."), again.said());
    }

    /** Discard Old Movies cut the original down and kept the index. */
    @Test
    void fromADiscardedOriginalItSendsTheIndexThatIsBesideIt() throws Exception {
        Path original = movies.resolve(THREE.fileName());
        try (FileChannel file = FileChannel.open(original, StandardOpenOption.WRITE)) {
            file.truncate(4096);
        }
        ModSender.Ran without = run("--list", "--files", "z010_us");
        assertTrue(without.said().contains("1 cutscene"), without.said()); // (an older launcher's, without the index: only the first is known)
        assertEquals(1, run(send("--files", "z010_us")).code());
        assertEquals(State.ORIGINAL, handheld.state(THREE));

        Files.write(movies.resolve(THREE.fileName() + ".heads"), CutsceneIndex.text(THREE).getBytes(StandardCharsets.US_ASCII));
        ModSender.Ran ran = run(send("--files", "z010_us"));

        assertEquals(0, ran.code(), ran.said());
        assertEquals(State.SMALLER, handheld.state(THREE));
        assertEquals(State.STAND_IN, handheld.state(SHORT));
    }

    @Test
    void closingTheProgramBreaksOffAndGoingOnSendsOnlyTheRest() throws Exception {
        long all = Files.size(movies.resolve(SmallerCutscenes.of(THREE).get(0).name()));
        Process[] first = new Process[1];
        Object started = new Object();
        handheld.onReceiving = () -> {
            if (handheld.done <= all) return; // (into the second one)
            synchronized (started) {
                first[0].destroyForcibly();
            }
        };
        synchronized (started) {
            List<String> args = new ArrayList<>(Arrays.asList("--cutscenes", "--game", game.toString()));
            args.addAll(Arrays.asList(send()));
            first[0] = ModSender.start(program, Collections.emptyMap(), args.toArray(new String[0]));
        }
        assertTrue(first[0].waitFor(30, TimeUnit.SECONDS));
        long end = System.currentTimeMillis() + 20_000;
        while (handheld.ended.isEmpty() || receiver.transferring()) {
            assertTrue(System.currentTimeMillis() < end);
            Thread.sleep(20);
        }
        handheld.onReceiving = () -> {};
        assertTrue(handheld.has(SmallerCutscenes.of(THREE).get(0)));

        ModSender.Ran second = run(send());

        assertEquals(0, second.code(), second.said());
        assertTrue(second.said().contains("on the handheld already"), second.said());
        assertEquals(State.SMALLER, handheld.state(THREE));
        assertEquals(State.SMALLER, handheld.state(SHORT));
    }

    /** Longer than it waits for a handheld that says nothing. */
    @Test
    void aGameOnTheHandheldIsWaitedForAndSaidSo() throws Exception {
        PcReceiver.beatMs = 300;
        boolean[] played = {false};
        long[] began = {0};
        handheld.onReceiving = () -> {
            if (handheld.done > 0 && !played[0]) {
                played[0] = true;
                began[0] = System.currentTimeMillis();
                handheld.plays = true;
            }
        };
        handheld.onPause = () -> {
            if (System.currentTimeMillis() - began[0] > 5_000) handheld.plays = false;
        };

        ModSender.Ran ran = run(send("--silence", "2"));

        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("The handheld waits: the game is running. It goes on by itself after it."), ran.said());
        assertEquals(State.SMALLER, handheld.state(THREE));
    }

    // ---- what doesn't go

    @Test
    void anotherEditionsCutscenesAreNotSent() throws Exception {
        Path original = movies.resolve(SHORT.fileName());
        try (FileChannel file = FileChannel.open(original, StandardOpenOption.WRITE)) {
            file.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(0, 847), 16 + 8);
        }
        Files.write(movies.resolve("z020_us.win32.mp4"), new MadeUpMp4(847).bytes());

        ModSender.Ran ran = run(send("--files", "z020_us"));

        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("another edition"), ran.said());
        assertEquals(State.STAND_IN, handheld.state(SHORT));
    }

    @Test
    void withoutTheChoiceOnTheHandheldItSaysWhereThatIs() throws Exception {
        handheld.wants(CutsceneChoice.NONE);

        ModSender.Ran ran = run(send());

        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Settings, Cutscenes"), ran.said());
        assertFalse(handheld.has(SmallerCutscenes.of(THREE).get(0)));
    }

    /** It knows the code, reads no piece, and goes on talking. */
    @Test
    void aHandheldThatSaysMoreThanWasAskedIsLeft() throws Exception {
        String code = "1111111111";
        byte[] whole = MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0));
        ByteBuffer large = ByteBuffer.allocate(whole.length + (32 << 20)).put(whole).putInt(32 << 20).put("free".getBytes(StandardCharsets.US_ASCII)); // (more than waits in a connection)
        Files.write(movies.resolve("z020_us.win32.mp4"), large.array());
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Process process = ModSender.start(program, Collections.emptyMap(), "--cutscenes", "--game", game.toString(), "--files", "z020_us", "--to", "127.0.0.1:" + server.getLocalPort(),
                    "--code", code);
            try (Socket pc = server.accept()) {
                DataInputStream in = new DataInputStream(pc.getInputStream());
                java.io.OutputStream out = pc.getOutputStream();
                byte[] hello = new byte[38], answer = new byte[38];
                in.readFully(hello);
                System.arraycopy(new byte[] {'W', 'R', 'P', 'C', 1, 0}, 0, answer, 0, 6);
                out.write(answer);
                in.readFully(new byte[32]);
                byte[] key = PcWire.key(code, Arrays.copyOfRange(hello, 6, 38), new byte[32]);
                out.write(0);
                out.write(PcWire.hmac(key, PcWire.ascii("wr server"), hello, answer));
                PcWire.In from = new PcWire.In(in, PcWire.hmac(key, PcWire.ascii("wr keys c"), hello, answer));
                PcWire.Out to = new PcWire.Out(out, PcWire.hmac(key, PcWire.ascii("wr keys s"), hello, answer));
                to.write(PcWire.NEEDS, "quality any\nneed z020_us.win32.mp4 16 848\n".getBytes(StandardCharsets.US_ASCII));
                while (from.read(1 << 20).type() != PcWire.FILE) {} // (its offer, and signs of life)
                to.write(PcWire.HERE, new byte[8]);
                long end = System.currentTimeMillis() + 15_000;
                try {
                    while (process.isAlive() && System.currentTimeMillis() < end) {
                        to.write(PcWire.PLAN, new byte[1024]);
                        Thread.sleep(20);
                    }
                } catch (IOException e) {
                    // (it has hung up)
                }
                boolean over = process.waitFor(10, TimeUnit.SECONDS);
                if (!over) process.destroyForcibly();
                String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(over, "it goes on listening: " + said);
                assertEquals(1, process.exitValue(), said);
                assertTrue(said.contains("answered with something else"), said);
            }
        }
    }

    @Test
    void anAppFromBeforeThatTakesNoneIsNamed() throws Exception {
        try (ServerSocket before = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Process process = ModSender.start(program, Collections.emptyMap(), "--cutscenes", "--game", game.toString(), "--to", "127.0.0.1:" + before.getLocalPort(), "--code", "1111111111");
            try (Socket pc = before.accept()) {
                byte[] hello = new byte[38];
                new DataInputStream(pc.getInputStream()).readFully(hello);
                assertEquals(2, hello[5]);
                pc.getOutputStream().write(new byte[] {'W', 'R', 'P', 'C', 1, 2});
                String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(said.contains("can't receive cutscenes this way. Update it."), said);
            }
            assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        }
    }
}
