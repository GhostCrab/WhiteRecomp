// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShaderPreparationTest {
    @TempDir Path folder;

    /** The device, the game's files and the game's library that compiles, all made up. A shader's "code" is its hash. */
    private final class Fake implements ShaderPreparation.Device, ShaderPreparation.Source, ShaderPreparation.Compiler {
        String busy;
        int lowFor; // (looks at the battery that say low)
        long free = Long.MAX_VALUE;
        Path cache; // (where the library was told to have the driver's cache)
        Path disk; // (or the folder of the driver's disk cache; null then)
        boolean writesNothing;
        long cacheSize; // (what it wrote there last)
        String driverVersion = "a";
        long clock;
        boolean stop;
        int stopAfterBatches = -1;
        boolean unreadable;
        final Set<Long> notInTheFiles = new HashSet<>();
        final Set<Long> crashes = new HashSet<>(); // (pixel shaders that end the process)
        final Set<Long> refuses = new HashSet<>();
        final Set<Long> crashingVertex = new HashSet<>(); // (vertex shaders that end the process)
        final Set<Long> skips = new HashSet<>(); // (pixel shaders whose combinations the Runtime passes over without a word)
        final Set<Long> notPinned = new HashSet<>(); // (anything in it: the library finds another release of the game)
        long freeAfter = -1; // (what is left once that many batches are made)
        int freeAfterBatches;
        ShaderPreparation.End vertexEnds = ShaderPreparation.End.CRASHED;
        boolean killedAtStop;
        ShaderPreparation.End crashAs = ShaderPreparation.End.CRASHED;
        int noMemory; // (processes that Android ends before their first batch is done)
        boolean hangs;
        int notInFront;
        boolean hurried;
        int shortAfter; // (the library ends for memory after that many batches of a process, having saved them)
        int saveEvery; // (0: the library saves after each batch and says nothing more)
        int starts;
        int reads;
        final List<Long> compiled = new ArrayList<>(); // (pixel shaders, each time)
        final List<ShaderPreparation.Progress> shown = new ArrayList<>();

        @Override public String busy() { return busy; }
        @Override public boolean batteryLow() { return lowFor-- > 0; }
        @Override public long freeBytes() { return free; }
        @Override public long now() { return clock; }
        @Override public long wallClock() { return 1000 + clock; }
        @Override public void pause(long millis) { clock += millis; }
        @Override public boolean stopped() { return stop; }
        @Override public boolean hurried() { return hurried; }

        @Override
        public boolean read(Set<Long> vertex, Set<Long> pixel, Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) {
            reads++;
            for (long hash : vertex) give(hash, false, sink);
            for (long hash : pixel) give(hash, true, sink);
            return !unreadable;
        }

        private void give(long hash, boolean pixel, Consumer<GameShaders.Shader> sink) {
            if (!notInTheFiles.contains(hash)) sink.accept(new GameShaders.Shader(hash, pixel, ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(hash).array()));
        }

        @Override
        public ShaderPreparation.Session start(ShaderList todo) {
            if (notInFront-- > 0) return null;
            starts++;
            return new Process(todo);
        }

        /** Reads the stream as the hook does. */
        private final class Process implements ShaderPreparation.Session {
            final ShaderList todo;
            final List<Long> batch = new ArrayList<>();
            final Set<Long> vertices = new HashSet<>(); // (those sent to this process)
            boolean alive = true;
            String state = "starting";
            String why = "";
            long batches, saved, made, failed;
            ShaderPreparation.End end;

            Process(ShaderList todo) {
                this.todo = todo;
            }

            @Override
            public void send(byte[] bytes) throws IOException {
                if (!alive) throw new IOException("gone");
                if (bytes.length == 8 && bytes[0] == 'W') {
                    state = notPinned.isEmpty() ? "compiling" : "failed";
                    why = notPinned.isEmpty() ? "" : "not the pinned release of the game";
                    alive = notPinned.isEmpty();
                    return;
                }
                ByteBuffer record = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                int type = record.getInt();
                if (type == 1) vertices.add(record.getLong(8));
                if (type == 2) batch.add(record.getLong(8));
                if (type == 3) batch();
                if (type == 4) {
                    saved = batches;
                    state = "done";
                    alive = false;
                }
            }

            private void batch() {
                if (killedAtStop) {
                    stop = true;
                    die(ShaderPreparation.End.UNKNOWN);
                    return;
                }
                if (noMemory > 0) {
                    noMemory--;
                    die(ShaderPreparation.End.NO_MEMORY);
                    return;
                }
                if (hangs) {
                    hangs = false;
                    return;
                }
                for (long p : batch) {
                    if (crashes.contains(p)) {
                        die(crashAs);
                        return;
                    }
                }
                for (ShaderList.Combination c : todo.combinations()) {
                    if (batch.contains(c.pixel()) && crashingVertex.contains(c.vertex())) {
                        die(vertexEnds);
                        return;
                    }
                }
                for (ShaderList.Combination c : todo.combinations()) {
                    if (!batch.contains(c.pixel())) continue;
                    assertTrue(vertices.contains(c.vertex()), "a batch without its vertex shader");
                    if (skips.contains(c.pixel())) continue;
                    compiled.add(c.pixel());
                    if (refuses.contains(c.pixel())) failed++;
                    else made++;
                }
                batch.clear();
                batches++;
                if (saveEvery > 0 && batches % saveEvery == 0) saved = batches;
                if (shortAfter > 0 && batches == shortAfter) {
                    saved = batches;
                    state = "memory";
                    alive = false;
                }
                cacheSize = 1000 + 100 * compiled.size();
                if (writesNothing) cacheSize = 0;
                else if (disk == null) writeCache(cache, driverVersion, cacheSize);
                else writeCache(disk.resolve("batch-" + batches + "-" + compiled.size()), driverVersion, 100);
                if (stopAfterBatches == batches) stop = true;
                if (freeAfter >= 0 && batches == freeAfterBatches) free = freeAfter;
            }

            private void die(ShaderPreparation.End how) {
                alive = false;
                end = how;
            }

            @Override public PrepareStatus status() {
                return new PrepareStatus(state, why, 0, 0, batches, saveEvery == 0 ? batches : saved, made, failed);
            }
            @Override public boolean alive() { return alive; }
            @Override public ShaderPreparation.End end() { return end == null ? ShaderPreparation.End.UNKNOWN : end; }
            @Override public void kill() { alive = false; }
        }
    }

    /** A driver's cache as the Runtime's file is: the header Vulkan gives it, with the driver's version in its identifier. */
    static void writeCache(Path file, String driverVersion, long size) {
        ByteBuffer bytes = ByteBuffer.allocate((int) Math.max(32, size)).order(ByteOrder.LITTLE_ENDIAN).putInt(32).putInt(1);
        bytes.put(16, (byte) driverVersion.charAt(0));
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, bytes.array());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private final Fake fake = new Fake();
    private String driver = ShaderPack.SYSTEM;
    private ShaderPack.Version version = new ShaderPack.Version("system-a", "Android a");
    private String antiAliasing = "off";

    private ShaderPack pack() {
        return ShaderPack.open(folder, driver, version);
    }

    /** A combination for each pixel shader 1 to n, with one vertex shader. */
    private static List<ShaderList.Combination> needed(int n) {
        long[][] all = new long[n][];
        for (int i = 0; i < n; i++) all[i] = new long[] {999_999, i + 1, 1};
        return ShaderList.read(MadeUpShaderList.combining(all)).orElseThrow().combinations();
    }

    private ShaderPreparation.Result run(List<ShaderList.Combination> needed) throws Exception {
        ShaderPack pack = pack();
        Map<String, String> lines = pack.preparing();
        fake.cache = Path.of(lines.get("cache"));
        fake.disk = lines.containsKey("disk") ? Path.of(lines.get("disk")) : null;
        return new ShaderPreparation(fake, fake, fake, pack, () -> needed, antiAliasing, fake.shown::add).run();
    }

    private ShaderPack.Standing standing(List<ShaderList.Combination> needed) {
        return pack().standing(needed);
    }

    @Test
    void makesAllThatIsMissingAndThenOnlyWhatIsNew() throws Exception {
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(400, standing(needed(400)).ready());
        assertEquals(1, fake.starts);

        fake.compiled.clear();
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(401)).kind());
        assertEquals(List.of(401L), fake.compiled);

        fake.starts = 0;
        fake.reads = 0;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(401)).kind());
        assertEquals(0, fake.starts + fake.reads);
    }

    @Test
    void stoppedInTheMiddleTheNextTimeGoesOnFromTheLastBatch() throws Exception {
        fake.stopAfterBatches = 1;
        assertEquals(ShaderPreparation.Kind.STOPPED, run(needed(400)).kind());
        assertEquals(ShaderPreparation.BATCH, standing(needed(400)).ready());

        fake.stop = false;
        fake.stopAfterBatches = -1;
        fake.compiled.clear();
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(400 - ShaderPreparation.BATCH, fake.compiled.size());
    }

    @Test
    void aNoteCutShortInTheWritingLosesThatRecordAlone() throws Exception {
        run(needed(10));
        Path note = pack().cacheFile().resolveSibling("made.bin");
        byte[] whole = Files.readAllBytes(note);
        Files.write(note, java.util.Arrays.copyOf(whole, whole.length - 100));
        assertEquals(9, standing(needed(10)).ready());

        fake.compiled.clear();
        run(needed(10));
        assertEquals(1, fake.compiled.size());
        assertEquals(10, standing(needed(10)).ready());
        assertEquals(whole.length, Files.size(note));
    }

    @Test
    void theShaderThatEndsTheProcessIsFoundByHalvingAndLeftOutForGood() throws Exception {
        fake.crashes.add(137L);
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        ShaderPack pack = pack();
        assertEquals(Set.of(137L), pack.leftOut());
        assertEquals(399, pack.standing(needed(400)).ready());
        assertEquals(1, pack.standing(needed(400)).leftOut());
        assertTrue(fake.starts < 15, "starts: " + fake.starts);
        assertTrue(pack.suspects().isEmpty());

        fake.starts = 0;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(0, fake.starts);
    }

    @Test
    void severalThatEndTheProcessAreEachFound() throws Exception {
        fake.crashes.addAll(List.of(1L, 2L, 399L));
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(Set.of(1L, 2L, 399L), pack().leftOut());
        assertEquals(397, standing(needed(400)).ready());
    }

    @Test
    void halvingGoesOnAfterTheAppWasEnded() throws Exception {
        fake.crashes.add(137L);
        fake.stopAfterBatches = 1;
        run(needed(400));
        assertEquals(Set.of(), pack().leftOut());
        assertTrue(!pack().suspects().isEmpty());
        fake.stop = false;
        fake.stopAfterBatches = -1;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(Set.of(137L), pack().leftOut());
    }

    @Test
    void aProcessAndroidEndsForMemoryIsStartedAgainAndNoShaderIsBlamed() throws Exception {
        fake.noMemory = 2;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(Set.of(), pack().leftOut());
        assertEquals(400, standing(needed(400)).ready());
    }

    @Test
    void memoryThatNeverLastsEndsInASentence() throws Exception {
        fake.noMemory = 1000;
        ShaderPreparation.Result result = run(needed(400));
        assertEquals(ShaderPreparation.Kind.PROBLEM, result.kind());
        assertTrue(result.problem().contains("memory"), result.problem());
        assertEquals(Set.of(), pack().leftOut());
    }

    @Test
    void anEndNobodyCanNameIsBlamedOnlyAfterThreeTimes() throws Exception {
        fake.crashes.add(3L);
        fake.crashAs = ShaderPreparation.End.UNKNOWN;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(4)).kind());
        assertEquals(Set.of(3L), pack().leftOut());
    }

    @Test
    void aProcessThatHangsIsEnded() throws Exception {
        fake.hangs = true;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertTrue(fake.clock >= ShaderPreparation.HANG_MILLIS);
    }

    @Test
    void whatTheDriverRefusesIsCountedAndNotTriedAgain() throws Exception {
        fake.refuses.add(5L);
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertEquals(1, standing(needed(10)).refused());
        assertEquals(9, standing(needed(10)).ready());
        fake.starts = 0;
        run(needed(10));
        assertEquals(0, fake.starts);
    }

    /** A combination for each pixel shader 1 to n, each with one of three vertex shaders. */
    private static List<ShaderList.Combination> threeVertexShaders(int n) {
        long[][] all = new long[n][];
        for (int i = 0; i < n; i++) all[i] = new long[] {900_000 + i % 3, i + 1, 1};
        return ShaderList.read(MadeUpShaderList.combining(all)).orElseThrow().combinations();
    }

    @Test
    void aVertexShaderThatEndsTheProcessIsLeftOutAndNoPixelShaderWithIt() throws Exception {
        fake.crashingVertex.add(900_001L);
        List<ShaderList.Combination> needed = threeVertexShaders(400);
        assertEquals(ShaderPreparation.Kind.DONE, run(needed).kind());
        ShaderPack pack = pack();
        assertEquals(Set.of(900_001L), pack.leftOutVertex());
        assertEquals(Set.of(), pack.leftOut());
        assertEquals(133, pack.standing(needed).leftOut());
        assertEquals(267, pack.standing(needed).ready());
        assertTrue(fake.starts < 20, "starts: " + fake.starts);

        fake.starts = 0;
        run(needed);
        assertEquals(0, fake.starts);
    }

    @Test
    void aPixelShaderThatEndsTheProcessBeforeAnythingElseIsMadeStillLeavesItsVertexShader() throws Exception {
        fake.crashes.add(1L);
        List<ShaderList.Combination> needed = threeVertexShaders(10);
        assertEquals(ShaderPreparation.Kind.DONE, run(needed).kind());
        assertEquals(Set.of(), pack().leftOutVertex());
        assertEquals(Set.of(1L), pack().leftOut());
        assertEquals(9, standing(needed).ready());
    }

    @Test
    void aShaderThatEndsTheProcessForMemoryGoesToTheEndAndIsLeftOutThere() throws Exception {
        fake.crashes.add(137L);
        fake.crashAs = ShaderPreparation.End.NO_MEMORY;
        ShaderPreparation.Result result = run(needed(400));
        assertEquals(new ShaderPreparation.Result(ShaderPreparation.Kind.DONE, ""), result);
        assertEquals(Set.of(137L), pack().leftOut());
        assertEquals(399, standing(needed(400)).ready());
    }

    @Test
    void combinationsThatTheRuntimePassesOverAreTriedOnceMoreAndThenNotCountedAsReady() throws Exception {
        fake.skips.add(5L);
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertEquals(9, standing(needed(10)).ready());
        assertEquals(1, standing(needed(10)).refused());
        assertTrue(fake.starts >= 2);
        fake.starts = 0;
        run(needed(10));
        assertEquals(0, fake.starts);
    }

    @Test
    void storageThatFillsInTheMiddleEndsInASentenceBeforeTheNextBatch() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        fake.freeAfter = ShaderPreparation.SPARE_BYTES;
        fake.freeAfterBatches = 1;
        ShaderPreparation.Result result = run(needed(400));
        assertTrue(result.problem().startsWith("Not enough free space"), result.problem());
        assertEquals(ShaderPreparation.BATCH, standing(needed(400)).ready());
    }

    @Test
    void aBatchDuringWhichStorageFilledIsNotCountedAsMade() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        fake.freeAfter = 0;
        fake.freeAfterBatches = 2;
        ShaderPreparation.Result result = run(needed(400));
        assertTrue(result.problem().startsWith("Not enough free space"), result.problem());
        assertEquals(ShaderPreparation.BATCH, standing(needed(400)).ready());
    }

    @Test
    void anotherReleaseOfTheGameIsSaidInASentence() throws Exception {
        fake.notPinned.add(1L);
        ShaderPreparation.Result result = run(needed(10));
        assertEquals(ShaderPreparation.Kind.PROBLEM, result.kind());
        assertTrue(result.problem().startsWith("This isn't the release of the game"), result.problem());
    }

    /** The process is ended because the game is to start, while its batch is at work: no shader is at fault. */
    @Test
    void aProcessEndedAfterAStopBlamesNoShader() throws Exception {
        fake.killedAtStop = true;
        assertEquals(ShaderPreparation.Kind.STOPPED, run(needed(400)).kind());
        assertTrue(pack().suspects().isEmpty());
    }

    @Test
    void shadersNotInTheGamesFilesAreLookedForAgainWhenTheFilesChange() throws Exception {
        fake.notInTheFiles.add(2L);
        Listing listing = new Listing();
        listing.files = "files-1";
        run(listing);
        assertEquals(Set.of(2L), pack().absent());
        fake.notInTheFiles.clear();
        listing.files = "files-2";
        assertEquals(ShaderPreparation.Kind.DONE, run(listing).kind());
        assertEquals(Set.of(), pack().absent());
        assertEquals(400, standing(needed(400)).ready());
    }

    @Test
    void anotherDriverVersionMakesAllAgainAndTriesTheLeftOutOnceMore() throws Exception {
        fake.crashes.add(5L);
        run(needed(10));
        fake.crashes.clear();
        use(ShaderPack.SYSTEM, "system-b");
        fake.compiled.clear();
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertEquals(10, fake.compiled.size());
        assertEquals(Set.of(), pack().leftOut());
    }

    @Test
    void aCacheThatAnotherDriverHasWrittenOverMakesAllAgain() throws Exception {
        run(needed(10));
        writeCache(pack().cacheFile(), "b", 5000); // (as when the Runtime falls back to the device's driver)
        assertEquals(10, ShaderPack.open(folder, driver, version).standing(needed(10)).ready());
        fake.compiled.clear();
        run(needed(10));
        assertEquals(10, fake.compiled.size());
    }

    @Test
    void aCacheThatIsGoneMakesAllAgain() throws Exception {
        run(needed(10));
        Files.delete(pack().cacheFile());
        fake.cacheSize = 0;
        fake.compiled.clear();
        run(needed(10));
        assertEquals(10, fake.compiled.size());
    }

    @Test
    void tooLittleSpaceIsSaidBeforeAnythingStarts() throws Exception {
        fake.free = 1000;
        ShaderPreparation.Result result = run(needed(10));
        assertEquals(ShaderPreparation.Kind.PROBLEM, result.kind());
        assertTrue(result.problem().startsWith("Not enough free space"), result.problem());
        assertEquals(0, fake.starts + fake.reads);
    }

    @Test
    void aLowBatteryIsWaitedOut() throws Exception {
        fake.lowFor = 3;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertEquals(ShaderPreparation.Stage.PAUSED, fake.shown.get(0).stage());
        assertTrue(fake.clock >= 6000);
    }

    @Test
    void nothingRunsBesideAGame() throws Exception {
        fake.busy = "Quit the game first.";
        ShaderPreparation.Result result = run(needed(10));
        assertEquals(new ShaderPreparation.Result(ShaderPreparation.Kind.PROBLEM, "Quit the game first."), result);
        assertEquals(0, fake.starts);
    }

    @Test
    void waitsUntilTheAppMayStartTheProcess() throws Exception {
        fake.notInFront = 3;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertTrue(fake.shown.stream().anyMatch(p -> p.stage() == ShaderPreparation.Stage.WAITING));
    }

    @Test
    void shadersThatAreNotInTheGamesFilesArentCounted() throws Exception {
        fake.notInTheFiles.add(2L);
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertEquals(9, standing(needed(10)).known());
        assertEquals(9, standing(needed(10)).ready());
    }

    @Test
    void aFileThatCantBeReadHidesNoShader() throws Exception {
        fake.notInTheFiles.add(2L);
        fake.unreadable = true;
        assertEquals(ShaderPreparation.Kind.PROBLEM, run(needed(10)).kind());
        assertEquals(10, standing(needed(10)).known());
    }

    @Test
    void whatTheLibraryHasCompiledButNotSavedCountsAsMissing() throws Exception {
        fake.saveEvery = 3;
        fake.stopAfterBatches = 2;
        fake.hurried = true;
        run(needed(400));
        assertEquals(0, standing(needed(400)).ready());
        fake.hurried = false;
        fake.stop = false;
        fake.stopAfterBatches = -1;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(400, standing(needed(400)).ready());
    }

    @Test
    void stoppedByThePlayerTheLibraryIsGivenTheTimeToSave() throws Exception {
        fake.saveEvery = 100;
        fake.stopAfterBatches = 2;
        assertEquals(ShaderPreparation.Kind.STOPPED, run(needed(400)).kind());
        assertEquals(2 * ShaderPreparation.BATCH, standing(needed(400)).ready());
    }

    @Test
    void aLibraryThatEndsForMemoryIsFollowedByAnotherForTheRest() throws Exception {
        fake.shortAfter = 1;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertEquals(400, standing(needed(400)).ready());
        assertEquals(3, fake.starts);
        assertEquals(400, fake.compiled.size());
        assertEquals(Set.of(), pack().leftOut());
    }

    @Test
    void aFreshDeviceWithNoListAndNoCacheOfItsOwnPreparesAllThatCanBeKnown() throws Exception {
        ShaderList starter = ShaderList.read(MadeUpShaderList.combining(new long[] {1, 2, 1}, new long[] {1, 3, 1})).orElseThrow();
        List<ShaderList.Combination> needed = ShaderNeeds.of("fxaa4", false, starter, new ShaderList());
        assertEquals(ShaderPreparation.Kind.DONE, run(needed).kind());
        assertEquals(2, standing(needed).ready());
    }

    @Test
    void tensOfThousandsGoInBatchesThatGrow() throws Exception {
        List<ShaderList.Combination> all = needed(37_000);
        assertEquals(ShaderPreparation.Kind.DONE, run(all).kind());
        assertEquals(37_000, standing(all).ready());
        long batches = fake.shown.stream().filter(p -> p.stage() == ShaderPreparation.Stage.COMPILING).count();
        assertTrue(batches < 150, "batches: " + batches);
    }

    private void use(String driverNow, String versionNow) {
        driver = driverNow;
        version = new ShaderPack.Version(versionNow, "label of " + versionNow);
        fake.driverVersion = versionNow.substring(versionNow.length() - 1);
        fake.cacheSize = 0;
    }

    @Test
    void eachDriverHasAPackOfItsOwnAndChangingBackCostsNothing() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        run(needed(10));
        long turnips = pack().size();

        use(ShaderPack.SYSTEM, "system-2");
        assertEquals(0, standing(needed(10)).ready());
        run(needed(12));
        assertEquals(12, standing(needed(12)).ready());

        use(ShaderPack.TURNIP, "turnip-1");
        assertEquals(turnips, pack().size());
        fake.compiled.clear();
        fake.starts = 0;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(10)).kind());
        assertEquals(0, fake.starts);
        assertEquals(10, standing(needed(10)).ready());
    }

    @Test
    void turnipsPackIsTheDriversDiskCacheAndTheGameReadsItFromThere() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        run(needed(10));
        Map<String, String> game = pack().gameSettings();
        assertEquals("-", game.get("XRC_VK_PCACHE"));
        assertEquals("false", game.get("MESA_SHADER_CACHE_DISABLE"));
        assertEquals("4G", game.get("MESA_SHADER_CACHE_MAX_SIZE"));
        assertEquals(pack().preparing().get("disk"), game.get("MESA_SHADER_CACHE_DIR"));
        for (String key : List.of("MESA_SHADER_CACHE_DIR", "MESA_SHADER_CACHE_DISABLE", "MESA_SHADER_CACHE_MAX_SIZE")) {
            assertEquals(game.get(key), pack().preparing().get("env." + key));
        }
        assertEquals("-", pack().preparing().get("cache"));

        use(ShaderPack.SYSTEM, "system-1");
        assertEquals(Set.of("XRC_VK_PCACHE"), pack().gameSettings().keySet());
        assertEquals(pack().preparing().get("cache"), pack().gameSettings().get("XRC_VK_PCACHE"));
    }

    @Test
    void aDiskCacheThatIsGoneMakesAllAgain() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        run(needed(10));
        ShaderPack.purge(folder, ShaderPack.SYSTEM);
        Path disk = Path.of(pack().preparing().get("disk"));
        try (Stream<Path> files = Files.list(disk)) {
            for (Path file : files.collect(Collectors.toList())) Files.delete(file);
        }
        fake.compiled.clear();
        run(needed(10));
        assertEquals(10, fake.compiled.size());
    }

    @Test
    void theOldTurnipCacheStaysInUseUntilThePackIsMade() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        Path old = folder.resolve("vk_pipelines.bin");
        writeCache(old, "1", 9000);
        ShaderPack.takeOver(folder.resolve("."), old, ShaderPack.TURNIP, d -> version, d -> "");
        fake.stopAfterBatches = 1;
        run(needed(400));
        assertTrue(pack().usesOldCache());
        assertEquals(old.toAbsolutePath().normalize(), Path.of(pack().gameSettings().get("XRC_VK_PCACHE")).normalize());
        // (and what is made so far is read from the disk cache: both)
        assertEquals(pack().preparing().get("env.MESA_SHADER_CACHE_DIR"), pack().gameSettings().get("MESA_SHADER_CACHE_DIR"));
        assertEquals("false", pack().gameSettings().get("MESA_SHADER_CACHE_DISABLE"));
        assertTrue(pack().size() > 9000);

        fake.stop = false;
        fake.stopAfterBatches = -1;
        run(needed(400));
        assertFalse(Files.exists(old));
        assertFalse(pack().usesOldCache());
        assertEquals("-", pack().gameSettings().get("XRC_VK_PCACHE"));
    }

    @Test
    void aLibraryThatWroteNothingTakesNoCacheAway() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        Path old = folder.resolve("vk_pipelines.bin");
        writeCache(old, "1", 9000);
        ShaderPack.takeOver(folder, old, ShaderPack.TURNIP, d -> version, d -> "");
        fake.writesNothing = true;
        run(needed(10));
        assertTrue(Files.exists(old));
    }

    @Test
    void thePackOfAnEarlierVersionStaysUntilTheNewOneIsDone() throws Exception {
        run(needed(400));
        Path old = pack().cacheFile();
        long oldSize = pack().size();

        use(ShaderPack.SYSTEM, "system-b");
        assertEquals(0, standing(needed(400)).ready());
        assertEquals("Android a", pack().earlier().orElseThrow().label());
        fake.stopAfterBatches = 1;
        run(needed(400));
        assertTrue(Files.exists(old));
        assertTrue(pack().size() > oldSize, "the size counts both");

        fake.stop = false;
        fake.stopAfterBatches = -1;
        assertEquals(ShaderPreparation.Kind.DONE, run(needed(400)).kind());
        assertFalse(Files.exists(old));
        assertTrue(pack().earlier().isEmpty());
        assertEquals(400, standing(needed(400)).ready());
    }

    @Test
    void aBuildFromAnotherReleaseMakesItsPackAnewWithTheSameDriver() throws Exception { // (v0.0.44 makes other code of the game's shaders)
        ShaderPack.Version driverFile = new ShaderPack.Version("turnip-1", "Turnip");
        assertEquals(driverFile, driverFile.under("v0.0.43")); // (the packs there are keep their place)
        assertEquals(driverFile, driverFile.under("?"));
        use(ShaderPack.TURNIP, "turnip-1");
        run(needed(10));
        version = driverFile.under("v0.0.44");
        assertEquals(0, standing(needed(10)).ready());
        assertTrue(pack().earlier().isPresent());
        run(needed(10));
        assertEquals(10, standing(needed(10)).ready());
        assertTrue(pack().earlier().isEmpty());
    }

    @Test
    void goingBackToTheEarlierVersionBeforeThatFindsItsPack() throws Exception {
        run(needed(400));
        use(ShaderPack.SYSTEM, "system-b");
        fake.stopAfterBatches = 1;
        run(needed(400));
        use(ShaderPack.SYSTEM, "system-a");
        assertEquals(400, standing(needed(400)).ready());
    }

    @Test
    void withNoListToGoByAnEarlierVersionsPackStays() throws Exception {
        run(needed(10));
        Path old = pack().cacheFile();
        use(ShaderPack.SYSTEM, "system-b");
        assertEquals(ShaderPreparation.Kind.DONE, run(List.of()).kind());
        assertTrue(Files.exists(old));
    }

    @Test
    void anotherAntiAliasingMakesOnlyWhatIsMissingAndKeepsTheRest() throws Exception {
        ShaderList list = ShaderList.read(MadeUpShaderList.combining(new long[] {999_999, 1, 1}, new long[] {999_999, 2, 4}, new long[] {999_999, 3, 2})).orElseThrow();
        run(ShaderNeeds.of("off", false, list));
        fake.compiled.clear();
        antiAliasing = "msaa4";
        run(ShaderNeeds.of("msaa4", false, list));
        assertEquals(List.of(2L), fake.compiled);

        fake.compiled.clear();
        antiAliasing = "off";
        run(ShaderNeeds.of("off", false, list));
        antiAliasing = "msaa4";
        run(ShaderNeeds.of("msaa4", false, list));
        assertEquals(List.of(), fake.compiled);
        assertEquals(Set.of("off", "msaa4"), pack().options());
    }

    @Test
    void purgeDeletesOneDriversPacksAndTheSweepSaysHowMuchThatGave() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        run(needed(10));
        use(ShaderPack.SYSTEM, "system-a");
        run(needed(10));
        long size = pack().size();
        Path list = folder.resolve("vk_pipelist.bin");
        Files.write(list, new byte[] {1});

        use(ShaderPack.TURNIP, "turnip-1");
        long turnips = pack().size();
        ShaderPack.purge(folder, ShaderPack.TURNIP);
        assertEquals(0, pack().size());
        assertEquals(0, standing(needed(10)).ready());
        assertEquals(turnips, ShaderPack.sweep(folder));
        assertTrue(Files.exists(list));
        use(ShaderPack.SYSTEM, "system-a");
        assertEquals(size, pack().size());
        assertEquals(10, standing(needed(10)).ready());
        ShaderPack.purge(folder, ShaderPack.TURNIP);
        assertEquals(0, ShaderPack.sweep(folder));
    }

    @Test
    void aDeletingThatWasCutOffIsGoneOnWith() throws Exception {
        use(ShaderPack.TURNIP, "turnip-1");
        run(needed(400));
        ShaderPack.purge(folder, driver);
        assertEquals(0, standing(needed(400)).ready());
        fake.stopAfterBatches = 1;
        run(needed(400)); // (the new pack is begun beside what is still to be deleted)
        ShaderPack.sweep(folder);
        assertEquals(ShaderPreparation.BATCH, standing(needed(400)).ready());
        try (Stream<Path> left = Files.list(folder)) {
            assertTrue(left.noneMatch(p -> p.getFileName().toString().contains(".gone")));
        }
    }

    @Test
    void aRebuildThatIsCutOffIsGoneOnWith() throws Exception {
        run(needed(400));
        ShaderPack.purge(folder, driver);
        fake.cacheSize = 0;
        fake.stopAfterBatches = 1; // (of the process to come: each counts its own)
        run(needed(400));
        assertEquals(ShaderPreparation.BATCH, standing(needed(400)).ready());
        fake.stop = false;
        fake.stopAfterBatches = -1;
        fake.compiled.clear();
        run(needed(400));
        assertEquals(400 - ShaderPreparation.BATCH, fake.compiled.size());
    }

    /** A list that is made by reading the game's files first, as GameCombinations makes it. */
    private final class Listing implements ShaderPreparation.Needed {
        boolean made;
        boolean unreadable;
        int readings;
        String files = "";

        @Override
        public String files() {
            return files;
        }

        @Override
        public boolean unread() {
            return !made;
        }

        @Override
        public boolean read(Consumer<GameShaders.Shader> sink, GameShaders.Progress progress) {
            readings++;
            fake.give(999_999, false, sink);
            for (long p = 1; p <= 400; p++) {
                fake.give(p, true, sink);
                progress.entries((int) p, 400);
            }
            made = !unreadable;
            return !unreadable;
        }

        @Override
        public List<ShaderList.Combination> combinations() {
            return needed(400);
        }
    }

    private ShaderPreparation.Result run(Listing listing) throws Exception {
        ShaderPack pack = pack();
        fake.cache = Path.of(pack.preparing().get("cache"));
        return new ShaderPreparation(fake, fake, fake, pack, listing, antiAliasing, fake.shown::add).run();
    }

    @Test
    void theListIsMadeInTheReadingStepAndTheFilesAreReadOnce() throws Exception {
        Listing listing = new Listing();
        assertEquals(ShaderPreparation.Kind.DONE, run(listing).kind());
        assertEquals(400, standing(needed(400)).ready());
        assertEquals(1, listing.readings);
        assertEquals(0, fake.reads);
        assertEquals(ShaderPreparation.Stage.READING, fake.shown.get(0).stage());
    }

    @Test
    void cutOffAfterTheListTheRestIsReadOnceMoreAndNothingIsMadeTwice() throws Exception {
        Listing listing = new Listing();
        fake.stopAfterBatches = 1;
        assertEquals(ShaderPreparation.Kind.STOPPED, run(listing).kind());

        fake.stop = false;
        fake.stopAfterBatches = -1;
        fake.compiled.clear();
        assertEquals(ShaderPreparation.Kind.DONE, run(listing).kind());
        assertEquals(1, listing.readings);
        assertEquals(1, fake.reads);
        assertEquals(400 - ShaderPreparation.BATCH, fake.compiled.size());
    }

    @Test
    void aShaderThatTheFilesDontHoldCostsNoSecondReading() throws Exception {
        Listing listing = new Listing();
        fake.notInTheFiles.add(7L); // (as the Runtime's own, which the starter list names)
        assertEquals(ShaderPreparation.Kind.DONE, run(listing).kind());
        assertEquals(0, fake.reads);
        assertEquals(Set.of(7L), pack().absent());
    }

    @Test
    void aListThatMayLackSomeIsCompiledAndSaidSo() throws Exception {
        Listing listing = new Listing();
        listing.unreadable = true;
        ShaderPreparation.Result result = run(listing);
        assertEquals(ShaderPreparation.Kind.PROBLEM, result.kind());
        assertTrue(result.problem().startsWith("A file of the game"), result.problem());
        assertEquals(400, standing(needed(400)).ready());
    }

    @Test
    void theSpaceForTheReadingIsCheckedBeforeIt() throws Exception {
        fake.free = ShaderPreparation.LIST_BYTES;
        Listing listing = new Listing();
        assertEquals(ShaderPreparation.Kind.PROBLEM, run(listing).kind());
        assertEquals(0, listing.readings);
    }

    @Test
    void theLineOfProgressHasTheShareTheCountAndTheTimeLeft() {
        ShaderPreparation.Progress progress = new ShaderPreparation.Progress(ShaderPreparation.Stage.COMPILING, 12_000, 37_046, 250);
        assertEquals(32, progress.percent());
        assertEquals("32 %, 12,000 of 37,046 combinations, about 4 min left", progress.line());
        assertEquals("12,000 of 37,046 combinations", progress.step());
        assertEquals("about 4 min left", progress.timeLeft());
    }

    @Test
    void theTimeLeftIsSaidOnceItIsKnownAndOnlyWhileItCompiles() {
        assertEquals("0 %, 105 of 37,046 combinations", new ShaderPreparation.Progress(ShaderPreparation.Stage.COMPILING, 105, 37_046, -1).line());
        assertEquals("99 %, 37,000 of 37,046 combinations, less than a minute left", new ShaderPreparation.Progress(ShaderPreparation.Stage.COMPILING, 37_000, 37_046, 20).line());
        ShaderPreparation.Progress reading = new ShaderPreparation.Progress(ShaderPreparation.Stage.READING, 50, 200, -1);
        assertEquals("Reading the game's files first\u2026 25 %", reading.line());
        assertEquals("", reading.timeLeft());
        assertEquals("Starting\u2026", new ShaderPreparation.Progress(ShaderPreparation.Stage.STARTING, 105, 37_046, -1).line());
    }

    @Test
    void androidsRecordOfAnEnd() {
        assertEquals(ShaderPreparation.End.CRASHED, ShaderPreparation.end(5, 11));
        assertEquals(ShaderPreparation.End.CRASHED, ShaderPreparation.end(1, 3));
        assertEquals(ShaderPreparation.End.CRASHED, ShaderPreparation.end(2, 11));
        assertEquals(ShaderPreparation.End.NO_MEMORY, ShaderPreparation.end(2, 9));
        assertEquals(ShaderPreparation.End.NO_MEMORY, ShaderPreparation.end(3, 0));
        assertEquals(ShaderPreparation.End.UNKNOWN, ShaderPreparation.end(10, 0));
    }
}
