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

    private void assertTakenInto(String driver) {
        ShaderPack pack = pack(driver);
        assertFalse(pack.look(), "nothing is forgotten");
        assertEquals(1, pack.standing(noted()).ready());
        assertEquals(5, pack.madeAt());
        assertTrue(Files.exists(pack.cacheFile()));
        assertFalse(Files.exists(oldCache));
        assertFalse(Files.exists(shaders.resolve("pack.txt")));
        assertFalse(Files.exists(shaders.resolve("made.bin")));
    }

    @Test
    void theCacheAndItsNoteGoIntoThePackOfTheDriverTheyWereMadeWith() throws IOException {
        note(oldName("turnip"), "a");
        byte[] cache = Files.readAllBytes(oldCache);
        takeOver("system"); // (the setting was changed since)
        assertTakenInto("turnip");
        assertArrayEquals(cache, Files.readAllBytes(pack("turnip").cacheFile()));
        assertEquals(0, pack("system").size());
        takeOver("system");
        assertTakenInto("turnip");
    }

    @Test
    void aCachePlayedIntoByTheOtherDriverSinceTheNoteIsThatDrivers() throws IOException {
        note(oldName("turnip"), "a");
        ShaderPreparationTest.writeCache(oldCache, "b", 500);
        takeOver("system");
        assertTrue(Files.exists(pack("system").cacheFile()));
        assertEquals(500, pack("system").writtenBytes());
        assertEquals(0, pack("turnip").writtenBytes());
    }

    @Test
    void aCacheFromPlayingAloneGoesToTheDriverOfTheLastGame() throws IOException {
        ShaderPreparationTest.writeCache(oldCache, "a", 700);
        takeOver("system");
        assertEquals(700, pack("system").writtenBytes());
        assertFalse(Files.exists(oldCache));
        assertEquals(0, pack("turnip").size());
    }

    @Test
    void aNoteOfAnEarlierReleaseIsAPackOfAnEarlierVersion() throws IOException {
        note("turnip@v0.0.42", "a");
        takeOver("turnip");
        assertEquals(0, pack("turnip").standing(noted()).ready());
        assertEquals("an earlier version", pack("turnip").earlier().orElseThrow().label());
        assertEquals(1, pack("turnip").earlier().orElseThrow().standing(noted()).ready());
    }

    @Test
    void cutOffWhileTheCacheWasCopiedItIsCopiedAgain() throws IOException {
        note(oldName("turnip"), "a");
        Path half = Files.createDirectories(pack("turnip").cacheFile().getParent()).resolve(ShaderPack.CACHE + ".taking");
        Files.write(half, new byte[] {1, 2});
        takeOver("turnip");
        assertTakenInto("turnip");
        assertFalse(Files.exists(half));
    }

    @Test
    void cutOffBeforeTheOldCacheWentItGoes() throws IOException {
        note(oldName("turnip"), "a");
        Files.createDirectories(pack("turnip").cacheFile().getParent());
        Files.copy(oldCache, pack("turnip").cacheFile());
        takeOver("turnip");
        assertTakenInto("turnip");
    }

    @Test
    void cutOffBetweenTheNotesFilesTheRestFollows() throws IOException {
        note(oldName("turnip"), "a");
        Path folder = Files.createDirectories(pack("turnip").cacheFile().getParent());
        Files.move(oldCache, pack("turnip").cacheFile());
        Files.move(shaders.resolve("made.bin"), folder.resolve("made.bin"));
        takeOver("turnip");
        assertTakenInto("turnip");
    }

    @Test
    void aPackThatIsThereAlreadyIsNotReplacedByWhatAnOlderAppLeft() throws IOException {
        ShaderPreparationTest.writeCache(pack("turnip").cacheFile(), "a", 9000);
        ShaderPreparationTest.writeCache(oldCache, "a", 100);
        takeOver("turnip");
        assertEquals(9000, pack("turnip").writtenBytes());
        assertFalse(Files.exists(oldCache));
    }

    @Test
    void aDeviceWithNothingFromBeforeIsLeftAsItIs() throws IOException {
        takeOver("turnip");
        assertEquals(0, pack("turnip").size() + pack("system").size());
    }
}
