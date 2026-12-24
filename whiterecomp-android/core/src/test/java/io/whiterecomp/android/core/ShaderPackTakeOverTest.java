// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What a device has from before the packs, taken over into them: the cache beside the Runtime's files and the note of a preparing. */
class ShaderPackTakeOverTest {
    @TempDir Path device;
    private Path shaders;
    private Path oldCache;

    @BeforeEach
    void folders() throws IOException {
        shaders = Files.createDirectories(device.resolve("files/shaders"));
        oldCache = Files.createDirectories(device.resolve("shared")).resolve(ShaderPack.CACHE);
    }

    private static ShaderPack.Version now(String driver) {
        return new ShaderPack.Version(driver + "-now", driver);
    }

    /** As the App before the packs named a driver: by the release or by Android's build. */
    private static String oldName(String driver) {
        return driver + "@" + (driver.equals("turnip") ? "v0.0.43" : "fingerprint");
    }

    private void takeOver(String playedWith) throws IOException {
        ShaderPack.takeOver(shaders, oldCache, playedWith, ShaderPackTakeOverTest::now, ShaderPackTakeOverTest::oldName);
    }

    private ShaderPack pack(String driver) {
        return ShaderPack.open(shaders, driver, now(driver));
    }

    /** The note that the App before the packs kept, as its ShaderPack wrote it, with one combination made. */
    private void note(String driver, String driverVersion) throws IOException {
        ShaderPreparationTest.writeCache(oldCache, driverVersion, 2000);
        String header = ShaderPack.version(Files.readAllBytes(oldCache));
        Files.write(shaders.resolve("pack.txt"), ("driver=" + driver + "\ncache=" + header + "\ncache_bytes=2000\nmade_at=5\nrefused=0\nstrikes=0\n"
                + "left_out=0000000000000007\nabsent=\nsuspects=\n").getBytes(StandardCharsets.UTF_8));
        Files.write(shaders.resolve("made.bin"), MadeUpShaderList.combining(new long[] {1, 2, 1}));
    }

    private static List<ShaderList.Combination> noted() {
        return ShaderList.read(MadeUpShaderList.combining(new long[] {1, 2, 1})).orElseThrow().combinations();
    }

    /** The note's combination counts in the device's driver's pack, and the old files are gone. */
    private void assertTakenIntoSystem() throws IOException {
        ShaderPack pack = pack("system");
        assertFalse(pack.look(), "nothing is forgotten");
        assertEquals(1, pack.standing(noted()).ready());
        assertEquals(5, pack.madeAt());
        assertTrue(Files.exists(pack.cacheFile()));
        assertFalse(Files.exists(oldCache));
        assertFalse(Files.exists(shaders.resolve("pack.txt")));
        assertFalse(Files.exists(shaders.resolve("made.bin")));
    }

    private Path systemsFolder() throws IOException {
        return Files.createDirectories(pack("system").cacheFile().getParent());
    }

    @Test
    void theCacheOfTheDevicesDriverAndItsNoteGoIntoItsPack() throws IOException {
        note(oldName("system"), "a");
        byte[] cache = Files.readAllBytes(oldCache);
        takeOver("turnip"); // (the setting was changed since)
        assertTakenIntoSystem();
        assertArrayEquals(cache, Files.readAllBytes(pack("system").cacheFile()));
        takeOver("turnip");
        assertTakenIntoSystem();
    }

    @Test
    void aTurnipCacheStaysWhereItIsInUseAndItsNoteClaimsNothing() throws IOException {
        note(oldName("turnip"), "a");
        takeOver("system");
        assertTrue(Files.exists(oldCache));
        assertTrue(pack("turnip").usesOldCache());
        assertEquals(oldCache.toAbsolutePath().toString(), pack("turnip").gameSettings().get("XRC_VK_PCACHE"));
        assertEquals(0, pack("turnip").standing(noted()).ready());
        assertFalse(Files.exists(shaders.resolve("pack.txt")));
        assertFalse(Files.exists(shaders.resolve("made.bin")));
        takeOver("system"); // (looked at once: the last game's driver doesn't move it later)
        assertTrue(Files.exists(oldCache));
        assertEquals(0, pack("system").size());
    }

    @Test
    void purgingTurnipTakesTheCacheFromBeforeWithIt() throws IOException {
        note(oldName("turnip"), "a");
        takeOver("turnip");
        assertEquals(4096, pack("turnip").size());
        assertEquals(4096, ShaderPack.purge(shaders, "turnip"));
        assertFalse(Files.exists(oldCache));
        assertFalse(pack("turnip").usesOldCache());
    }

    @Test
    void aCachePlayedIntoByTheOtherDriverSinceTheNoteIsThatDrivers() throws IOException {
        note(oldName("turnip"), "a");
        ShaderPreparationTest.writeCache(oldCache, "b", 500);
        takeOver("system");
        assertEquals(500, pack("system").writtenBytes());
        assertFalse(Files.exists(oldCache));
        assertFalse(pack("turnip").usesOldCache());
    }

    @Test
    void aCacheFromPlayingAloneGoesByTheDriverOfTheLastGame() throws IOException {
        ShaderPreparationTest.writeCache(oldCache, "a", 700);
        takeOver("system");
        assertEquals(700, pack("system").writtenBytes());
        assertFalse(Files.exists(oldCache));
        assertFalse(pack("turnip").usesOldCache());
    }

    @Test
    void aNoteOfAnEarlierAndroidIsAPackOfAnEarlierVersion() throws IOException {
        note("system@older", "a");
        takeOver("system");
        assertEquals(0, pack("system").standing(noted()).ready());
        assertEquals("an earlier version", pack("system").earlier().orElseThrow().label());
        assertEquals(1, pack("system").earlier().orElseThrow().standing(noted()).ready());
    }

    @Test
    void cutOffWhileTheCacheWasCopiedItIsCopiedAgain() throws IOException {
        note(oldName("system"), "a");
        Path half = systemsFolder().resolve(ShaderPack.CACHE + ".taking");
        Files.write(half, new byte[] {1, 2});
        takeOver("system");
        assertTakenIntoSystem();
        assertFalse(Files.exists(half));
    }

    @Test
    void cutOffBeforeTheOldCacheWentItGoes() throws IOException {
        note(oldName("system"), "a");
        systemsFolder();
        Files.copy(oldCache, pack("system").cacheFile());
        takeOver("system");
        assertTakenIntoSystem();
    }

    @Test
    void cutOffBetweenTheNotesFilesTheRestFollows() throws IOException {
        note(oldName("system"), "a");
        Path folder = systemsFolder();
        Files.move(oldCache, pack("system").cacheFile());
        Files.move(shaders.resolve("made.bin"), folder.resolve("made.bin"));
        takeOver("system");
        assertTakenIntoSystem();
    }

    @Test
    void aPackThatIsThereAlreadyIsNotReplaced() throws IOException {
        ShaderPreparationTest.writeCache(pack("system").cacheFile(), "a", 9000);
        ShaderPreparationTest.writeCache(oldCache, "a", 100);
        takeOver("system");
        assertEquals(9000, pack("system").writtenBytes());
        assertFalse(Files.exists(oldCache));
    }

    @Test
    void whatAnOlderAppWritesLaterIsLeftToIt() throws IOException {
        takeOver("turnip");
        assertEquals(0, pack("turnip").size() + pack("system").size());
        ShaderPreparationTest.writeCache(oldCache, "a", 100);
        takeOver("system");
        assertTrue(Files.exists(oldCache));
        assertFalse(pack("turnip").usesOldCache());
    }
}
