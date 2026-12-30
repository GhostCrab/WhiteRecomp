// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program finds the two tools or says what is wrong, starts none unasked, and touches nobody's files.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PcMakesToolsTest extends PcMakesCutscenesRig {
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
}
