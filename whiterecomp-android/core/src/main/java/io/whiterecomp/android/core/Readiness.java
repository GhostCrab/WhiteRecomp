// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Whether this device can run the game: supported, best effort, or unable. Setup says so before the Player downloads anything
 * (app/.../SetupPage.java), Settings' Help tab at any time (HelpPane.java), and the shared log carries it (LogReport.java).
 *
 * <p>Only a missing Vulkan 1.1 rules a device out: the Runtime draws through nothing else, and Android installs the App without
 * it all the same (docs/android-constraints.md). The level is about the device alone. Too little free space, which the Player can mend,
 * is a problem of its line and leaves the level as it is.
 *
 * @param checks one line for each thing looked at, always the same ones in the same order
 */
public record Readiness(Level level, List<Check> checks) {
    public enum Level {
        SUPPORTED("This device is supported."),
        BEST_EFFORT("This device isn't one that WhiteRecomp supports. The game may still run on it, perhaps slowly or with problems."),
        UNABLE("This device can't run the game.");

        public final String sentence;

        Level(String sentence) {
            this.sentence = sentence;
        }
    }

    /** @param problem what is wrong with it, in a sentence; empty when nothing is */
    public record Check(String name, String value, String problem) {}

    /**
     * What the device says about itself; an empty text is something it doesn't say.
     *
     * @param chip the processor's model, like {@code QCS8550}
     * @param vulkan the newest version its driver offers, packed as Vulkan does it; 0 for none
     * @param gpu the graphics processor's name, and {@code driver} the version of the device's own driver for it
     * @param memory in bytes, without what the system keeps for itself: less than the device was sold with
     */
    public record Device(String chip, int vulkan, String gpu, String driver, long memory) {}

    private static final int VULKAN_1_1 = 1 << 22 | 1 << 12;
    /** A device sold with 4 GB reports more than this. It is what Upstream's README asks of an iPhone; nobody has measured the game on Android. */
    private static final long LEAST_MEMORY = 3_300_000_000L;

    // Qualcomm's models for the Snapdragon 8 Gen 2 (SM8550, the handhelds' QCS8550) and the full 8s after it. The 8s (SM8635, SM8735)
    // are slower chips with newer names; the 8 Gen 5 (SM8845) isn't
    private static final Pattern SUPPORTED_CHIP = Pattern.compile("[A-Z]{2,3}(8[5-9]50|8845)(?![0-9]).*");
    private static final String NOT_KNOWN = "Not known";

    /** @param gameBytesThere how much of the game is in its place already, for a download that isn't over */
    public static Readiness look(Device device, StorageChoice.Device storage, long gameBytesThere) {
        String chip = chipName(device.chip());
        boolean adreno = device.gpu().contains("Adreno");
        List<Check> checks = new ArrayList<>();
        checks.add(new Check("Processor", device.chip().isEmpty() ? NOT_KNOWN : chip.isEmpty() ? device.chip() : chip + " (" + device.chip() + ")",
                supported(device.chip()) ? "" : "Only Snapdragon 8 Gen 2 and newer are supported."));
        checks.add(new Check("Vulkan", device.vulkan() == 0 ? "None" : (device.vulkan() >> 22 & 0x7f) + "." + (device.vulkan() >> 12 & 0x3ff),
                device.vulkan() >= VULKAN_1_1 ? "" : "The game needs Vulkan 1.1 or newer."));
        checks.add(new Check("Graphics driver", device.gpu().isEmpty() ? NOT_KNOWN : device.driver().isEmpty() ? device.gpu() : device.gpu() + ", " + device.driver().split(" \\(", 2)[0], // (the maker's build marks are left out)
                adreno ? "" : "WhiteRecomp is only tested with Adreno graphics."));
        checks.add(new Check("Memory", StorageChoice.size(device.memory()),
                device.memory() >= LEAST_MEMORY ? "" : "With less than 4 GB, Android may close the game to free up memory."));
        Level level = device.vulkan() < VULKAN_1_1 ? Level.UNABLE
                : checks.stream().allMatch(c -> c.problem().isEmpty()) ? Level.SUPPORTED : Level.BEST_EFFORT;
        checks.add(space(storage, gameBytesThere)); // (after the level, which it doesn't change)
        return new Readiness(level, Collections.unmodifiableList(checks));
    }

    private static boolean supported(String chip) {
        return SUPPORTED_CHIP.matcher(chip.toUpperCase(Locale.ROOT)).matches();
    }

    /** What the chip is sold as; empty for one that isn't known here. */
    private static String chipName(String chip) {
        Matcher m = SUPPORTED_CHIP.matcher(chip.toUpperCase(Locale.ROOT));
        if (!m.matches()) return "";
        switch (m.group(1)) {
            case "8550": return "Snapdragon 8 Gen 2";
            case "8650": return "Snapdragon 8 Gen 3";
            case "8750": return "Snapdragon 8 Elite";
            case "8845": return "Snapdragon 8 Gen 5";
            case "8850": return "Snapdragon 8 Elite Gen 5";
            default: return ""; // (one newer than this App)
        }
    }

    private static Check space(StorageChoice.Device storage, long gameBytesThere) {
        List<StorageChoice.Place> places = StorageChoice.places(storage);
        String free = places.stream().filter(p -> p.freeBytes() >= 0).map(p -> p.name() + ": " + p.free()).collect(Collectors.joining(", "));
        return new Check("Free space", free.isEmpty() ? NOT_KNOWN : free, spaceProblem(storage, places, gameBytesThere));
    }

    private static String spaceProblem(StorageChoice.Device storage, List<StorageChoice.Place> places, long gameBytesThere) {
        if (places.isEmpty()) return "";
        GameFiles game = GameFiles.look(storage);
        if (game.state() == GameFiles.State.MISSING) {
            if (!StorageChoice.roomForTheRest(storage, game.folder(), gameBytesThere)) return "The rest of the game needs more room.";
        } else if (game.state() != GameFiles.State.THERE && places.stream().allMatch(p -> p.room() == StorageChoice.Room.TOO_LITTLE)) {
            return "Free up some: the game needs about " + StorageChoice.sizeRoundedUp(StorageChoice.GAME_BYTES) + ", or "
                    + StorageChoice.sizeRoundedUp(StorageChoice.GAME_BYTES + StorageChoice.smallerBytes()) + " with smaller cutscenes and "
                    + StorageChoice.sizeRoundedUp(StorageChoice.GAME_BYTES + StorageChoice.CUTSCENE_BYTES) + " with the original ones, and its Build "
                    + StorageChoice.sizeRoundedUp(StorageChoice.BUILD_BYTES) + ".";
        }
        return StorageChoice.roomForBuild(storage) ? ""
                : "The Build needs " + StorageChoice.sizeRoundedUp(StorageChoice.buildBytes(storage)) + " of the device's own storage, wherever the game goes.";
    }
}
