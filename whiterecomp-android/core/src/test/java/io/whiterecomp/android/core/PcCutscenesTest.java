// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: the smaller cutscenes that a PC sends, over real sockets on this computer's loopback and into a real folder, with made-up MP4s
// (PcClient, MadeUpMp4). ("what comes from a PC lands only under the names of the game's own English cutscenes, in their own place, and never
// more than was announced", "an original is never gone before every cutscene of its file is there, checked and noted, whatever is cut off when",
// "nothing half received is taken for whole", "nothing is received while the game runs, and Play works at once")
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class PcCutscenesTest extends PcCutscenesRig {
    // ---- what comes

    @Test
    void whatIsSentIsInItsPlaceAndItsOriginalGoesWithTheLast() throws Exception {
        PcClient.Sent three = sent(THREE);
        List<Cutscene> cutscenes = SmallerCutscenes.of(THREE);
        List<byte[]> contents = new ArrayList<>(three.cutscenes.values());
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(three);
            for (int i = 0; i < 3; i++) {
                assertEquals(State.ORIGINAL, world.state(THREE), "gone before cutscene " + (i + 1));
                assertEquals("", pc.cutscene(i, contents.get(i)));
                assertTrue(world.has(cutscenes.get(i)), "it may go on the PC, so it is here");
            }
            assertEquals(State.SMALLER, world.state(THREE));
            pc.send(10, new byte[0]);
            until(() -> !world.ended.isEmpty());
        }
        for (int i = 0; i < 3; i++) assertArrayEquals(contents.get(i), Files.readAllBytes(world.game.resolve("white_data/movie/" + cutscenes.get(i).name())));
        assertEquals(State.ORIGINAL, world.state(SHORT));
        assertTrue(Files.exists(world.game.resolve(THREE.name() + ".heads")));
        assertTrue(world.told > 0);
        assertEquals("3 cutscenes have come and are checked. 3 of 106 are here.", world.ended.get(0));
        assertFalse(world.wrong.get(0));
        assertEquals(world.total, world.done);
        assertFalse(files().keySet().stream().anyMatch(name -> name.contains("/received")), files().toString());
        assertEquals(SmallerCutscenes.FOUND, new String(Files.readAllBytes(world.game.resolve(SmallerCutscenes.RECORD)), StandardCharsets.UTF_8).trim().split("[ \n]")[3]);
    }

    @Test
    void theAppSaysWhatItNeedsAndOnlyThat() throws Exception {
        List<Cutscene> three = SmallerCutscenes.of(THREE);
        try (PcClient pc = client()) {
            List<String> needs = pc.needs();
            assertEquals("quality any", needs.get(0));
            assertEquals(108, needs.size());
            assertEquals("voices English", needs.get(1));
            assertEquals("need z000_us.win32.mp4 16 5160", needs.get(2));
            assertTrue(needs.contains("need z016_us.win32_183886044.mp4 183886044 6480"), needs.toString());
            pc.cutscenes(sent(THREE, 2));
        }
        until(() -> !world.ended.isEmpty());
        world.wants(CutsceneChoice.NONE.made(Language.ENGLISH, SmallerLevel.SMALLEST));
        try (PcClient pc = client()) {
            List<String> needs = pc.needs();
            assertEquals("quality smallest", needs.get(0));
            assertEquals(107, needs.size());
            assertFalse(needs.stream().anyMatch(line -> line.contains(three.get(1).name())));
            pc.offerCutscenes(sent(THREE, 2)); // (offered all the same)
            assertThrows(PcClient.Said.class, pc::verdict);
        }
    }

    @Test
    void withoutTheChoiceNothingIsToldOrTaken() throws Exception {
        for (CutsceneChoice choice : List.of(CutsceneChoice.NONE, CutsceneChoice.BOTH, CutsceneChoice.original(Language.ENGLISH))) {
            world.wants(choice);
            TreeMap<String, Long> before = files();
            try (PcClient pc = client()) {
                PcClient.Said said = assertThrows(PcClient.Said.class, pc::needs);
                assertTrue(said.getMessage().contains("send them from my PC"), said.getMessage());
            }
            assertEquals(before, files());
        }
        Folders.delete(world.game);
        try (PcClient pc = client()) {
            assertTrue(assertThrows(PcClient.Said.class, pc::needs).getMessage().startsWith("The game isn"));
        }
        assertEquals(List.of(), world.ended);
    }

    @Test
    void besideOtherWorkNothingIsTaken() throws Exception {
        world.refuses = "A Build is running.";
        TreeMap<String, Long> before = files();
        try (PcClient pc = client()) {
            assertEquals("A Build is running.", assertThrows(PcClient.Said.class, pc::needs).getMessage());
        }
        assertEquals(before, files());
    }

    // ---- names, sizes, the index

    @Test
    void onlyTheNamesOfTheGamesOwnEnglishCutscenesAreTaken() throws Exception {
        byte[] whole = MadeUpMp4.of(CutsceneIndex.scenes(SHORT).get(0));
        TreeMap<String, Long> before = files();
        for (String name : new String[] {"../z020_us.win32.mp4", "/sdcard/z020_us.win32.mp4", "C:\\z020_us.win32.mp4", "received/../z020_us.win32.mp4", "Z020_US.win32.mp4",
                "z020_us.win32.mp4\u0000", "z020.win32.mp4", "z020_us.win32.wmp", "smaller-cutscenes.txt", "z010_us.win32.mp4"}) {
            try (PcClient pc = client()) {
                pc.needs();
                pc.offerCutscenes(new PcClient.Sent("z020_us.win32.wmp.heads", CutsceneIndex.text(SHORT)).add(name, whole));
                assertTrue(assertThrows(PcClient.Said.class, pc::verdict, name).getMessage().contains("didn\u2019t ask for"), name);
            }
        }
        for (String index : new String[] {"../z020_us.win32.wmp.heads", "z020.win32.wmp.heads"}) {
            try (PcClient pc = client()) {
                pc.needs();
                pc.offerCutscenes(new PcClient.Sent(index, CutsceneIndex.text(SHORT)).add("z020_us.win32.mp4", whole));
                assertThrows(PcClient.Said.class, pc::verdict, index);
            }
        }
        try (PcClient pc = client()) { // (one file twice)
            pc.needs();
            pc.offerCutscenes(sent(THREE, 1), sent(THREE, 2));
            assertThrows(PcClient.Said.class, pc::verdict);
        }
        assertEquals(before, files());
    }

    @Test
    void aMissingOrAnotherIndexIsRefused() throws Exception {
        String right = CutsceneIndex.text(THREE);
        TreeMap<String, Long> before = files();
        for (String index : new String[] {"", right.substring(0, right.length() - 1), right.replace("16 2184 ", "16 2185 "), right.replace("118867312", "118777884"), right + "9 9 9 9 9 9\n",
                CutsceneIndex.text(SHORT)}) {
            PcClient.Sent sent = new PcClient.Sent("z010_us.win32.wmp.heads", index);
            sent.cutscenes.putAll(sent(THREE).cutscenes);
            try (PcClient pc = client()) {
                pc.needs();
                pc.offerCutscenes(sent);
                String said = assertThrows(PcClient.Said.class, pc::verdict).getMessage();
                assertTrue(said.startsWith("z010_us on the PC isn\u2019t the one"), said);
            }
        }
        assertEquals(before, files());
    }

    @Test
    void noMoreThanWasAnnouncedIsWrittenAndNoMoreCanBeAnnounced() throws Exception {
        PcClient.Sent sent = sent(SHORT);
        byte[] content = sent.cutscenes.values().iterator().next();
        TreeMap<String, Long> before = files();
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(sent);
            assertEquals(0, pc.file(0, PcClient.sha(content)));
            pc.send(5, new byte[content.length + 1]);
            assertThrows(IOException.class, pc::verdict);
        }
        until(() -> !world.ended.isEmpty() && !receiver.transferring());
        assertEquals(0, PcCutscenes.bytes(world.game));
        PcCutscenes.discard(world.game);
        sent.size.put("z020_us.win32.mp4", 2 * SHORT.bytes()); // (its first 16 bytes aren't the cutscene's)
        for (long size : new long[] {2 * SHORT.bytes(), 1L << 50, 0, -1}) {
            sent.size.put("z020_us.win32.mp4", size);
            try (PcClient pc = client()) {
                pc.needs();
                pc.offerCutscenes(sent);
                assertThrows(PcClient.Said.class, pc::verdict);
            }
        }
        assertEquals(before, files());
        for (int index : new int[] {-1, 1}) { // (one that wasn't offered)
            try (PcClient pc = client()) {
                pc.needs();
                pc.offerCutscenes(sent(SHORT));
                assertThrows(IOException.class, () -> pc.file(index, new byte[32]));
            }
        }
        assertEquals(before, files());
    }

    // ---- what isn't what it should be

    @Test
    void oneThatIsNotAsItsOriginalIsRefusedAndTheOthersGoOn() throws Exception {
        List<Cutscene> cutscenes = SmallerCutscenes.of(THREE);
        PcClient.Sent sent = sent(THREE);
        MadeUpMp4 fewer = new MadeUpMp4(cutscenes.get(1).scene().frames() - 1);
        sent.add(cutscenes.get(1).name(), fewer.bytes());
        List<String> said;
        try (PcClient pc = client()) {
            pc.needs();
            said = pc.cutscenes(sent);
        }
        until(() -> !world.ended.isEmpty());
        assertEquals(List.of("", "z010_us, cutscene 2 of 3: it has 3193 pictures of 3194", ""), said);
        assertEquals(State.ORIGINAL, world.state(THREE), "one is missing");
        assertFalse(world.has(cutscenes.get(1)));
        assertFalse(Files.exists(world.game.resolve("white_data/movie/" + cutscenes.get(1).name())));
        assertTrue(world.wrong.get(0));
        assertTrue(world.ended.get(0).endsWith("2 of 106 are here. Not taken: z010_us, cutscene 2 of 3: it has 3193 pictures of 3194."), world.ended.get(0));
        assertEquals(0, PcCutscenes.bytes(world.game));

        byte[] cut = sent(SHORT).cutscenes.values().iterator().next(); // (one that a conversion left half)
        try (PcClient pc = client()) {
            pc.needs();
            assertFalse(pc.cutscenes(new PcClient.Sent("z020_us.win32.wmp.heads", CutsceneIndex.text(SHORT)).add("z020_us.win32.mp4", Arrays.copyOf(cut, cut.length - 1))).get(0).isEmpty());
        }
        assertEquals(State.ORIGINAL, world.state(SHORT));
    }

    @Test
    void anotherSumIsNotKeptAndItMayComeAgain() throws Exception {
        byte[] content = sent(SHORT).cutscenes.values().iterator().next();
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(sent(SHORT));
            assertEquals(0, pc.file(0, new byte[32]));
            pc.send(5, content);
            assertEquals("the sum didn't fit", pc.verdict());
            assertEquals(State.ORIGINAL, world.state(SHORT));
            assertEquals("", pc.cutscene(0, content));
            pc.send(10, new byte[0]);
        }
        assertEquals(State.SMALLER, world.state(SHORT));
        until(() -> !world.ended.isEmpty());
        assertEquals(world.total, world.done);
    }

    // ---- broken off

    @Test
    void aPartOfAnotherContentDoesntStay() throws Exception {
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(sent(SHORT));
            pc.cutAfter = 100;
            assertThrows(PcClient.Cut.class, () -> pc.cutscene(0, sent(SHORT).cutscenes.values().iterator().next()));
        }
        until(() -> !world.ended.isEmpty() && !receiver.transferring());
        assertEquals(100, PcCutscenes.bytes(world.game));
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(sent(THREE));
            pc.file(0, new byte[32]);
            assertEquals(0, PcCutscenes.bytes(world.game));
        }
    }

    /** The process ended: with one come and not in its inbox place, with one noted and not in the game's, and with all of a file there beside its original. */
    @Test
    void endedInTheMiddleNoOriginalIsGoneTooEarlyAndNothingHalfIsTaken() throws Exception {
        for (String moment : List.of("1 PcInbox.place", "2 Folders.move < SmallerCutscenes.put", "1 Folders.move < Cutscenes.putStandIn")) {
            String when = "ended before " + moment;
            CutsceneHandheld w = world("cut" + Math.abs(moment.hashCode()), THREE);
            Cuts.before(moment, null, hook -> {}, () -> send(w, THREE));
            assertEquals(State.ORIGINAL, w.state(THREE), when);
            for (Cutscene cutscene : SmallerCutscenes.of(THREE)) {
                Path mp4 = cutscene.in(w.game);
                if (Files.exists(mp4)) assertArrayEquals(MadeUpMp4.of(cutscene.scene()), Files.readAllBytes(mp4), when);
                assertEquals(Files.exists(mp4), w.has(cutscene), when + ": in place and not noted, or the other way round");
            }
            send(w, THREE);
            assertEquals(State.SMALLER, w.state(THREE), when + ", and gone on with");
            assertEquals(0, PcCutscenes.bytes(w.game), when);
        }
    }

    /** As a session does it, on this thread. */
    private static void send(CutsceneHandheld w, Original file) throws Exception {
        PcCutscenes session = new PcCutscenes(w, () -> {});
        session.settle();
        PcClient.Sent sent = sent(file);
        sent.cutscenes.keySet().removeIf(name -> !session.needs().contains(" " + name + " "));
        if (!sent.cutscenes.isEmpty()) {
            session.offer(ByteBuffer.wrap(PcClient.offerOf("found", sent)));
            int index = 0;
            for (byte[] content : sent.cutscenes.values()) {
                PcCutscenes.One one = session.begin(index++, PcClient.sha(content));
                if (!one.whole()) {
                    try (PcInbox.Arriving arriving = one.arriving()) {
                        arriving.write(Arrays.copyOfRange(content, (int) one.have, content.length));
                        assertTrue(arriving.finish());
                    }
                }
                assertEquals(null, one.take());
            }
        }
        session.over();
    }

    // ---- beside a game

    @Test
    void whileTheGameRunsNothingIsWrittenAndItGoesOnAfterwards() throws Exception {
        PcReceiver.beatMs = 20;
        byte[] content = sent(SHORT).cutscenes.values().iterator().next();
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(sent(SHORT));
            pc.file(0, PcClient.sha(content));
            pc.send(5, Arrays.copyOf(content, 300));
            until(() -> world.done == 300);
            world.plays = true;
            TreeMap<String, Long> before = files();
            pc.send(5, Arrays.copyOfRange(content, 300, content.length)); // (in the connection already)
            String waits = "";
            for (int i = 0; i < 200 && !waits.contains("the game is running"); i++) waits = pc.waits();
            assertEquals("the game is running. It goes on by itself after it", waits);
            int paused = world.paused;
            until(() -> world.paused > paused + 20);
            assertEquals(before, files());
            assertEquals(State.ORIGINAL, world.state(SHORT));
            world.plays = false;
            assertEquals("", pc.verdict());
        }
        assertEquals(State.SMALLER, world.state(SHORT));
    }

    /** One that begins between a cutscene's last byte and its place, and between that and its original. */
    @Test
    void aGameThatStartsAtTheLastMomentKeepsTheOriginalUntilItEnds() throws Exception {
        List<String> seen = Collections.synchronizedList(new ArrayList<>());
        for (int[] at : new int[][] {{1}, {2}}) {
            CutsceneHandheld w = world("late" + at[0], SHORT);
            int[] asked = {0};
            PcCutscenes.Turn turn = () -> {
                asked[0]++;
                if (asked[0] == at[0]) {
                    w.plays = true; // (after it was looked whether one runs)
                } else if (w.plays) {
                    seen.add(w.state(SHORT) + " " + w.has(SmallerCutscenes.of(SHORT).get(0)));
                    w.plays = false;
                }
            };
            PcCutscenes session = new PcCutscenes(w, turn);
            byte[] content = sent(SHORT).cutscenes.values().iterator().next();
            session.offer(ByteBuffer.wrap(PcClient.offerOf("found", sent(SHORT))));
            PcCutscenes.One one = session.begin(0, PcClient.sha(content));
            try (PcInbox.Arriving arriving = one.arriving()) {
                arriving.write(content);
                arriving.finish();
            }
            one.take();
            assertEquals(State.SMALLER, w.state(SHORT));
        }
        assertEquals(List.of("ORIGINAL false", "ORIGINAL true"), seen);
    }

    @Test
    void anOriginalThatWasLeftGoesWhenTheAppComesForward() throws Exception {
        CutsceneHandheld w = world("left", SHORT);
        PcCutscenes session = new PcCutscenes(w, () -> {
            if (w.has(SmallerCutscenes.of(SHORT).get(0))) throw new ModImport.Stopped(); // (the App is ended)
        });
        byte[] content = sent(SHORT).cutscenes.values().iterator().next();
        session.offer(ByteBuffer.wrap(PcClient.offerOf("found", sent(SHORT))));
        PcCutscenes.One one = session.begin(0, PcClient.sha(content));
        try (PcInbox.Arriving arriving = one.arriving()) {
            arriving.write(content);
            arriving.finish();
        }
        assertThrows(ModImport.Stopped.class, one::take);
        assertEquals(State.ORIGINAL, w.state(SHORT));

        w.plays = true;
        assertEquals(0, PcCutscenes.giveBack(w));
        w.plays = false;
        w.wants(CutsceneChoice.original(Language.ENGLISH)); // (the Player wants the originals again)
        assertEquals(0, PcCutscenes.giveBack(w));
        assertEquals(State.ORIGINAL, w.state(SHORT));
        w.wants(FROM_PC);
        assertEquals(1, PcCutscenes.giveBack(w));
        assertEquals(State.SMALLER, w.state(SHORT));
        assertEquals(0, PcCutscenes.giveBack(w));
    }

    /** Smaller with one quality is chosen here, and the other was picked on the PC: what comes is there to stay. */
    @Test
    void oneInTheQualityThatWasPickedOnThePcIsNotMadeAnew() throws Exception {
        for (SmallerLevel here : SmallerLevel.values()) {
            CutsceneHandheld w = world("picked " + here.word(), SHORT);
            w.wants(CutsceneChoice.NONE.made(Language.ENGLISH, here));
            PcCutscenes session = new PcCutscenes(w, () -> {});
            byte[] content = sent(SHORT).cutscenes.values().iterator().next();
            session.offer(ByteBuffer.wrap(PcClient.offerOf("good", sent(SHORT))));
            PcCutscenes.One one = session.begin(0, PcClient.sha(content));
            try (PcInbox.Arriving arriving = one.arriving()) {
                arriving.write(content);
                arriving.finish();
            }
            assertNull(one.take());
            assertEquals(State.SMALLER, w.state(SHORT));
            assertTrue(Cutscenes.look(w.game).smaller().has(SmallerCutscenes.of(SHORT).get(0), here), here + ": it would be made anew");
        }
    }

    /** The other quality was chosen on the handheld, and its original has just come from Steam for that: a transfer that begins now doesn't take it away. */
    @Test
    void anOriginalThatIsToBeMadeInTheOtherQualityStays() throws Exception {
        CutsceneHandheld w = world("quality", SHORT);
        Cutscene cutscene = SmallerCutscenes.of(SHORT).get(0);
        Path made = Files.write(cutscene.made(w.game, SmallerLevel.GOOD), MadeUpMp4.of(cutscene.scene()));
        SmallerCutscenes.put(w.game, cutscene, made, SmallerCutscenes.check(cutscene, made, "good", n -> {}));
        w.wants(CutsceneChoice.NONE.made(Language.ENGLISH, SmallerLevel.SMALLEST));
        new PcCutscenes(w, () -> {}).settle();
        assertEquals(State.ORIGINAL, w.state(SHORT));
        w.wants(CutsceneChoice.NONE.made(Language.ENGLISH, SmallerLevel.GOOD));
        new PcCutscenes(w, () -> {}).settle();
        assertEquals(State.SMALLER, w.state(SHORT));
    }

    /** The App was ended between its last byte and its place, and the PC doesn't send that one again. */
    @Test
    void oneThatCameWholeIsTakenByTheNextTransferWhateverItSends() throws Exception {
        CutsceneHandheld w = world("whole", SHORT);
        PcCutscenes first = new PcCutscenes(w, () -> {
            throw new ModImport.Stopped();
        });
        byte[] content = sent(SHORT).cutscenes.values().iterator().next();
        first.offer(ByteBuffer.wrap(PcClient.offerOf("found", sent(SHORT))));
        PcCutscenes.One one = first.begin(0, PcClient.sha(content));
        try (PcInbox.Arriving arriving = one.arriving()) {
            arriving.write(content);
            arriving.finish();
        }
        assertThrows(ModImport.Stopped.class, one::take);
        assertFalse(w.has(SmallerCutscenes.of(SHORT).get(0)));

        PcCutscenes next = new PcCutscenes(w, () -> {});
        next.settle();
        assertFalse(next.needs().contains("z020_us"));
        next.over();
        assertEquals(State.SMALLER, w.state(SHORT));
    }

    /** Smaller straight from Steam was begun, and then the Player had their PC send them. */
    @Test
    void aPartOfADownloadGoesWithTheLastOfItsFile() throws Exception {
        CutsceneHandheld w = world("part");
        Path part = Files.write(DepotPlan.part(THREE.in(w.game)), new byte[5000]);
        w.wants(FROM_PC);
        PcCutscenes session = new PcCutscenes(w, () -> {});
        session.offer(ByteBuffer.wrap(PcClient.offerOf("found", sent(THREE))));
        int index = 0;
        for (byte[] content : sent(THREE).cutscenes.values()) {
            assertTrue(Files.exists(part));
            PcCutscenes.One one = session.begin(index++, PcClient.sha(content));
            try (PcInbox.Arriving arriving = one.arriving()) {
                arriving.write(content);
                arriving.finish();
            }
            one.take();
        }
        assertFalse(Files.exists(part));
        assertEquals(State.SMALLER, w.state(THREE));
        assertFalse(session.wrong());
    }

    // ---- room

    @Test
    void theRoomIsLookedAtBeforeAnythingComesAndBeforeEach() throws Exception {
        PcClient.Sent three = sent(THREE), one = sent(SHORT);
        long size = three.cutscenes.values().stream().mapToLong(c -> c.length).sum(), shortSize = one.cutscenes.values().iterator().next().length;
        TreeMap<String, Long> before = files();
        world.free = size + StorageChoice.MARGIN_BYTES - 1;
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(three);
            assertTrue(assertThrows(PcClient.Said.class, pc::verdict).getMessage().startsWith("Not enough room"));
        }
        assertEquals(before, files());
        // (with its original gone there is room for the next one)
        world.free = size + StorageChoice.MARGIN_BYTES;
        assertTrue(shortSize > 0);
        try (PcClient pc = client()) {
            pc.needs();
            pc.offerCutscenes(three, one);
            assertEquals("", pc.cutscene(0, new ArrayList<>(three.cutscenes.values()).get(0)));
            world.free = 1000; // (somebody else takes it)
            assertTrue(assertThrows(PcClient.Said.class, () -> pc.cutscene(1, new ArrayList<>(three.cutscenes.values()).get(1))).getMessage().contains("What arrived is kept"));
        }
        assertTrue(world.has(SmallerCutscenes.of(THREE).get(0)));
        assertEquals(State.ORIGINAL, world.state(THREE));
    }
}
