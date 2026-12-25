// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program (mod-sender/) against the App's side: built with the compiler that comes with Windows, run without its window, on
// made-up folders of a launcher, over this computer's loopback. On a PC without that compiler the tests are skipped.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@org.junit.jupiter.api.Timeout(120)
class PcSenderTest {
    @TempDir static Path built;
    @TempDir Path dir;

    private static Path program;

    @BeforeAll
    static void build() throws Exception {
        String windows = System.getenv("WINDIR");
        assumeTrue(windows != null && Files.exists(Paths.get(windows, "Microsoft.NET/Framework64/v4.0.30319/csc.exe")), "no C# compiler here");
        Path script = Paths.get(System.getProperty("modSender"), "build.cmd");
        Process build = new ProcessBuilder("cmd", "/c", script.toString(), built.toString()).redirectErrorStream(true).start();
        String said = new String(build.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, build.waitFor(), said);
        program = built.resolve("WhiteRecompModSender.exe");
    }

    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig("A=1\n");
    private PcReceiver receiver;
    private volatile Runnable onReceiving = () -> {};
    private final List<String> ended = Collections.synchronizedList(new ArrayList<>());
    private Path game, data, gameOfThePc;

    private ModFolders folders() {
        return new ModFolders(Collections.singletonList(dir.resolve("handheld/mods")));
    }

    private final class Host implements PcReceiver.Host, ModImport.Device {
        @Override
        public ModImport.Device device() {
            return this;
        }

        @Override
        public ModFolders folders() {
            return PcSenderTest.this.folders();
        }

        @Override
        public String begin(List<String> mods) {
            return null;
        }

        @Override
        public void receiving(String mod, long done, long total) {
            if (done > 0) onReceiving.run();
        }

        @Override
        public String added(ModImport.Found found) throws IOException {
            Mods mods = Mods.of(config, folders(), store, change -> "");
            String more = mods.added(found, true);
            mods.writeLines(config);
            return more;
        }

        @Override
        public void ended(String said, boolean wrong) {
            ended.add(said);
        }

        @Override
        public String busy() {
            return null;
        }

        @Override
        public long freeBytes(Path folder) {
            return -1;
        }

        @Override
        public boolean stopped() {
            return false;
        }

        @Override
        public boolean batteryLow() {
            return false;
        }

        @Override
        public void pause() {}

        @Override
        public Path game() {
            return game;
        }

        @Override
        public boolean moves() {
            return true;
        }
    }

    @BeforeEach
    void aLauncherAndAHandheld() throws IOException {
        game = MadeUpHd.game(dir.resolve("handheld/card"));
        gameOfThePc = dir.resolve("pc/steam/FINAL FANTASY XIII");
        data = dir.resolve("pc/launcher/WhiteRecomp_data");
        Files.createDirectories(data);
        Files.write(data.resolve("settings.txt"), ("settings_version 4\ngame_dir " + gameOfThePc + "\nhd 1\n").getBytes(StandardCharsets.UTF_8));
        Map<String, byte[]> textures = MadeUpHd.folder(300_000);
        textures.put("whiterecomp_hd_gui.txt", "# made up\narchive=fonts.rar\narchive_path=C:/private/fonts.rar\nfiles=2\n".getBytes(StandardCharsets.UTF_8));
        textures.put("hd_textures/hash_database.txt", "0123456789abcdef one\n".getBytes(StandardCharsets.UTF_8));
        textures.put("hd_textures/gui_scene00000/one.dds", new byte[200]);
        MadeUpHd.write(gameOfThePc.resolve("white_data_hd"), textures);
        new MadeUpModels.Folder("hd").marker("hope.txt", "Ultimate").models("c204", "c004").write(data.resolve("hdmodels/out"));
        new MadeUpModels.Folder("sc").marker("c205.txt", "5555555").models("c205", "c005").write(data.resolve("sculpt/out"));
        receiver = PcReceiver.open(new Host(), InetAddress.getLoopbackAddress(), 0);
    }

    @AfterEach
    void over() {
        if (receiver != null) receiver.close();
        PcReceiver.beatMs = 5_000;
    }

    /**
     * Windows may hold a program's file for a moment after the program ended, and JUnit, which then can't delete the temporary folder,
     * fails the test that passed (CI, 2026-12-25). So what was run is deleted here first, as soon as Windows lets go of it.
     */
    private static void deleteOnceFree(Path exe) throws Exception {
        long end = System.currentTimeMillis() + 30_000;
        while (true) {
            try {
                Files.deleteIfExists(exe);
                return;
            } catch (AccessDeniedException held) {
                if (System.currentTimeMillis() > end) throw held;
                Thread.sleep(20);
            }
        }
    }

    @AfterEach
    void theCopyThatWasRunIsGone() throws Exception {
        deleteOnceFree(dir.resolve("copy/sender.exe"));
    }

    @AfterAll
    static void theProgramThatWasRunIsGone() throws Exception {
        if (program != null) deleteOnceFree(program);
    }

    private record Ran(int code, String said) {}

    private Process start(Path exe, Map<String, String> environment, String... args) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(exe.toString());
        command.addAll(Arrays.asList(args));
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().remove("RECOMPLAUNCHER_DATA");
        builder.environment().putAll(environment);
        return builder.start();
    }

    private Ran run(String... args) throws Exception {
        return run(program, Collections.emptyMap(), args);
    }

    private Ran run(Path exe, Map<String, String> environment, String... args) throws Exception {
        Process process = start(exe, environment, args);
        String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), said);
        return new Ran(process.exitValue(), said);
    }

    private String[] send(String... more) {
        List<String> args = new ArrayList<>(Arrays.asList("--data", data.toString(), "--to", "127.0.0.1:" + receiver.port(),
                "--code", receiver.code().toLowerCase(java.util.Locale.ROOT)));
        args.addAll(Arrays.asList(more));
        return args.toArray(new String[0]);
    }

    private static String snapshot(Path folder) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            StringBuilder all = new StringBuilder();
            for (Path path : (Iterable<Path>) walk.sorted()::iterator) {
                all.append(path);
                if (Files.isRegularFile(path)) all.append(' ').append(Arrays.hashCode(Files.readAllBytes(path))).append(' ').append(Files.getLastModifiedTime(path));
                all.append('\n');
            }
            return all.toString();
        }
    }

    private Path handheld(String rel) {
        return dir.resolve("handheld/mods").resolve(rel);
    }

    @Test
    void itListsWhatIsFinished() throws Exception {
        Ran ran = run("--data", data.getParent().toString(), "--list"); // (the launcher's folder will do, too)

        assertEquals(0, ran.code, ran.said);
        String[] lines = ran.said.trim().split("\r?\n");
        assertEquals(3, lines.length, ran.said);
        assertTrue(lines[0].startsWith("textures\t") && lines[0].contains("with HD Fonts and GUI"), ran.said);
        assertTrue(lines[1].startsWith("hd_models\t") && lines[1].endsWith("(Hope)"), ran.said);
        assertTrue(lines[2].startsWith("sculpt\t") && lines[2].endsWith("(Vanille)"), ran.said);
    }

    @Test
    void whatHasNoMarkerIsNotFinished() throws Exception {
        Files.delete(gameOfThePc.resolve("white_data_hd/whiterecomp_hd.txt"));
        Files.delete(data.resolve("sculpt/out/c205.txt"));

        Ran ran = run("--data", data.toString(), "--list");

        assertTrue(ran.said.startsWith("hd_models\t"), ran.said);
        assertEquals(1, ran.said.trim().split("\n").length, ran.said);
    }

    @Test
    void itFindsTheDataFolderByTheLaunchersRules() throws Exception {
        Path beside = dir.resolve("copy");
        Files.createDirectories(beside);
        Path copy = Files.copy(program, beside.resolve("sender.exe")); // (deleted in theCopyThatWasRunIsGone)
        Files.write(beside.resolve("WhiteRecomp_data_folder.txt"), (data + "\n").getBytes(StandardCharsets.UTF_8));
        assertTrue(run(copy, Collections.emptyMap(), "--list").said.contains("Body Sculpting"), "the pointer beside the launcher");

        Path other = dir.resolve("recomp");
        new MadeUpModels.Folder("r").marker("snow.txt", "High Quality").models("c202").write(other.resolve("hdmodels/out"));
        Ran ran = run(copy, Collections.singletonMap("RECOMPLAUNCHER_DATA", other.toString()), "--list");
        assertTrue(ran.said.startsWith("hd_models\t") && ran.said.contains("Snow"), "RecompLauncher's folder comes first: " + ran.said);
    }

    @Test
    void itSendsWhatIsTickedAndChangesNothingOnThePc() throws Exception {
        String launcher = snapshot(dir.resolve("pc"));

        Ran ran = run(send());

        assertEquals(0, ran.code, ran.said);
        assertTrue(ran.said.contains("HD Textures is added and on."), ran.said);
        assertTrue(ran.said.contains("HD Models+ is added and on. For Hope."), ran.said);
        assertTrue(ran.said.contains("Body Sculpting is added and on. For Vanille."), ran.said);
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

        assertEquals(0, ran.code, ran.said);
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
        standFor(25_000);

        Process process = start(program, Collections.emptyMap(), send("--mods", "textures", "--silence", "3"));

        boolean over = process.waitFor(15, TimeUnit.SECONDS);
        if (!over) process.destroyForcibly();
        assertTrue(over, "it still waits");
        String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(1, process.exitValue(), said);
        assertTrue(said.contains("stopped answering"), said);
    }

    @Test
    void aHandheldThatStandsAndSaysSoIsWaitedFor() throws Exception {
        PcReceiver.beatMs = 500; // (a pause for the battery: nothing is read, and the App goes on saying that it is there)
        standFor(8_000);

        Ran ran = run(send("--mods", "textures", "--silence", "3"));

        assertEquals(0, ran.code, ran.said);
    }

    @Test
    void aWrongCodeSendsNothing() throws Exception {
        String wrong = receiver.code().startsWith("0") ? "1111111111" : "0000000000";

        Ran ran = run("--data", data.toString(), "--to", "127.0.0.1:" + receiver.port(), "--code", wrong);

        assertEquals(1, ran.code, ran.said);
        assertTrue(ran.said.contains("That code isn't the one on the handheld."), ran.said);
        assertFalse(Files.exists(dir.resolve("handheld/mods")));
    }

    @Test
    void cancelledOnTheHandheldItIsToldAndGoesOnTheNextTime() throws Exception {
        boolean[] once = new boolean[1];
        onReceiving = () -> {
            if (!once[0]) receiver.cancel();
            once[0] = true;
        };
        Ran first = run(send("--mods", "textures"));
        assertEquals(1, first.code, first.said);
        assertTrue(first.said.contains("Cancelled on the handheld") || first.said.contains("broke off"), first.said);
        assertFalse(Files.exists(handheld("hd/textures")));

        Ran second = run(send("--mods", "textures"));

        assertEquals(0, second.code, second.said);
        assertTrue(second.said.contains("is on the handheld already"), second.said);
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

        assertEquals(0, second.code, second.said);
        assertTrue(second.said.contains("is on the handheld already"), second.said);
        assertTrue(Files.isRegularFile(handheld("hd/sys/white_imgu.win32.bin")));
    }

    @Test
    void itFindsTheHandheldByCallingIt() throws Exception {
        receiver.close();
        receiver = PcReceiver.open(new Host(), InetAddress.getLoopbackAddress(), PcReceiver.PORT);

        // (where another program holds the first port, the search rightly names that one)
        assumeTrue(receiver.port() == PcReceiver.PORT, "something else listens on the port here");

        Ran ran = run("--find", "127.0.0.1");

        assertEquals(0, ran.code, ran.said);
        assertEquals("127.0.0.1", ran.said.trim());
        assertEquals(0, run(send("--mods", "sculpt")).code, "a call to find it costs no try and leaves it waiting");
    }
}
