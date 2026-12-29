// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1: whether a device can run the game, from what it says about its chip, Vulkan, graphics driver, memory and free space.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.whiterecomp.android.core.Readiness.Level;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReadinessTest {
    private static final long GB = 1_000_000_000L;
    private static final int VULKAN_1_0 = 0x400000, VULKAN_1_1 = 0x401000, VULKAN_1_3 = 0x403000; // (as Android gives them)
    private static final String ADRENO = "Adreno (TM) 740", DRIVER = "OpenGL ES 3.2 V@0676.53 (GIT@69e13475cb, I1df7ad3aa9, 1703680572) (Date:12/27/23)";

    /** What the Nova says of itself (ticket 23). */
    private static final Readiness.Device NOVA = new Readiness.Device("QCS8550", VULKAN_1_3, ADRENO, DRIVER, 7_540_269_056L);

    private final FakeStorage storage = new FakeStorage();

    @BeforeEach
    void roomForAll() {
        storage.free.put("/storage/emulated/0", 100 * GB);
    }

    private Readiness look(Readiness.Device device) {
        return Readiness.look(device, storage, 0);
    }

    private static Readiness.Device chip(String chip) {
        return new Readiness.Device(chip, VULKAN_1_3, ADRENO, DRIVER, 12 * GB);
    }

    private static Readiness.Check check(Readiness readiness, String name) {
        return readiness.checks().stream().filter(c -> c.name().equals(name)).findFirst().orElseThrow();
    }

    private static long problems(Readiness readiness) {
        return readiness.checks().stream().filter(c -> !c.problem().isEmpty()).count();
    }

    @Test
    void theNovaIsSupportedWithNothingToComplainAbout() {
        Readiness nova = look(NOVA);
        assertEquals(Level.SUPPORTED, nova.level());
        assertEquals(0, problems(nova));
        assertEquals("Snapdragon 8 Gen 2 (QCS8550)", check(nova, "Processor").value());
        assertEquals("1.3", check(nova, "Vulkan").value());
        assertEquals("Adreno (TM) 740, OpenGL ES 3.2 V@0676.53", check(nova, "Graphics driver").value());
        assertEquals("7.5 GB", check(nova, "Memory").value());
        assertEquals("App storage: 100 GB free", check(nova, "Free space").value());
    }

    @Test
    void everySnapdragon8FromGen2OnIsSupported() {
        for (String chip : new String[] {"SM8550", "SM8550-AB", "SM8550P", "SM8650", "SM8750", "SM8845", "SM8850", "sm8650"}) {
            assertEquals(Level.SUPPORTED, look(chip(chip)).level(), chip);
        }
    }

    @Test
    void anyOtherChipIsBestEffort() {
        // (8 Gen 1, 8+ Gen 1, 8s Gen 3, 7 Gen 3, a Dimensity, an Exynos, a chip Android 10 doesn't name)
        for (String chip : new String[] {"SM8450", "SM8475", "SM8635", "SM7550", "MT6989", "s5e9945", "SM85501", ""}) {
            Readiness other = look(chip(chip));
            assertEquals(Level.BEST_EFFORT, other.level(), chip);
            assertEquals("Only Snapdragon 8 Gen 2 and newer are supported.", check(other, "Processor").problem(), chip);
        }
        assertEquals("MT6989", check(look(chip("MT6989")), "Processor").value());
        assertEquals("Not known", check(look(chip("")), "Processor").value());
    }

    @Test
    void withoutVulkan11TheGameCannotRun() {
        Readiness old = look(new Readiness.Device("SM8550", VULKAN_1_0, ADRENO, DRIVER, 12 * GB));
        assertEquals(Level.UNABLE, old.level());
        assertEquals("1.0", check(old, "Vulkan").value());
        assertEquals("The game needs Vulkan 1.1 or newer.", check(old, "Vulkan").problem());
        Readiness none = look(new Readiness.Device("SM8550", 0, ADRENO, DRIVER, 12 * GB));
        assertEquals(Level.UNABLE, none.level());
        assertEquals("None", check(none, "Vulkan").value());
    }

    @Test
    void vulkan11IsEnough() {
        Readiness least = look(new Readiness.Device("SM8550", VULKAN_1_1, ADRENO, DRIVER, 12 * GB));
        assertEquals(Level.SUPPORTED, least.level());
        assertEquals(0, problems(least));
    }

    @Test
    void anotherMakersGraphicsDriverIsBestEffort() {
        Readiness mali = look(new Readiness.Device("SM8550", VULKAN_1_3, "Mali-G720", "OpenGL ES 3.2 v1", 12 * GB));
        assertEquals(Level.BEST_EFFORT, mali.level());
        assertEquals("WhiteRecomp is only tested with Adreno graphics.", check(mali, "Graphics driver").problem());
        Readiness silent = look(new Readiness.Device("SM8550", VULKAN_1_3, "", "", 12 * GB));
        assertEquals(Level.BEST_EFFORT, silent.level());
        assertEquals("Not known", check(silent, "Graphics driver").value());
    }

    @Test
    void aDeviceWithLittleMemoryIsBestEffort() {
        // (what a device sold with 3 GB and one sold with 4 GB report)
        Readiness three = look(new Readiness.Device("SM8550", VULKAN_1_3, ADRENO, DRIVER, 2_850_000_000L));
        assertEquals(Level.BEST_EFFORT, three.level());
        assertEquals("With less than 4 GB, Android may close the game to free up memory.", check(three, "Memory").problem());
        assertEquals(Level.SUPPORTED, look(new Readiness.Device("SM8550", VULKAN_1_3, ADRENO, DRIVER, 3_700_000_000L)).level());
    }

    @Test
    void tooLittleSpaceIsSaidButCanBeMended() {
        storage.free.put("/storage/emulated/0", 13 * GB);
        Readiness full = look(NOVA);
        assertEquals(Level.SUPPORTED, full.level());
        assertEquals("App storage: 13 GB free", check(full, "Free space").value());
        assertEquals("Free up some: the game needs about 19 GB, or 31 GB with smaller cutscenes and 40 GB with the original ones, and its Build 1.2 GB.", check(full, "Free space").problem());
    }

    @Test
    void aCardWithRoomForTheGameIsEnough() {
        storage.free.put("/storage/emulated/0", 13 * GB);
        storage.cards.add(new StorageChoice.Card("721F-BB8D", "SD card", FakeStorage.CARD));
        storage.free.put(FakeStorage.CARD, 200 * GB);
        Readiness card = look(NOVA);
        assertEquals("App storage: 13 GB free, SD card: 200 GB free", check(card, "Free space").value());
        assertEquals("", check(card, "Free space").problem());
    }

    @Test
    void evenWithACardTheBuildNeedsRoomOnTheDevice() {
        storage.free.put("/storage/emulated/0", GB);
        storage.cards.add(new StorageChoice.Card("721F-BB8D", "SD card", FakeStorage.CARD));
        storage.free.put(FakeStorage.CARD, 200 * GB);
        assertEquals("The Build needs 1.2 GB of the device's own storage, wherever the game goes.", check(look(NOVA), "Free space").problem());
    }

    @Test
    void whatOfTheGameIsAlreadyThereNeedsNoRoom() {
        storage.folders.add(FakeStorage.APP + "/FINAL FANTASY XIII"); // (chosen, and half downloaded)
        storage.free.put("/storage/emulated/0", 11 * GB);
        assertEquals("", check(Readiness.look(NOVA, storage, 10 * GB + GB / 2), "Free space").problem());
        assertEquals("The rest of the game needs more room.", check(Readiness.look(NOVA, storage, GB), "Free space").problem());
    }

    @Test
    void withTheGameThereOnlyTheBuildNeedsRoom() {
        storage.gameIn(FakeStorage.APP + "/FINAL FANTASY XIII");
        storage.free.put("/storage/emulated/0", 2 * GB);
        assertEquals("", check(look(NOVA), "Free space").problem());
    }

    @Test
    void spaceNobodyTellsIsNoProblem() {
        storage.free.clear();
        assertEquals("Not known", check(look(NOVA), "Free space").value());
        assertEquals("", check(look(NOVA), "Free space").problem());
        storage.appFolder = null;
        assertEquals("Not known", check(look(NOVA), "Free space").value());
    }
}
