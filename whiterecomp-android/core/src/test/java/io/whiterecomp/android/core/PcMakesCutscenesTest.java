// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program (mod-sender/) makes the cutscenes that the handheld needs and sends each as it is ready: a made-up game on this PC, stand-ins
// for the two tools (resources/mod-sender/StandIn.cs), and the App's side over this computer's loopback, through a cable that can be pulled.
// The last test takes the real tools and the real game, where WHITERECOMP_CUTSCENE_TOOLS names a launcher's data folder with copies of them.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@Timeout(120)
class PcMakesCutscenesTest {
    @TempDir static Path built;
    @TempDir Path dir;

    private static Path program, standIn;
    private static final Original SHORT = english("020"), THREE = english("010");

    private CutsceneHandheld handheld;
    private PcReceiver receiver;
    private Cable cable;
    private Path game, movies, data, told, temp;
    private Running last;
    private final List<Process> started = new ArrayList<>();

    private static Original english(String number) {
        return Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH && f.number().equals(number)).findFirst().orElseThrow();
    }

    /** Between the program and the handheld: it can be pulled, and nobody answers until it is back. */
    private static final class Cable implements AutoCloseable {
        private final int to;
        private final int port;
        private ServerSocket end;
        private final List<Socket> open = new ArrayList<>();

        Cable(int to) throws IOException {
            this.to = to;
            end = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            port = end.getLocalPort();
            carry(end);
        }

        private void carry(ServerSocket from) {
            Thread thread = new Thread(() -> {
                while (true) {
                    try {
                        Socket pc = from.accept(), app = new Socket(InetAddress.getLoopbackAddress(), to);
                        synchronized (this) {
                            open.add(pc);
                            open.add(app);
                        }
                        copy(pc, app);
                        copy(app, pc);
                    } catch (IOException e) {
                        return;
                    }
                }
            });
            thread.setDaemon(true);
            thread.start();
        }

        private static void copy(Socket from, Socket to) {
            Thread thread = new Thread(() -> {
                try (from; to) {
                    from.getInputStream().transferTo(to.getOutputStream());
                } catch (IOException e) {
                    // (pulled)
                }
            });
            thread.setDaemon(true);
            thread.start();
        }

        synchronized void pull() throws IOException {
            end.close();
            for (Socket socket : open) socket.close();
            open.clear();
        }

        synchronized void back() throws IOException {
            end = new ServerSocket();
            end.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port));
            carry(end);
        }

        @Override
        public void close() throws IOException {
            pull();
        }
    }

    @BeforeAll
    static void build() throws Exception {
        program = ModSender.build(built);
        standIn = ModSender.compile("StandIn.cs", built.resolve("stand-in.exe"));
    }

    @AfterAll
    static void theProgramThatWasRunIsGone() throws Exception {
        if (program != null) ModSender.deleteOnceFree(program);
        if (standIn != null) ModSender.deleteOnceFree(standIn);
    }

    @BeforeEach
    void aGameOnThePcTheToolsAndAHandheld() throws IOException {
        game = dir.resolve("pc/Steam/FINAL FANTASY XIII");
        movies = Files.createDirectories(game.resolve("white_data/movie"));
        Files.createDirectories(game.resolve(GameFiles.PROGRAM).getParent());
        Files.write(game.resolve(GameFiles.PROGRAM), new byte[9]);
        Files.write(game.resolve("white_data/prog/win/bin/bink2w32.dll"), new byte[9]);
        PcGame.original(movies, THREE);
        PcGame.original(movies, SHORT);
        Files.write(movies.resolve("z020_us.win32.mp4"), MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0)));
        data = dir.resolve("launcher/WhiteRecomp_data");
        Files.createDirectories(data.resolve("tools"));
        Files.copy(standIn, data.resolve("tools/bink2mp4.exe"));
        Files.copy(standIn, data.resolve("tools/ffmpeg.exe"));
        told = dir.resolve("told");
        Files.createDirectories(told.resolve("mp4s"));
        for (Original file : new Original[] {THREE, SHORT}) {
            for (Cutscene cutscene : SmallerCutscenes.of(file)) Files.write(told.resolve("mp4s").resolve(cutscene.name()), MadeUpMp4.of(cutscene.scene()));
        }
        temp = Files.createDirectory(dir.resolve("temporary files"));
        handheld = new CutsceneHandheld(dir.resolve("handheld"), THREE);
        PcReceiver.playsMs = 0;
        receiver = PcReceiver.open(handheld, InetAddress.getLoopbackAddress(), 0);
        cable = new Cable(receiver.port());
    }

    @AfterEach
    void over() throws Exception {
        Files.deleteIfExists(told.resolve("hold"));
        for (Process process : started) {
            process.destroyForcibly();
            process.waitFor();
        }
        cable.close();
        receiver.close();
        PcReceiver.playsMs = 500;
        PcReceiver.beatMs = 5_000;
        PcReceiver.returnMs = 15 * 60_000;
        for (String tool : new String[] {"bink2mp4.exe", "ffmpeg.exe"}) ModSender.deleteOnceFree(data.resolve("tools").resolve(tool));
    }

    private Map<String, String> environment() {
        Map<String, String> environment = new HashMap<>();
        environment.put("STAND_IN", told.toString());
        environment.put("TEMP", temp.toString());
        environment.put("TMP", temp.toString());
        environment.put("PATH", System.getenv("WINDIR") + "\\System32"); // (this PC's own FFmpeg isn't meant)
        environment.put("LOCALAPPDATA", dir.resolve("profile").toString());
        environment.put("USERPROFILE", dir.resolve("profile").toString());
        return environment;
    }

    private String[] making(String... more) {
        List<String> args = new ArrayList<>(Arrays.asList("--cutscenes", "--make", "--game", game.toString(), "--data", data.toString(), "--to", "127.0.0.1:" + cable.port, "--code", receiver.code()));
        args.addAll(Arrays.asList(more));
        return args.toArray(new String[0]);
    }

    private ModSender.Ran make(String... more) throws Exception {
        return ModSender.run(program, environment(), making(more));
    }

    /** Runs on its own, and what it says is collected. */
    private final class Running {
        final Process process;
        private final StringBuilder said = new StringBuilder();
        private final Thread reads;

        Running(String... more) throws IOException {
            process = ModSender.start(program, environment(), making(more));
            started.add(process);
            reads = new Thread(() -> {
                try (InputStream in = process.getInputStream()) {
                    byte[] piece = new byte[4096];
                    for (int n; (n = in.read(piece)) > 0; ) {
                        synchronized (said) {
                            said.append(new String(piece, 0, n, StandardCharsets.UTF_8));
                        }
                    }
                } catch (IOException e) {
                    // (it was ended)
                }
            });
            reads.start();
            last = this;
        }

        String said() {
            synchronized (said) {
                return said.toString();
            }
        }

        int end() throws Exception {
            assertTrue(process.waitFor(60, TimeUnit.SECONDS), said());
            reads.join();
            return process.exitValue();
        }
    }

    private void until(String what, Callable<Boolean> is) throws Exception {
        long end = System.currentTimeMillis() + 20_000;
        while (!is.call()) {
            assertTrue(System.currentTimeMillis() < end, "it didn't come to that: " + what + "; " + (last == null ? "" : last.said()));
            Thread.sleep(20);
        }
    }

    /** What the converter was called for, in order. */
    private List<String> calls() throws IOException {
        return Files.exists(told.resolve("log.txt")) ? Files.readAllLines(told.resolve("log.txt")) : Collections.emptyList();
    }

    private static String word(String call, String name) {
        return call.replaceAll(".* " + name + "=(\\S+).*", "$1");
    }

    private String snapshot() throws IOException {
        StringBuilder all = new StringBuilder();
        for (Path path : Folders.walk(dir.resolve("pc"))) all.append(path).append(' ').append(Files.size(path)).append(' ').append(Files.getLastModifiedTime(path)).append('\n');
        for (Path path : Folders.walk(built)) all.append(path).append('\n');
        return all.toString();
    }

    private void nothingIsLeft() throws IOException {
        try (java.util.stream.Stream<Path> left = Files.list(temp)) {
            assertEquals(List.of(), left.collect(java.util.stream.Collectors.toList()));
        }
    }

    private String record() throws IOException {
        return new String(Files.readAllBytes(handheld.game.resolve(SmallerCutscenes.RECORD)), StandardCharsets.UTF_8);
    }

    // ---- the tools

    @Test
    void itFindsTheToolsOrSaysWhatIsWrong() throws Exception {
        String[] ask = {"--cutscenes", "--game", game.toString(), "--data", data.toString(), "--try"};
        assertTrue(ModSender.run(program, environment(), ask).said().contains("Converter: " + data.resolve("tools/bink2mp4.exe")));

        Files.createFile(told.resolve("another-version"));
        String said = ModSender.run(program, environment(), ask).said();
        assertTrue(said.contains("a version of WhiteRecomp for Windows that this program doesn't know (bink2mp4: unknown option --crf)"), said);
        Files.delete(told.resolve("another-version"));

        Files.createFile(told.resolve("no-x264"));
        said = make().said();
        assertTrue(said.contains("This FFmpeg can't make them, it lacks libx264"), said);
        Files.delete(told.resolve("no-x264"));

        ModSender.deleteOnceFree(data.resolve("tools/ffmpeg.exe"));
        said = ModSender.run(program, environment(), ask).said();
        assertTrue(said.contains("FFmpeg wasn't found") && !said.contains("converter"), said);
        Path elsewhere = Files.createDirectory(dir.resolve("programs"));
        Files.copy(standIn, elsewhere.resolve("ffmpeg.exe"));
        Map<String, String> with = environment();
        with.put("PATH", with.get("PATH") + ";" + elsewhere);
        said = ModSender.run(program, with, ask).said();
        assertTrue(said.contains("FFmpeg: " + elsewhere.resolve("ffmpeg.exe")), said); // (where Windows finds programs)
        Files.delete(elsewhere.resolve("ffmpeg.exe"));

        ModSender.deleteOnceFree(data.resolve("tools/bink2mp4.exe"));
        ModSender.Ran ran = make();
        assertEquals(1, ran.code());
        assertTrue(ran.said().contains("The converter of WhiteRecomp for Windows wasn't found. FFmpeg wasn't found."), ran.said());
        assertEquals(List.of(), calls());
        Files.copy(standIn, elsewhere.resolve("ffmpeg.exe"));
        Files.copy(standIn, elsewhere.resolve("converter.exe"));
        ran = ModSender.run(program, environment(), "--cutscenes", "--game", game.toString(), "--data", data.toString(), "--try", "--converter",
                elsewhere.resolve("converter.exe").toString(), "--ffmpeg", elsewhere.resolve("ffmpeg.exe").toString()); // (picked by hand)
        assertEquals(0, ran.code(), ran.said());
        for (String tool : new String[] {"converter.exe", "ffmpeg.exe"}) ModSender.deleteOnceFree(elsewhere.resolve(tool));
        nothingIsLeft();
    }

    private List<String> started() throws IOException {
        return Files.exists(told.resolve("started.txt")) ? Files.readAllLines(told.resolve("started.txt")) : Collections.emptyList();
    }

    private String window(String... codeAndAddress) throws Exception {
        List<String> command = new ArrayList<>(Arrays.asList(System.getenv("WINDIR") + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
                Paths.get(getClass().getResource("/mod-sender/window.ps1").toURI()).toString(), program.toString(), data.toString(), game.toString()));
        command.addAll(Arrays.asList(codeAndAddress));
        ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
        builder.environment().putAll(environment());
        builder.environment().remove("RECOMPLAUNCHER_DATA");
        builder.environment().put("PSModuleAnalysisCachePath", "nul"); // (PowerShell's own cache would land where it was started, for want of a profile)
        builder.directory(dir.toFile());
        Process process = builder.start();
        String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.waitFor(), said);
        return said;
    }

    /** Whoever could put a file somewhere would else have it run by a look at the page. */
    @Test
    void theWindowStartsNoToolBeforeStartIsPressed() throws Exception {
        String said = window();
        assertTrue(said.contains("offers Start. Start runs the converter in "), said);
        assertEquals(List.of(), started());

        said = window("127.0.0.1:" + cable.port, receiver.code());
        assertTrue(said.contains("4 of 4 cutscenes are on the handheld."), said);
        assertTrue(started().size() > 3);
        nothingIsLeft();
    }

    /** A folder that a file, a setting or the environment names, and nobody picked. */
    @Test
    void whatLiesOnANetworkIsNotTakenByItself() throws Exception {
        String here = dir.toRealPath().toString();
        String share = "\\\\localhost\\" + here.charAt(0) + "$" + here.substring(2);
        assumeTrue(Files.exists(Paths.get(share, "launcher")), "this PC doesn't share its own drive with itself");
        Path beside = Files.createDirectory(dir.resolve("downloads"));
        Path copy = Files.copy(program, beside.resolve("sender.exe"));
        Path pointer = beside.resolve("WhiteRecomp_data_folder.txt");
        // (only asked where they are: with the share refused, it finds the launcher in this PC's own Downloads, which isn't to be started)
        String[] ask = {"--cutscenes", "--game", game.toString(), "--tools"};
        try {
            for (String named : new String[] {share, share.replace('\\', '/'), "\\\\?\\UNC\\" + share.substring(2), "\\\\.\\UNC\\" + share.substring(2)}) {
                Files.write(pointer, (named + "/launcher/WhiteRecomp_data").getBytes(StandardCharsets.UTF_8));
                ModSender.Ran ran = ModSender.run(copy, environment(), ask);
                assertFalse(ran.said().toLowerCase().contains("localhost"), named + ": " + ran.said());
            }
            Files.write(pointer, data.toString().getBytes(StandardCharsets.UTF_8));
            String local = ModSender.run(copy, environment(), ask).said();
            assertTrue(local.contains("Converter: " + data.resolve("tools/bink2mp4.exe")), local); // (the launcher's own way to name one on this PC)

            Files.delete(pointer);
            Map<String, String> with = environment();
            with.put("RECOMPLAUNCHER_DATA", share + "\\launcher\\WhiteRecomp_data");
            with.put("PATH", with.get("PATH") + ";" + share + "\\launcher\\WhiteRecomp_data\\tools");
            ModSender.Ran ran = ModSender.run(copy, with, ask);
            assertFalse(ran.said().toLowerCase().contains("localhost"), ran.said());
            assertEquals(List.of(), started());

            // (FFmpeg too, where Windows finds programs)
            Files.move(data.resolve("tools/ffmpeg.exe"), dir.resolve("launcher/ffmpeg.exe"));
            with = environment();
            with.put("PATH", with.get("PATH") + ";" + share + "\\launcher");
            ran = ModSender.run(copy, with, "--cutscenes", "--game", game.toString(), "--data", data.toString(), "--tools");
            Files.move(dir.resolve("launcher/ffmpeg.exe"), data.resolve("tools/ffmpeg.exe"));
            assertTrue(ran.said().contains("FFmpeg wasn't found."), ran.said());

            // (the converter loads the game's own DLL)
            Files.write(data.resolve("settings.txt"), ("game_dir " + share + "\\pc\\Steam\\FINAL FANTASY XIII\n").getBytes(StandardCharsets.UTF_8));
            ran = ModSender.run(copy, environment(), "--cutscenes", "--data", data.toString(), "--list");
            assertFalse(ran.said().contains("z020_us"), ran.said()); // (the owner's own game may be found by Steam's setting instead)
            assertTrue(ModSender.run(copy, environment(), "--cutscenes", "--data", data.toString(), "--game", share + "\\pc\\Steam\\FINAL FANTASY XIII", "--list").said().contains("z020_us")); // (named by hand)
        } finally {
            ModSender.deleteOnceFree(copy);
        }
    }

    /** What lies in its folder is deleted at each start: a link there must not lead that to somebody's files. */
    @Test
    void whereItsFolderIsALinkNothingIsWrittenOrDeleted() throws Exception {
        Path other = Files.createDirectory(dir.resolve("other")), theirs = Files.write(other.resolve("theirs.txt"), new byte[5]);
        Path link = temp.resolve("WhiteRecompModSender");
        assertEquals(0, new ProcessBuilder("cmd", "/c", "mklink", "/J", link.toString(), other.toString()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor());
        try {
            ModSender.run(program, environment(), "--cutscenes", "--game", game.toString(), "--list");
            ModSender.Ran ran = make();
            assertEquals(1, ran.code(), ran.said());
            assertTrue(ran.said().contains("is a link to another folder"), ran.said());
            assertEquals(List.of(theirs), Folders.list(other, ""));
        } finally {
            Files.delete(link); // (the link alone)
        }
        assertTrue(Files.exists(theirs));
    }

    // ---- making and sending

    @Test
    void itSendsWhatIsFinishedAndMakesTheRestAndLeavesNothingBehind() throws Exception {
        String before = snapshot();

        ModSender.Ran ran = make();

        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("4 of 4 cutscenes are on the handheld."), ran.said());
        assertEquals(State.SMALLER, handheld.state(THREE));
        assertEquals(State.SMALLER, handheld.state(SHORT));
        for (Cutscene cutscene : SmallerCutscenes.of(THREE)) assertArrayEquals(Files.readAllBytes(told.resolve("mp4s").resolve(cutscene.name())), Files.readAllBytes(cutscene.in(handheld.game)));
        String[] lines = record().split("\n");
        assertTrue(lines[0].startsWith("z020_us.win32.mp4 ") && lines[0].endsWith(" found") && lines[1].endsWith(" good"), record()); // (the finished one first)
        assertEquals(3, calls().size());
        assertTrue(calls().get(1).startsWith("z010_us.win32_118867312.mp4 place=118867312 crf=20 "), calls().toString());
        assertEquals(before, snapshot());
        nothingIsLeft();

        ModSender.Ran again = make();
        assertEquals(0, again.code(), again.said());
        assertEquals(3, calls().size());
    }

    @Test
    void theQualityIsTheHandheldsUnlessAnotherIsPicked() throws Exception {
        handheld.wants(CutsceneChoice.NONE.made(SmallerLevel.SMALLEST));
        ModSender.Ran ran = make("--files", "z020_us", "--anew");
        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("Quality: Smallest"), ran.said());
        assertEquals("25", word(calls().get(0), "crf"));
        assertTrue(record().trim().endsWith(" smallest"), record());

        assertEquals(0, make("--files", "z010_us", "--quality", "good").code());
        assertEquals("20", word(calls().get(1), "crf"));
    }

    @Test
    void theComputerKeepsACoreAndGoesFirst() throws Exception {
        ModSender.Ran ran = make("--files", "z020_us", "--anew");
        assertEquals(0, ran.code(), ran.said());
        String call = calls().get(0);
        int here = Runtime.getRuntime().availableProcessors(), has = Long.bitCount(Long.parseLong(word(call, "processors")));
        assertEquals("BelowNormal", word(call, "priority"));
        assertEquals(here >= 4 ? here - 2 : Math.max(1, here - 1), has, call);
        assertEquals(has, Integer.parseInt(word(call, "threads")), call);
        assertTrue(call.contains(" in=" + temp.resolve("WhiteRecompModSender")), call); // (never the game's folder, nor the one it was started from)
    }

    /** While the first is on its way, held up by a game, the next one is made; no more than two lie on the PC, and one that has arrived doesn't. */
    @Test
    void theNextIsMadeWhileOneIsSent() throws Exception {
        PcReceiver.beatMs = 100;
        handheld.onReceiving = () -> {
            if (handheld.done > 0) handheld.plays = true; // (it isn't taken before the game is over)
        };
        Running running = new Running("--files", "z010_us");
        until("two are made", () -> calls().size() == 2 && running.said().contains("the game is running"));
        Thread.sleep(1500);
        assertEquals(2, calls().size());
        Files.createFile(told.resolve("hold"));
        handheld.onReceiving = () -> {};
        handheld.plays = false;
        until("two have come, and the third is being made", () -> calls().size() == 3 && handheld.has(SmallerCutscenes.of(THREE).get(1)));
        until("they are gone from the PC", () -> {
            try (java.util.stream.Stream<Path> here = Files.list(temp.resolve("WhiteRecompModSender"))) {
                return here.noneMatch(file -> file.toString().endsWith("us.win32.mp4") || file.toString().endsWith("_118867312.mp4"));
            }
        });
        Files.delete(told.resolve("hold"));
        assertEquals(0, running.end(), running.said());
        assertEquals(State.SMALLER, handheld.state(THREE));
    }

    // ---- breaks

    @Test
    void afterABreakItGoesOnByItselfAndMakesNothingTwice() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("the finished one has come, and one is being made", () -> handheld.has(SmallerCutscenes.of(SHORT).get(0)) && calls().size() == 1);
        cable.pull();
        until("it says so", () -> running.said().contains("The handheld doesn\u2019t answer."));
        Files.delete(told.resolve("hold"));
        until("it goes on making meanwhile", () -> calls().size() == 2);
        cable.back();

        assertEquals(0, running.end(), running.said());

        assertEquals(State.SMALLER, handheld.state(THREE));
        assertEquals(3, calls().size(), calls().toString());
        nothingIsLeft();
    }

    /** The handheld took it just as the connection broke off, and nobody heard of that. */
    @Test
    void oneWhoseAnswerWasLostIsNeitherMadeNorSentAgain() throws Exception {
        handheld.onReceiving = () -> {
            if (handheld.done > 0) handheld.plays = true; // (it isn't taken before the game is over)
        };
        Running running = new Running("--files", "z010_us");
        until("the first has come over", () -> handheld.plays);
        cable.pull();
        until("it says so", () -> running.said().contains("answer."));
        handheld.onReceiving = () -> {};
        handheld.plays = false;
        until("it is taken", () -> handheld.has(SmallerCutscenes.of(THREE).get(0)));
        cable.back();

        assertEquals(0, running.end(), running.said());
        assertEquals(3, calls().size(), calls().toString());
        assertEquals(State.SMALLER, handheld.state(THREE));
        nothingIsLeft();
    }

    @Test
    void anotherCodeAfterABreakIsAskedFor() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("one is being made", () -> calls().size() == 1);
        cable.pull();
        receiver.close();
        PcReceiver other = PcReceiver.open(handheld, InetAddress.getLoopbackAddress(), 0);
        try (Cable to = new Cable(other.port())) {
            // (the same address for the program)
            to.pull();
            Cable moved = new Cable(other.port());
            moved.pull();
            ServerSocket at = new ServerSocket();
            at.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), cable.port));
            moved.carry(at);
            assertEquals(1, running.end(), running.said());
            at.close();
            moved.pull();
        } finally {
            other.close();
        }
        assertTrue(running.said().contains("The handheld shows another code now."), running.said());
        nothingIsLeft();
    }

    @Test
    void stopEndsTheToolsTellsTheHandheldAndLeavesNothing() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("one is being made", () -> calls().size() == 1 && handheld.has(SmallerCutscenes.of(SHORT).get(0)));
        long converter = Long.parseLong(word(calls().get(0), "id"));
        running.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.US_ASCII));
        running.process.getOutputStream().flush();

        assertEquals(1, running.end());

        assertTrue(running.said().contains("Stopped. 1 of 4 cutscenes are on the handheld."), running.said());
        assertFalse(ProcessHandle.of(converter).map(ProcessHandle::isAlive).orElse(false));
        nothingIsLeft();
        until("the handheld's transfer is over", () -> !handheld.ended.isEmpty());
        assertFalse(handheld.ended.get(0).contains("broke off"), handheld.ended.toString());

        Files.delete(told.resolve("hold"));
        assertEquals(0, make().code());
        assertEquals(State.SMALLER, handheld.state(THREE));
    }

    @Test
    void whatAnEndedProgramLeavesGoesWithTheNextStart() throws Exception {
        Files.createFile(told.resolve("hold"));
        Running running = new Running();
        until("one is being made", () -> calls().size() == 1);
        long converter = Long.parseLong(word(calls().get(0), "id"));
        running.process.destroyForcibly().waitFor();
        until("the converter ended with it", () -> !ProcessHandle.of(converter).map(ProcessHandle::isAlive).orElse(false));
        assertTrue(Files.exists(temp.resolve("WhiteRecompModSender/z010_us.win32.mp4.video.tmp.mp4"))); // (what it was making)

        ModSender.run(program, environment(), "--cutscenes", "--game", game.toString(), "--list");

        nothingIsLeft();
    }

    // ---- what can't be done

    @Test
    void oneThatFailsOnceIsMadeAgain() throws Exception {
        Files.createFile(told.resolve("fails-once"));
        ModSender.Ran ran = make("--files", "z010_us");
        assertEquals(0, ran.code(), ran.said());
        assertEquals(4, calls().size());
        assertEquals(State.SMALLER, handheld.state(THREE));
        nothingIsLeft();
    }

    @Test
    void oneThatCannotBeMadeIsNamedAndTheOthersGoOn() throws Exception {
        List<Cutscene> three = SmallerCutscenes.of(THREE);
        Files.delete(told.resolve("mp4s").resolve(three.get(0).name()));
        Files.write(told.resolve("mp4s").resolve(three.get(1).name()), new MadeUpMp4(three.get(1).scene().frames() - 1).bytes());

        ModSender.Ran ran = make();

        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Left out: z010_us, cutscene 1 of 3 (the converter made nothing (z010_us.win32.wmp: no movie at 16))."), ran.said());
        assertTrue(ran.said().contains("Left out: z010_us, cutscene 2 of 3 (what the converter made isn't whole)."), ran.said());
        assertTrue(handheld.has(three.get(2)));
        assertEquals(State.ORIGINAL, handheld.state(THREE));
        nothingIsLeft();
    }

    /** Discard Old Movies cut it down, before all of its cutscenes were sent. */
    @Test
    void oneWhoseOriginalIsGoneIsNamed() throws Exception {
        Files.write(movies.resolve(THREE.fileName() + ".heads"), CutsceneIndex.text(THREE).getBytes(StandardCharsets.US_ASCII));
        try (FileChannel file = FileChannel.open(movies.resolve(THREE.fileName()), StandardOpenOption.WRITE)) {
            file.truncate(4096);
        }
        ModSender.Ran ran = make();
        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Left out: z010_us, cutscene 3 of 3 (its original isn\u2019t on this PC any more)."), ran.said());
        assertEquals(State.SMALLER, handheld.state(SHORT));
        assertEquals(List.of(), calls());
    }

    @Test
    void withoutTheSpaceNothingIsMade() throws Exception {
        ModSender.Ran ran = make("--free", "300000000");
        assertEquals(1, ran.code(), ran.said());
        assertTrue(ran.said().contains("Not enough space on this PC"), ran.said());
        assertEquals(List.of(), calls());
        nothingIsLeft();
    }

    // ---- the real tools

    private static long toolsAtWork(String tools) {
        Path folder = Paths.get(tools, "tools").toAbsolutePath();
        return ProcessHandle.allProcesses().filter(p -> p.info().command().map(c -> Paths.get(c).startsWith(folder)).orElse(false)).count();
    }

    /** z020_us, 28 seconds, in both qualities; stopped in the middle; and with a break. The game's folder is only read, and is compared. */
    @Test
    void theRealToolsMakeTheShortestOne() throws Exception {
        String tools = System.getenv("WHITERECOMP_CUTSCENE_TOOLS"), real = System.getenv("WHITERECOMP_CUTSCENE_GAME");
        assumeTrue(tools != null && real != null, "no copies of the real tools named");
        data = Paths.get(tools);
        try {
            game = Paths.get(real);
            String before = Folders.walk(game).stream().map(f -> f + " " + f.toFile().length() + " " + f.toFile().lastModified()).sorted().reduce("", (a, b) -> a + b + "\n");
            for (SmallerLevel level : SmallerLevel.values()) {
                handheld.wants(CutsceneChoice.NONE.made(level));
                Files.deleteIfExists(SmallerCutscenes.of(SHORT).get(0).in(handheld.game));
                Files.deleteIfExists(handheld.game.resolve(SmallerCutscenes.RECORD));
                ModSender.Ran ran = make("--files", "z020_us", "--anew");
                assertEquals(0, ran.code(), ran.said());
                assertTrue(record().trim().endsWith(" " + level.word()), record());
                System.out.println(level + ": " + Files.size(SmallerCutscenes.of(SHORT).get(0).in(handheld.game)) + " bytes\n" + ran.said());
                nothingIsLeft();
            }
            handheld.wants(CutsceneHandheld.FROM_PC);
            for (boolean stop : new boolean[] {true, false}) {
                Files.deleteIfExists(SmallerCutscenes.of(SHORT).get(0).in(handheld.game));
                Files.deleteIfExists(handheld.game.resolve(SmallerCutscenes.RECORD));
                Running running = new Running("--files", "z020_us", "--anew");
                until("both tools are at work", () -> toolsAtWork(tools) >= 2);
                if (stop) {
                    running.process.getOutputStream().write("stop\n".getBytes(StandardCharsets.US_ASCII));
                    running.process.getOutputStream().flush();
                } else {
                    cable.pull();
                    until("it says so", () -> running.said().contains("answer."));
                    cable.back();
                }
                assertEquals(stop ? 1 : 0, running.end(), running.said());
                assertEquals(!stop, handheld.has(SmallerCutscenes.of(SHORT).get(0)));
                assertEquals(0, toolsAtWork(tools));
                nothingIsLeft();
            }
            assertEquals(before, Folders.walk(game).stream().map(f -> f + " " + f.toFile().length() + " " + f.toFile().lastModified()).sorted().reduce("", (a, b) -> a + b + "\n"));
        } finally {
            data = dir.resolve("launcher/WhiteRecomp_data");
        }
    }
}
