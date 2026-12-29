// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: what a PC sends, over real sockets on this computer's loopback, with made-up Mods (PcClient, MadeUpModels, MadeUpHd).
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.OptionsTableTest.FakeConfig;
import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PcReceiverTest {
    @TempDir Path dir;

    private final ModsTest.FakeStore store = new ModsTest.FakeStore();
    private final FakeConfig config = new FakeConfig("A=1\n");
    private final Host host = new Host();
    private PcReceiver receiver;

    private final class Host implements PcReceiver.Host, ModImport.Device {
        volatile String busy, refuses;
        volatile long free = 1L << 40;
        volatile boolean stopped, moves = true;
        volatile Path game;
        volatile int lowFor;
        final List<String> begun = Collections.synchronizedList(new ArrayList<>());
        final List<String> ended = Collections.synchronizedList(new ArrayList<>());
        final List<Boolean> wrong = Collections.synchronizedList(new ArrayList<>());
        volatile long done, total;
        volatile Runnable onReceiving = () -> {};

        @Override
        public ModImport.Device device() {
            return this;
        }

        @Override
        public ModFolders folders() {
            return PcReceiverTest.this.folders();
        }

        @Override
        public String begin(List<String> mods) {
            if (refuses == null) begun.add(String.join(",", mods));
            return refuses;
        }

        @Override
        public PcCutscenes.Device cutscenes() {
            throw new AssertionError("no cutscenes here");
        }

        @Override
        public String beginCutscenes() {
            throw new AssertionError("no cutscenes here");
        }

        @Override
        public void receiving(String mod, long done, long total) {
            this.done = done;
            this.total = total;
            onReceiving.run();
        }

        @Override
        public String added(ModImport.Found found) throws IOException {
            String more = mods().added(found, true);
            mods().writeLines(config);
            return more;
        }

        @Override
        public void ended(String said, boolean isWrong) {
            wrong.add(isWrong);
            ended.add(said);
        }

        @Override
        public String busy() {
            return busy;
        }

        @Override
        public long freeBytes(Path folder) {
            return card != null && !folder.startsWith(card) ? ownFree : free;
        }

        @Override
        public boolean stopped() {
            return stopped;
        }

        @Override
        public boolean batteryLow() {
            return lowFor > 0;
        }

        @Override
        public void pause() {
            lowFor--;
        }

        @Override
        public Path game() {
            return game;
        }

        @Override
        public boolean moves() {
            return moves;
        }

        @Override
        public boolean oneStorage(Path from, Path to) {
            return card == null || from.startsWith(card) == to.startsWith(card);
        }
    }

    @BeforeEach
    void listen() throws IOException {
        receiver = PcReceiver.open(host, InetAddress.getLoopbackAddress(), 0);
    }

    @AfterEach
    void over() {
        receiver.close();
        PcReceiver.handshakeMs = 15_000;
        PcReceiver.silentMs = 30_000;
    }

    private Path card; // (null: the game's storage alone)
    private long ownFree; // (of the game's storage, where there is a card)

    private ModFolders folders() {
        return new ModFolders(card == null ? Collections.singletonList(dir.resolve("mods")) : Arrays.asList(dir.resolve("mods"), card));
    }

    private Mods mods() {
        return Mods.of(config, folders(), store, change -> "");
    }

    private ModelsMod models(CharacterModels.Kind kind) {
        return new ModelsMod(kind, folders(), store);
    }

    private PcClient.Mod hdModels(String from) throws IOException {
        Path folder = new MadeUpModels.Folder(from).marker("hope.txt", "Ultimate").models("c204", "c004").write(dir.resolve("pc-" + from));
        return PcClient.Mod.of(2, folder);
    }

    private PcClient client() throws Exception {
        return new PcClient(receiver.port()).connect(receiver.code());
    }

    private static void until(BooleanSupplier what) throws InterruptedException {
        long end = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(20);
        while (!what.getAsBoolean()) {
            assertTrue(System.currentTimeMillis() < end, "it didn't come to that");
            Thread.sleep(10);
        }
    }

    /** Every file below the Mods' place and what is in it, to see that nothing was written or changed. */
    private List<String> everything() throws IOException {
        if (!Files.exists(dir.resolve("mods"))) return Collections.emptyList();
        try (Stream<Path> walk = Files.walk(dir.resolve("mods"))) {
            List<String> all = new ArrayList<>();
            for (Path path : (Iterable<Path>) walk.sorted()::iterator) {
                all.add(dir.relativize(path).toString().replace('\\', '/') + (Files.isRegularFile(path) ? " " + Files.size(path) : "/"));
            }
            return all;
        }
    }

    private static String contents(Path folder) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            StringBuilder all = new StringBuilder();
            for (Path file : (Iterable<Path>) walk.filter(Files::isRegularFile).sorted()::iterator) {
                all.append(file).append(Arrays.hashCode(Files.readAllBytes(file))).append(Files.getLastModifiedTime(file)).append('\n');
            }
            return all.toString();
        }
    }

    // ------------------------------------------------------------------------------------------------ what arrives

    @Test
    void whatIsSentEndsAsIfItsFolderHadBeenPicked() throws Exception {
        PcClient.Mod sent = hdModels("pc");
        List<String> words;
        try (PcClient pc = client()) {
            words = pc.transfer(sent);
        }
        until(() -> !host.ended.isEmpty());

        assertEquals("HD Models+ is added and on. For Hope.", words.get(0));
        assertEquals(Arrays.asList("HD Models+"), host.begun);
        assertEquals(words.get(0), host.ended.get(0));
        assertFalse(host.wrong.get(0));
        assertEquals("Hope", models(CharacterModels.Kind.HD_MODELS).characters());
        assertTrue(models(CharacterModels.Kind.HD_MODELS).on());
        assertArrayEquals(sent.files.get("chr/pc/c204/bin/c204.win32.trb"),
                Files.readAllBytes(dir.resolve("mods/hd_models/chr/pc/c204/bin/c204.win32.trb")));
        assertEquals(0, PcInbox.bytes(folders()), "what arrived is cleared away");
        assertEquals(host.total, host.done);
    }

    @Test
    void hdTexturesWithNoRoomOnTheGamesStorageAreReceivedOnTheCardAndMovedInThere() throws Exception {
        host.game = MadeUpHd.game(dir.resolve("game"));
        card = dir.resolve("sdcard/Mods");
        ownFree = ModImport.MARGIN_BYTES + 100;
        PcClient.Mod textures = new PcClient.Mod(1);
        MadeUpHd.folder(500).forEach(textures::add);
        List<String> words;
        try (PcClient pc = client()) {
            words = pc.transfer(textures);
        }
        until(() -> !host.ended.isEmpty());

        assertTrue(words.get(0).startsWith("HD Textures is added and on."), words.get(0));
        assertTrue(Files.isRegularFile(card.resolve("hd/sys/white_imgu.win32.bin")));
        assertFalse(Files.exists(dir.resolve("mods/received/textures")));
        assertFalse(Files.exists(card.resolve("received/textures")));
        assertTrue(config.text.contains("XRC_HD_DIR=" + card.resolve("hd")), config.text);

        // HD Fonts and GUI on the game's storage pin them there, where they have no room
        card = dir.resolve("sdcard2/Mods");
        Files.createDirectories(dir.resolve("mods/hd/hd_textures"));
        Files.write(dir.resolve("mods/hd/hd_textures/.whiterecomp"), "bytes=1\n".getBytes(StandardCharsets.UTF_8));
        host.ended.clear();
        try (PcClient pc = client()) {
            assertThrows(Exception.class, () -> pc.transfer(textures));
        }
        assertFalse(Files.exists(card.resolve("received")));
    }

    @Test
    void severalModsGoInOneConnectionAndTheLargeOneIsMovedNotCopied() throws Exception {
        host.game = MadeUpHd.game(dir.resolve("card"));
        PcClient.Mod textures = new PcClient.Mod(1);
        MadeUpHd.folder(500).forEach(textures::add);
        textures.add("hd_textures/hash_database.txt", "0123456789abcdef one\n".getBytes(StandardCharsets.UTF_8));
        textures.add("hd_textures/gui_scene00000/one.dds", new byte[200]);
        textures.add("whiterecomp_hd_gui.txt", "comment\n".getBytes(StandardCharsets.UTF_8));
        Path sculpt = new MadeUpModels.Folder("s").marker("c205.txt", "5555555").models("c205", "c005").write(dir.resolve("pc-s"));

        String game = contents(host.game);
        List<String> words;
        try (PcClient pc = client()) {
            words = pc.transfer(textures, PcClient.Mod.of(3, sculpt));
        }
        assertEquals(game, contents(host.game), "the game's files are only read");
        until(() -> !host.ended.isEmpty());

        assertTrue(words.get(0).startsWith("HD Textures is added and on."), words.get(0));
        assertEquals("Body Sculpting is added and on. For Vanille.", words.get(1));
        assertTrue(Files.isRegularFile(dir.resolve("mods/hd/sys/white_imgu.win32.bin")));
        assertTrue(Files.isRegularFile(dir.resolve("mods/hd/hd_textures/gui_scene00000/one.dds")));
        assertTrue(config.text.contains("XRC_HD_DIR="), config.text);
        assertFalse(Files.exists(dir.resolve("mods/received")), "moved in, and nothing left");
    }

    // ------------------------------------------------------------------------------------------------ without the code

    @Test
    void aWrongCodeTakesAndTellsNothing() throws Exception {
        hdModels("x");
        try (PcClient pc = new PcClient(receiver.port())) {
            String wrong = receiver.code().startsWith("0") ? "1111111111" : "0000000000";
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.connect(wrong));
            assertEquals("wrong code", said.getMessage());
        }
        assertTrue(receiver.listening());
        assertEquals(Collections.emptyList(), host.begun);
        assertEquals(Collections.emptyList(), everything());
    }

    @Test
    void afterFiveWrongCodesItListensNoLonger() throws Exception {
        String wrong = receiver.code().startsWith("0") ? "1111111111" : "0000000000";
        for (int i = 1; i <= 5; i++) {
            try (PcClient pc = new PcClient(receiver.port())) {
                PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.connect(wrong));
                assertEquals(i == 5 ? "too many" : "wrong code", said.getMessage());
            }
        }
        until(() -> !receiver.listening());
        assertTrue(receiver.locked());
        assertThrows(IOException.class, () -> {
            try (PcClient pc = new PcClient(receiver.port())) {
                pc.connect(receiver.code());
            }
        });
    }

    @Test
    void aFrameWithoutTheHandshakeIsNothing() throws Exception {
        try (PcClient pc = new PcClient(receiver.port())) {
            pc.raw("WRPC".getBytes(StandardCharsets.US_ASCII));
            pc.raw(new byte[] {1, 1});
            pc.raw(new byte[32]);
            pc.raw(new byte[32]); // (no proof of the code)
            pc.raw(new byte[2000]);
        }
        Thread.sleep(300);
        assertEquals(Collections.emptyList(), host.begun);
        assertEquals(Collections.emptyList(), everything());
    }

    @Test
    void theCodeNeverGoesOverTheWire() throws Exception {
        PcClient.Mod sent = hdModels("w");
        try (PcClient pc = client()) {
            pc.transfer(sent);
            String wire = new String(pc.wire.toByteArray(), StandardCharsets.ISO_8859_1);
            assertFalse(wire.contains(receiver.code()));
            assertFalse(wire.contains(receiver.code().replace("-", "")));
        }
    }

    @Test
    void aCodeIsNewEachTimeAndReadAsTyped() throws Exception {
        try (PcReceiver other = PcReceiver.open(host, InetAddress.getLoopbackAddress(), 0)) {
            assertFalse(other.code().equals(receiver.code()));
            assertEquals("ABCDE011FG".replace("-", ""), PcWire.normal("abcde-oil fg"));
        }
        assertTrue(receiver.code().matches("[0-9A-HJKMNP-TV-Z]{5}-[0-9A-HJKMNP-TV-Z]{5}"), receiver.code());
    }

    @Test
    void anotherVersionOrKindIsRefusedInWords() throws Exception {
        try (PcClient pc = new PcClient(receiver.port())) {
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.connect(receiver.code(), 2, 1));
            assertEquals("another version", said.getMessage());
        }
        try (PcClient pc = new PcClient(receiver.port())) {
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.connect(receiver.code(), 1, 3));
            assertEquals("another kind", said.getMessage());
        }
    }

    // ------------------------------------------------------------------------------------------------ changed on the way

    @Test
    void aByteChangedOnTheWayEndsItAndNothingOfItIsTaken() throws Exception {
        PcClient.Mod sent = hdModels("m");
        try (PcClient pc = client()) {
            pc.offerAndPlan(sent);
            pc.send(4, java.nio.ByteBuffer.allocate(13).put((byte) 2).putInt(0).putLong(0).array());
            byte[] frame = pc.frame(5, sent.files.get(sent.files.keySet().iterator().next()));
            frame[10] ^= 1;
            pc.raw(frame);
            assertThrows(IOException.class, pc::read);
        }
        until(() -> !host.ended.isEmpty());
        assertTrue(host.wrong.get(0));
        assertEquals(null, models(CharacterModels.Kind.HD_MODELS).installed() ? "installed" : null);
    }

    @Test
    void aFrameSentTwiceIsNotTakenTwice() throws Exception {
        PcClient.Mod sent = hdModels("r");
        try (PcClient pc = client()) {
            byte[] offer = pc.frame(1, PcClient.offer(sent));
            pc.raw(offer);
            pc.read();
            pc.raw(offer);
            assertThrows(IOException.class, pc::read);
        }
    }

    // ------------------------------------------------------------------------------------------------ what it takes

    @Test
    void aPathThatLeadsElsewhereIsNotTaken() throws Exception {
        for (String name : new String[] {"../../outside.txt", "chr/pc/../../../x.txt", "/etc/hosts", "C:\\x", "chr/pc/c204/bin/c204.win32.trb/..",
                "hope.txt\u0000", "c204.win32.trb", "chr\\pc\\c204\\bin\\c204.win32.trb"}) {
            PcClient.Mod mod = new PcClient.Mod(2).add(name, new byte[4]);
            try (PcClient pc = client()) {
                PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(mod), name);
                assertTrue(said.getMessage().contains("not part of HD Models+"), said.getMessage());
            }
        }
        for (String name : new String[] {"hd_textures/../../evil.dds", "hd_textures/.hidden.dds", "hd_textures/a./b.dds", "hd_textures/con :.dds",
                "sys/white_imgu.win32.bin.exe", "discarded.txt", "sys/../whiterecomp_hd.txt"}) {
            host.game = dir;
            try (PcClient pc = client()) {
                assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(new PcClient.Mod(1).add(name, new byte[4])), name);
            }
        }
        assertEquals(Collections.emptyList(), everything());
        assertFalse(Files.exists(dir.resolve("outside.txt")));
        assertEquals(Collections.emptyList(), host.begun);
    }

    @Test
    void twoNamesThatOnlyDifferInCaseAreNotTaken() throws Exception {
        PcClient.Mod mod = new PcClient.Mod(2).add("hope.txt", new byte[4]).add("Hope.txt", new byte[4]);
        try (PcClient pc = client()) {
            assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(mod));
        }
    }

    @Test
    void noMoreThanWasAnnouncedIsWritten() throws Exception {
        PcClient.Mod sent = hdModels("big");
        String first = sent.files.keySet().iterator().next();
        try (PcClient pc = client()) {
            pc.offerAndPlan(sent);
            pc.send(4, java.nio.ByteBuffer.allocate(13).put((byte) 2).putInt(0).putLong(0).array());
            pc.send(5, new byte[sent.files.get(first).length + 1]);
            assertThrows(IOException.class, pc::read);
        }
        until(() -> !host.ended.isEmpty());
        assertEquals(0, PcInbox.bytes(folders()));
    }

    @Test
    void announcedSizesAreLimited() throws Exception {
        PcClient.Mod mod = new PcClient.Mod(2).add("hope.txt", new byte[1]);
        mod.size.put("hope.txt", 1L << 50);
        try (PcClient pc = client()) {
            assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(mod));
        }
        try (PcClient pc = client()) {
            pc.raw(new byte[] {0x7f, 0x7f, 0x7f, 0x7f, 1}); // (a frame of 2 GB)
            assertThrows(IOException.class, pc::read);
        }
        assertEquals(Collections.emptyList(), everything());
    }

    @Test
    void aWrongSumIsNotKeptAndTheFileMayComeAgain() throws Exception {
        PcClient.Mod sent = hdModels("sum");
        String first = sent.files.keySet().iterator().next();
        sent.sum.put(first, new byte[32]);
        try (PcClient pc = client()) {
            pc.offerAndPlan(sent);
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.sendFile(2, 0, 0, sent.files.get(first)));
            assertEquals("the sum didn't fit", said.getMessage());
            pc.send(7, new byte[] {2});
            assertThrows(IOException.class, pc::read, "a Mod with a file missing isn't added");
        }
        until(() -> !host.ended.isEmpty());
        assertFalse(models(CharacterModels.Kind.HD_MODELS).installed());
        assertFalse(Files.exists(dir.resolve("mods/received/hd_models/files/" + first)));
    }

    // ------------------------------------------------------------------------------------------------ broken off

    @Test
    void aTransferThatBrokeOffGoesOnWhereItWasAfterEitherSideWasClosed() throws Exception {
        PcClient.Mod sent = hdModels("cut");
        long total = sent.files.values().stream().mapToLong(c -> c.length).sum();
        long[] cuts = {1, 100, 150, 200, 210, 399, total - 1};
        long cutBefore = 0;
        for (long cut : cuts) {
            try (PcClient pc = client()) {
                pc.piece = 7;
                long have = 0;
                long[] plan = pc.offerAndPlan(sent);
                for (long one : plan) have += one;
                assertEquals(cutBefore, have, "what came before is still there at " + cut);
                pc.cutAfter = cut - have;
                pc.transferRest(sent, plan);
                assertTrue(false, "cut at " + cut);
            } catch (PcClient.Cut e) {
                cutBefore = cut;
            }
            int ended = host.ended.size();
            until(() -> host.ended.size() > ended - 1 && !receiver.transferring());
            assertFalse(models(CharacterModels.Kind.HD_MODELS).installed(), "never in use when cut at " + cut);
            // (the App was closed and opened again: a new code, the same storage)
            receiver.close();
            listen();
        }
        try (PcClient pc = client()) {
            pc.transfer(sent);
        }
        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void aRecordCutOffIsNotTrustedAndTheFileComesAgain() throws Exception {
        PcClient.Mod sent = hdModels("rec");
        host.refuses = null;
        try (PcClient pc = client()) {
            long[] plan = pc.offerAndPlan(sent);
            int i = 0;
            for (byte[] content : sent.files.values()) pc.sendFile(2, i, plan[i++], content);
        }
        until(() -> !receiver.transferring() && !host.ended.isEmpty());
        // (the App was killed while it wrote the record of the last file)
        Path record = dir.resolve("mods/received/hd_models/have.txt");
        byte[] whole = Files.readAllBytes(record);
        Files.write(record, Arrays.copyOf(whole, whole.length - 3));
        try (PcClient pc = client()) {
            long[] plan = pc.offerAndPlan(sent);
            int last = plan.length - 1, missing = 0;
            for (int i = 0; i <= last; i++) if (plan[i] == 0) missing++;
            assertEquals(1, missing);
            pc.socket.close();
        }
        try (PcClient pc = client()) {
            pc.transfer(sent);
        }
        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void anAddingThatIsCutOffIsNeverInUseAndNeedsNothingSentAgain() throws Exception {
        PcClient.Mod sent = hdModels("imp");
        // (cancelled between the last file and the Mod's place: the copy is begun and not finished)
        host.onReceiving = () -> {
            if (host.done == host.total) host.stopped = true;
        };
        try (PcClient pc = client()) {
            pc.transfer(sent);
        } catch (IOException e) {
            // (cancelled)
        }
        until(() -> !host.ended.isEmpty());
        assertFalse(models(CharacterModels.Kind.HD_MODELS).installed());
        host.stopped = false;
        host.onReceiving = () -> {};
        try (PcClient pc = client()) {
            for (long have : pc.offerAndPlan(sent)) assertTrue(have > 0);
            pc.socket.close();
        }
        try (PcClient pc = client()) {
            pc.transfer(sent);
        }
        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void whatOnlyThePcNowHasIsWhatIsAdded() throws Exception {
        PcClient.Mod first = hdModels("one");
        first.add("lightning.txt", "Ultimate".getBytes(StandardCharsets.UTF_8));
        try (PcClient pc = client()) {
            pc.cutAfter = 420;
            assertThrows(PcClient.Cut.class, () -> pc.transfer(first));
        }
        until(() -> !host.ended.isEmpty());
        try (PcClient pc = client()) {
            pc.transfer(hdModels("one"));
        }
        assertFalse(Files.exists(dir.resolve("mods/hd_models/lightning.txt")));
    }

    @Test
    void theNextModOfAKindKeepsTheOldOneUntilItIsWhole() throws Exception {
        try (PcClient pc = client()) {
            pc.transfer(hdModels("old"));
        }
        PcClient.Mod next = hdModels("new");
        try (PcClient pc = client()) {
            pc.cutAfter = 50;
            assertThrows(PcClient.Cut.class, () -> pc.transfer(next));
        }
        until(() -> host.ended.size() == 2);
        assertEquals("picture of old c204", new String(Files.readAllBytes(dir.resolve("mods/hd_models/chr/pc/c204/bin/c204.win32.imgb"))));
    }

    // ------------------------------------------------------------------------------------------------ beside other work, room

    @Test
    void besideOtherWorkNothingIsReceived() throws Exception {
        host.busy = "The game is running. Quit it first, then add or remove mods.";
        try (PcClient pc = client()) {
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(hdModels("b")));
            assertEquals(host.busy, said.getMessage());
        }
        assertEquals(Collections.emptyList(), everything());
        host.busy = null;
        host.refuses = "A Build is running. Add or remove mods after it.";
        try (PcClient pc = client()) {
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(hdModels("b2")));
            assertEquals(host.refuses, said.getMessage());
        }
        assertEquals(Collections.emptyList(), host.begun);
    }

    @Test
    void theRoomIsCheckedBeforeAnythingComes() throws Exception {
        PcClient.Mod sent = hdModels("room");
        long total = sent.files.values().stream().mapToLong(c -> c.length).sum();
        host.free = total * 2 + ModImport.MARGIN_BYTES - 1; // (the models lie there twice for a while)
        try (PcClient pc = client()) {
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.offerAndPlan(sent));
            assertTrue(said.getMessage().startsWith("Not enough room"), said.getMessage());
        }
        assertEquals(Collections.emptyList(), host.begun);
        host.free = total * 2 + ModImport.MARGIN_BYTES;
        try (PcClient pc = client()) {
            pc.transfer(sent);
        }
    }

    @Test
    void cancelledOnTheHandheldBothSidesAreToldAndWhatCameIsKept() throws Exception {
        PcClient.Mod sent = hdModels("c");
        host.onReceiving = () -> {
            if (host.done > 0) host.stopped = true;
        };
        try (PcClient pc = client()) {
            pc.piece = 7;
            PcClient.Said said = assertThrows(PcClient.Said.class, () -> pc.transfer(sent));
            assertTrue(said.getMessage().startsWith("Cancelled on the handheld"), said.getMessage());
        } catch (IOException e) {
            // (the connection closed under the client's write: the words are on the handheld)
        }
        until(() -> !host.ended.isEmpty());
        assertTrue(host.ended.get(0).startsWith("Cancelled"), host.ended.get(0));
        assertTrue(PcInbox.bytes(folders()) > 0);
        assertFalse(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void aLowBatteryPausesAndGoesOn() throws Exception {
        host.lowFor = 3;
        try (PcClient pc = client()) {
            pc.transfer(hdModels("low"));
        }
        assertEquals(0, host.lowFor);
        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void whatArrivedCanBeThrownAway() throws Exception {
        try (PcClient pc = client()) {
            pc.cutAfter = 30;
            assertThrows(PcClient.Cut.class, () -> pc.transfer(hdModels("t")));
        }
        until(() -> !host.ended.isEmpty());
        assertTrue(PcInbox.bytes(folders()) > 0);
        PcInbox.discard(folders());
        assertEquals(0, PcInbox.bytes(folders()));
    }

    /** Mods come by the same connection as the cutscenes, whose tests have the rest of what the review of ticket 87 found (PcCutscenesTest). */
    @Test
    void aPcThatReadsNothingDoesntOutlastACancel() throws Exception {
        PcReceiver.beatMs = 1;
        PcReceiver.lastWordsMs = 200;
        try (PcClient pc = new PcClient(receiver.port(), 1024).connect(receiver.code())) {
            pc.offerAndPlan(hdModels("deaf"));
            for (int stands = 0; stands < 20; Thread.sleep(20)) {
                boolean writes = Thread.getAllStackTraces().entrySet().stream().anyMatch(t -> t.getKey().getName().equals("pc-beat")
                        && Arrays.stream(t.getValue()).anyMatch(at -> at.getMethodName().equals("implWrite")));
                stands = writes ? stands + 1 : 0;
            }
            receiver.cancel();
            until(() -> !host.ended.isEmpty() && !receiver.transferring());
            assertTrue(host.ended.get(0).startsWith("Cancelled"), host.ended.get(0));
        } finally {
            PcReceiver.beatMs = 5_000;
            PcReceiver.lastWordsMs = 3_000;
        }
    }

    // ------------------------------------------------------------------------------------------------ the security review's five

    @Test
    void silentStrangersDontKeepThePcOut() throws Exception {
        for (int strangers : new int[] {3, 20}) {
            List<Socket> silent = new ArrayList<>();
            try {
                for (int i = 0; i < strangers; i++) silent.add(new Socket(InetAddress.getLoopbackAddress(), receiver.port()));
                long began = System.currentTimeMillis();
                try (PcClient pc = client()) {
                    pc.transfer(hdModels("past" + strangers));
                }
                assertTrue(System.currentTimeMillis() - began < 5_000, "let in past " + strangers);
            } finally {
                for (Socket socket : silent) socket.close();
            }
        }
    }

    @Test
    void wrongCodesAtOnceAreAnsweredFiveTimesAtMost() throws Exception {
        String wrong = receiver.code().startsWith("0") ? "1111111111" : "0000000000";
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try (PcClient late = new PcClient(receiver.port())) {
            List<Future<Boolean>> tries = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                tries.add(pool.submit(() -> {
                    try (PcClient pc = new PcClient(receiver.port())) {
                        pc.connect(wrong);
                        return true;
                    } catch (PcClient.Said answered) {
                        return true;
                    } catch (IOException closedUnanswered) {
                        return false;
                    }
                }));
            }
            int answered = 0;
            for (Future<Boolean> one : tries) if (one.get(30, TimeUnit.SECONDS)) answered++;
            assertEquals(5, answered);
            assertTrue(receiver.locked());
            // (one that was there before the lock gets no answer after it, not even with the right code)
            assertThrows(IOException.class, () -> late.connect(receiver.code()));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void oneProvedConnectionAtATimeAndTheNextWaitsItsTurn() throws Exception {
        PcClient.Mod first = hdModels("first"), second = hdModels("second");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (PcClient one = client()) {
            long[] plan = one.offerAndPlan(first);
            try (PcClient two = client()) { // (it proves itself while the first one runs)
                Future<List<String>> waiting = pool.submit(() -> two.transfer(second));
                Thread.sleep(500);
                assertEquals(1, host.begun.size());
                assertFalse(waiting.isDone());
                one.transferRest(first, plan);
                waiting.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(2, host.ended.size());
    }

    @Test
    void twoFilesOfOneContentGoOnAfterABreak() throws Exception {
        PcClient.Mod sent = hdModels("twin");
        sent.files.put("chr/pc/c004/bin/c004.win32.imgb", sent.files.get("chr/pc/c204/bin/c204.win32.imgb"));
        List<byte[]> contents = new ArrayList<>(sent.files.values());
        int twin = contents.indexOf(sent.files.get("chr/pc/c204/bin/c204.win32.imgb"));
        long before = 0;
        for (int i = 0; i < twin; i++) before += contents.get(i).length;
        try (PcClient pc = client()) {
            pc.piece = 7;
            pc.cutAfter = before + 9;
            assertThrows(PcClient.Cut.class, () -> pc.transfer(sent));
        }
        until(() -> !host.ended.isEmpty() && !receiver.transferring());

        try (PcClient pc = client()) {
            pc.transfer(sent);
        }

        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void aFolderThatChangedOnlyInCaseKeepsWhatIsSaidToBeHere() throws Exception {
        PcInbox inbox = PcInbox.of(folders(), PcMod.HD_TEXTURES);
        byte[] content = {1, 2, 3};
        PcInbox.Offered before = new PcInbox.Offered("hd_textures/Menu/a.dds", 3, PcInbox.hex(PcClient.sha(content)));
        PcInbox.Offered after = new PcInbox.Offered("hd_textures/menu/a.dds", 3, before.sum());
        arrive(inbox, before, content);
        if (inbox.reconcile(Collections.singletonList(after))[0] == 0) arrive(inbox, after, content);

        assertEquals(3, inbox.reconcile(Collections.singletonList(after))[0]);

        assertTrue(Files.isRegularFile(inbox.files().resolve(after.name())), "what is said to be here is here");
    }

    @Test
    void aKillBetweenAFileAndItsRecordLeavesNeitherTrusted() throws Exception {
        PcInbox inbox = PcInbox.of(folders(), PcMod.HD_MODELS);
        byte[] one = {1, 1, 1}, two = {2, 2, 2};
        PcInbox.Offered first = new PcInbox.Offered("hope.txt", 3, PcInbox.hex(PcClient.sha(one)));
        arrive(inbox, first, one);
        int[] steps = {0};
        io.whiterecomp.android.core.files.Folders.before = () -> {
            if (++steps[0] == 2) throw new IllegalStateException("killed"); // (after the move into place, before its record)
        };
        assertThrows(IllegalStateException.class, () -> arrive(inbox, new PcInbox.Offered("hope.txt", 3, PcInbox.hex(PcClient.sha(two))), two));
        io.whiterecomp.android.core.files.Folders.before = () -> {};

        assertEquals(0, inbox.reconcile(Collections.singletonList(first))[0], "the earlier sum doesn't vouch for the later content");
    }

    private static void arrive(PcInbox inbox, PcInbox.Offered file, byte[] content) throws IOException {
        try (PcInbox.Arriving arriving = inbox.arriving(file, 0)) {
            arriving.write(content);
            assertTrue(arriving.finish());
        }
    }

    // ------------------------------------------------------------------------------------------------ listening

    @Test
    void itListensOnlyWhileThePageIsOpenOrATransferRuns() throws Exception {
        receiver.pageLeft();
        assertFalse(receiver.listening());
        assertThrows(IOException.class, () -> new Socket(InetAddress.getLoopbackAddress(), receiver.port()).close());

        listen();
        PcClient.Mod sent = hdModels("page");
        host.onReceiving = () -> receiver.pageLeft(); // (the screen went off while it came)
        try (PcClient pc = client()) {
            pc.transfer(sent);
        }
        until(() -> !receiver.listening());
        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void aSilentPeerIsDroppedAndTheNextIsServed() throws Exception {
        PcReceiver.handshakeMs = 500;
        try (Socket quiet = new Socket(InetAddress.getLoopbackAddress(), receiver.port()); PcClient pc = client()) {
            pc.transfer(hdModels("after"));
        }
        assertTrue(models(CharacterModels.Kind.HD_MODELS).installed());
    }

    @Test
    void aPeerThatDribblesIsDroppedAtTheHandshakesEnd() throws Exception {
        PcReceiver.handshakeMs = 800;
        long began = System.currentTimeMillis();
        try (Socket slow = new Socket(InetAddress.getLoopbackAddress(), receiver.port())) {
            try {
                for (int i = 0; i < 100; i++) {
                    slow.getOutputStream().write("WRPC".charAt(Math.min(i, 3)));
                    Thread.sleep(200);
                }
            } catch (IOException e) {
                // (dropped)
            }
            assertTrue(System.currentTimeMillis() - began < 4_000, "dropped while its hello still came");
        }
    }

    @Test
    void aPeerThatStopsInTheMiddleIsDroppedAfterAWhile() throws Exception {
        PcReceiver.silentMs = 700;
        try (PcClient pc = client()) {
            pc.offerAndPlan(hdModels("stop"));
            until(() -> !host.ended.isEmpty());
        }
        assertTrue(host.ended.get(0).startsWith("The connection to the PC broke off"), host.ended.get(0));
        assertFalse(receiver.transferring());
    }

    @Test
    void onlyHomeNetworksAndThisDeviceAreServed() throws Exception {
        for (String near : new String[] {"127.0.0.1", "192.168.1.20", "10.1.2.3", "172.16.0.9", "169.254.3.4", "fd00::1", "fe80::1"}) {
            assertTrue(PcReceiver.homely(InetAddress.getByName(near)), near);
        }
        for (String far : new String[] {"8.8.8.8", "100.64.1.1", "172.32.0.1", "2001:4860::1"}) {
            assertFalse(PcReceiver.homely(InetAddress.getByName(far)), far);
        }
    }
}
