// SPDX-License-Identifier: GPL-3.0-or-later
// The PC's program (mod-sender/) makes the cutscenes that the handheld needs and sends each as it is ready: a made-up game on this PC, stand-ins
// for the two tools (resources/mod-sender/StandIn.cs), and the App's side over this computer's loopback, through a cable that can be pulled.
// (PcMakesCutscenesRig.) The last test takes the real tools and the real game, where WHITERECOMP_CUTSCENE_TOOLS names a launcher's data folder with copies of them.
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Cutscenes.Original;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

class PcMakesCutscenesTest extends PcMakesCutscenesRig {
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

    /** The game on this PC has both languages, and the handheld says which it wants: only those are made and counted. */
    @Test
    void onlyThoseOfTheVoicesThatTheHandheldWantsAreMade() throws Exception {
        Original japanese = InEachLanguage.file(Language.JAPANESE, "020");
        PcGame.original(movies, japanese);
        Cutscene one = SmallerCutscenes.of(japanese).get(0);
        Files.write(told.resolve("mp4s").resolve(one.name()), MadeUpMp4.of(one.scene()));
        handheld.wants(CutsceneChoice.NONE.sent(Language.JAPANESE));

        ModSender.Ran ran = make();

        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("1 of 1 cutscenes are on the handheld."), ran.said());
        assertEquals(State.SMALLER, handheld.state(japanese));
        assertEquals(State.ORIGINAL, handheld.state(THREE));
        assertEquals(1, calls().size());
        nothingIsLeft();
    }

    @Test
    void theQualityIsTheHandheldsUnlessAnotherIsPickedAndTheComputerGoesFirst() throws Exception {
        handheld.wants(CutsceneChoice.NONE.made(Language.ENGLISH, SmallerLevel.SMALLEST));
        ModSender.Ran ran = make("--files", "z020_us", "--anew");
        assertEquals(0, ran.code(), ran.said());
        assertTrue(ran.said().contains("Quality: Smallest"), ran.said());
        assertEquals("25", word(calls().get(0), "crf"));
        // (the computer keeps a core, and goes first)
        String call = calls().get(0);
        int here = Runtime.getRuntime().availableProcessors(), has = Long.bitCount(Long.parseLong(word(call, "processors")));
        assertEquals("BelowNormal", word(call, "priority"));
        assertEquals(here >= 4 ? here - 2 : Math.max(1, here - 1), has, call);
        assertEquals(has, Integer.parseInt(word(call, "threads")), call);
        assertTrue(call.contains(" in=" + temp.toRealPath().resolve("WhiteRecompModSender")), call); // (never the game's folder, nor the one it was started from)
        assertTrue(record().trim().endsWith(" smallest"), record());

        assertEquals(0, make("--files", "z010_us", "--quality", "good").code());
        assertEquals("20", word(calls().get(1), "crf"));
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
        Thread.sleep(600);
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
                handheld.wants(CutsceneChoice.NONE.made(Language.ENGLISH, level));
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
