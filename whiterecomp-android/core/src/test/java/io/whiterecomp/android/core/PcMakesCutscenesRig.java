// SPDX-License-Identifier: GPL-3.0-or-later
// What the four PcMakes*Test classes share, so that they run side by side: the PC's program (mod-sender/), a made-up game on this PC, stand-ins
// for the two tools (resources/mod-sender/StandIn.cs), and the App's side over this computer's loopback, through a cable that can be pulled.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
abstract class PcMakesCutscenesRig {
    @TempDir static Path built;
    @TempDir Path dir;

    static Path program, standIn;
    static final Original SHORT = english("020"), THREE = english("010");

    CutsceneHandheld handheld;
    PcReceiver receiver;
    Cable cable;
    Path game, movies, data, told, temp;
    Running last;
    final List<Process> started = new ArrayList<>();

    static Original english(String number) {
        return Cutscenes.ALL.stream().filter(f -> f.language() == Language.ENGLISH && f.number().equals(number)).findFirst().orElseThrow();
    }

    /** Between the program and the handheld: it can be pulled, and whoever calls is hung up on until it is back. (A closed port takes Windows 2 s to refuse) */
    static final class Cable implements AutoCloseable {
        volatile int to;
        private volatile boolean pulled;
        final int port;
        private final ServerSocket end;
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
                        Socket pc = from.accept();
                        if (pulled) {
                            pc.close();
                            continue;
                        }
                        Socket app = new Socket(InetAddress.getLoopbackAddress(), to);
                        synchronized (this) {
                            if (pulled) { // (just now)
                                pc.close();
                                app.close();
                                continue;
                            }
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
            pulled = true;
            for (Socket socket : open) socket.close();
            open.clear();
        }

        void back() {
            pulled = false;
        }

        @Override
        public void close() throws IOException {
            end.close();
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
        handheld = new CutsceneHandheld(dir.resolve("handheld"), Language.ENGLISH, THREE);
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

    Map<String, String> environment() {
        Map<String, String> environment = new HashMap<>();
        environment.put("STAND_IN", told.toString());
        environment.put("TEMP", temp.toString());
        environment.put("TMP", temp.toString());
        environment.put("PATH", System.getenv("WINDIR") + "\\System32"); // (this PC's own FFmpeg isn't meant)
        environment.put("LOCALAPPDATA", dir.resolve("profile").toString());
        environment.put("USERPROFILE", dir.resolve("profile").toString());
        return environment;
    }

    String[] making(String... more) {
        List<String> args = new ArrayList<>(Arrays.asList("--cutscenes", "--make", "--game", game.toString(), "--data", data.toString(), "--to", "127.0.0.1:" + cable.port, "--code", receiver.code(), "--again", "150"));
        args.addAll(Arrays.asList(more));
        return args.toArray(new String[0]);
    }

    ModSender.Ran make(String... more) throws Exception {
        return ModSender.run(program, environment(), making(more));
    }

    /** Runs on its own, and what it says is collected. */
    final class Running {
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

    void until(String what, Callable<Boolean> is) throws Exception {
        long end = System.currentTimeMillis() + 20_000;
        while (!is.call()) {
            assertTrue(System.currentTimeMillis() < end, "it didn't come to that: " + what + "; " + (last == null ? "" : last.said()));
            Thread.sleep(20);
        }
    }

    /** What the converter was called for, in order. */
    List<String> calls() throws IOException {
        return Files.exists(told.resolve("log.txt")) ? Files.readAllLines(told.resolve("log.txt")) : Collections.emptyList();
    }

    static String word(String call, String name) {
        return call.replaceAll(".* " + name + "=(\\S+).*", "$1");
    }

    String snapshot() throws IOException {
        StringBuilder all = new StringBuilder();
        for (Path path : Folders.walk(dir.resolve("pc"))) all.append(path).append(' ').append(Files.size(path)).append(' ').append(Files.getLastModifiedTime(path)).append('\n');
        for (Path path : Folders.walk(built)) all.append(path).append('\n');
        return all.toString();
    }

    void nothingIsLeft() throws IOException {
        try (java.util.stream.Stream<Path> left = Files.list(temp)) {
            assertEquals(List.of(), left.collect(java.util.stream.Collectors.toList()));
        }
    }

    String record() throws IOException {
        return new String(Files.readAllBytes(handheld.game.resolve(SmallerCutscenes.RECORD)), StandardCharsets.UTF_8);
    }
}
