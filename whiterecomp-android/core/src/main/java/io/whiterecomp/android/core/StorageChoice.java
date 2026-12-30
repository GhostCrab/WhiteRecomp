// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The places the Player can choose for the game: App storage, an SD card, or a folder picked in Android's own picker. Each
 * comes with its free space, whether the game fits, and whether it needs Android's "All files" access. Setup's Storage step
 * and Settings' Storage tab show the same list; GameFiles.java finds the game again from what was chosen, and GameMove.java
 * brings its files along.
 */
public final class StorageChoice {
    /** The device, as the list needs it. */
    public interface Device extends GameFiles.Storage {
        /** Whether this Android has "All files" access to give: Android 11 and newer. */
        boolean canGiveAccess();

        /** The top of the device's own shared storage. */
        String sharedStorage();

        /** The SD cards and USB drives that are in. */
        List<Card> cards();

        /** How much of the Build's room its own files have taken already: what setup's Prepare step left (Prepare.java). */
        long preparedBytes();

        /** The free bytes where {@code path} is or would be; -1 when Android doesn't say. */
        long freeBytes(String path);
    }

    /**
     * @param id what Android's folder picker calls it, like {@code 721F-BB8D}
     * @param name what Android's Settings call it
     * @param folder its top folder
     */
    public record Card(String id, String name, String folder) {}

    public enum Kind { APP, CARD, FOLDER }

    /** How much of the game fits, its cutscenes in one language, smaller or as they are; UNKNOWN when Android doesn't say how much is free. */
    public enum Room { UNKNOWN, TOO_LITTLE, WITHOUT_CUTSCENES, WITH_SMALLER, WITH_CUTSCENES }

    /**
     * @param folder the game's own folder there, which may not exist yet
     * @param gameThere the game's files are in it already
     */
    public record Place(Kind kind, String name, String folder, long freeBytes, Room room, boolean needsAccess, boolean gameThere) {
        /** The free space, for the row's right side; empty when it isn't known. */
        public String free() {
            return freeBytes < 0 ? "" : size(freeBytes) + " free";
        }

        /** What choosing it means, in a sentence or two. */
        public String note() {
            List<String> s = new ArrayList<>();
            if (gameThere) s.add("The game is already here.");
            s.add(kind == Kind.APP
                    ? "Recommended: needs no permission. Uninstalling WhiteRecomp deletes the game with it."
                    : "Stays when WhiteRecomp is uninstalled.");
            if (needsAccess) s.add("Needs \u201cAll files\u201d access.");
            if (!gameThere) {
                if (room == Room.TOO_LITTLE) s.add("Too little room for the game.");
                if (room == Room.WITHOUT_CUTSCENES) s.add("Room for the game, but not for its cutscenes.");
                if (room == Room.WITH_SMALLER) s.add("Room for the game with smaller cutscenes, but not with the original ones.");
            }
            return String.join(" ", s);
        }
    }

    // Measured on Steam's North America / Europe edition: 62.15 GB, 42.72 GB of it in the cutscenes of both languages
    static final long GAME_BYTES = 19_500_000_000L;
    /** The cutscenes of one language: which of the two makes a difference of 14 MB. */
    static final long CUTSCENE_BYTES = Math.max(Cutscenes.bytes(Cutscenes.Language.ENGLISH), Cutscenes.bytes(Cutscenes.Language.JAPANESE));
    /** A Build's peak in the App's private folder (docs/milestone-0-report.md). */
    static final long BUILD_BYTES = 1_200_000_000L;
    /** Left free by whatever the App writes. */
    static final long MARGIN_BYTES = 256_000_000L;

    private static final String PICKER = "com.android.externalstorage.documents";

    private StorageChoice() {}

    /** The places that are there without picking a folder, the recommended one first; none while shared storage is away. */
    public static List<Place> places(Device device) {
        if (device.appFolder() == null) {
            return Collections.emptyList();
        }
        List<Place> places = new ArrayList<>();
        places.add(place(device, Kind.APP, "App storage", device.appFolder() + "/" + GameFiles.FOLDER));
        if (device.canGiveAccess()) {
            for (Card card : device.cards()) {
                places.add(place(device, Kind.CARD, card.name(), card.folder() + "/" + GameFiles.FOLDER));
            }
        }
        return places;
    }

    /**
     * The place that a picked folder makes: the game gets a folder of its own in it, unless the picked one is the game's
     * already. Ask again once the access is given, since only then the App sees whether the game is in it.
     */
    public static Place folder(Device device, String picked) {
        String name = picked.substring(picked.lastIndexOf('/') + 1);
        boolean own = name.equalsIgnoreCase(GameFiles.FOLDER) || GameFiles.gameIn(device, picked);
        return place(device, Kind.FOLDER, name, own ? picked : picked + "/" + GameFiles.FOLDER);
    }

    private static Place place(Device device, Kind kind, String name, String folder) {
        long free = device.freeBytes(folder);
        long needed = needed(device, folder);
        Room room = free < 0 ? Room.UNKNOWN : free < needed ? Room.TOO_LITTLE : free >= needed + CUTSCENE_BYTES ? Room.WITH_CUTSCENES
                : free >= needed + smallerBytes() ? Room.WITH_SMALLER : Room.WITHOUT_CUTSCENES;
        return new Place(kind, name, folder, free, room, GameFiles.needsAccess(device, folder), GameFiles.gameIn(device, folder));
    }

    /** What the smaller cutscenes of one language take of a place with nothing in it, in the quality that takes least: with the largest original, while they are made. */
    static long smallerBytes() {
        Cutscenes nothing = Cutscenes.look(null);
        return Arrays.stream(SmallerLevel.values()).mapToLong(level -> Arrays.stream(Cutscenes.Language.values())
                .mapToLong(language -> smallerBytes(nothing, CutsceneChoice.NONE.made(language, level))).max().getAsLong()).min().getAsLong();
    }

    private static long smallerBytes(Cutscenes there, CutsceneChoice choice) {
        return CutsceneConversion.neededWithDownload(there, choice) - MARGIN_BYTES; // (which is counted once for all)
    }

    private static long needed(Device device, String folder) {
        return GAME_BYTES + MARGIN_BYTES + buildBytesIn(device, folder);
    }

    /** What a Build still needs of the storage that {@code folder} is on: it works in the App's private folder, which shares its space with the device's own shared storage. */
    public static long buildBytesIn(Device device, String folder) {
        return folder.startsWith(device.sharedStorage() + "/") ? buildBytes(device) : 0;
    }

    /** Whether the game without its cutscenes still fits into {@code folder}, where {@code there} bytes of it are already. */
    static boolean roomForTheRest(Device device, String folder, long there) {
        long free = device.freeBytes(folder);
        return free < 0 || free + there >= needed(device, folder);
    }

    /**
     * Why the game can't be downloaded into {@code folder} with those cutscenes; empty when it can, or when Android doesn't say
     * what is free.
     *
     * @param bytes how much of all that is there already, and {@code there} which cutscenes
     */
    public static Optional<String> tooLittle(Device device, String folder, CutsceneChoice cutscenes, long bytes, Cutscenes there) {
        long free = device.freeBytes(folder);
        long needed = needed(device, folder) + cutscenes.originals().stream().mapToLong(Cutscenes::bytes).sum() - bytes;
        // (what is there of the languages that are made smaller is counted by what is still to be made of them, and gives its room back)
        if (cutscenes.makesSmaller()) needed += smallerBytes(there, cutscenes) + cutscenes.made().keySet().stream().mapToLong(language -> there.bytesThere(language) + there.bytesSmaller(language)).sum();
        return free < 0 || free >= needed ? Optional.empty()
                : Optional.of("The game takes " + needed(needed) + " more in its place with this choice, what the Build needs there included. There are " + size(free) + " free.");
    }

    /** How much of the game fits into {@code folder}, with nothing of it there yet. */
    public static Room room(Device device, String folder) {
        return place(device, Kind.FOLDER, "", folder).room();
    }

    /** What has to be asked before the game's place changes. */
    public enum Question {
        /** Nothing: there are no files to think of. */
        NONE,
        /** The game is in both places: the one in the new place is used, and the old files stay. */
        USE_THE_GAME_THERE,
        /** The files can come along, or stay. */
        MOVE
    }

    /** @param bytes how large the files in the game's place now are together */
    public static Question question(GameFiles now, long bytes, Place next) {
        if (!now.state().placed() || bytes == 0 || next.folder().equals(now.folder())) return Question.NONE;
        return next.gameThere() ? Question.USE_THE_GAME_THERE : Question.MOVE;
    }

    /** What {@code game_dir.txt} has to say for the game to be in {@code folder}; empty when the file has to go. */
    public static String gameDirText(GameFiles.Storage storage, String folder) {
        return folder.equals(storage.appFolder() + "/" + GameFiles.FOLDER) ? "" : folder + "\n";
    }

    /** What a Build still needs of the device's own storage. */
    public static long buildBytes(Device device) {
        return Math.max(0, BUILD_BYTES - device.preparedBytes());
    }

    /** Whether the device's own storage has room for the Build, which goes there even with the game on a card. */
    public static boolean roomForBuild(Device device) {
        long free = device.freeBytes(device.sharedStorage());
        return free < 0 || free >= buildBytes(device) + MARGIN_BYTES;
    }

    /**
     * The path of a folder picked in Android's picker, which answers with a document of some provider: the device's own
     * storage and its cards name a folder as {@code volume:path}. Empty for any other (a cloud's), a card that is out, and a
     * name with a line break, which game_dir.txt can't hold.
     */
    public static Optional<String> pickedPath(Device device, String provider, String document) {
        int colon = document.indexOf(':');
        if (!PICKER.equals(provider) || colon < 0 || document.contains("\n") || document.contains("\r")) {
            return Optional.empty();
        }
        String volume = document.substring(0, colon);
        String path = document.substring(colon + 1);
        Optional<String> top;
        if (volume.equals("primary")) {
            top = Optional.of(device.sharedStorage());
        } else if (volume.equals("home")) {
            top = Optional.of(device.sharedStorage() + "/Documents");
        } else {
            top = device.cards().stream().filter(c -> c.id().equalsIgnoreCase(volume)).map(Card::folder).findFirst();
        }
        return top.map(t -> path.isEmpty() ? t : t + "/" + path);
    }

    /** Bytes for the Player, as Android's Settings count them (1 GB is 1000 MB), rounded down: "113 GB", "9.4 GB". */
    public static String size(long bytes) {
        long tenths = bytes / 100_000_000L;
        return tenths >= 100 ? tenths / 10 + " GB" : String.format(Locale.ROOT, "%d.%d GB", tenths / 10, tenths % 10);
    }

    /** For a sentence that has what is needed beside what is free: rounded up to whole GB where {@link #size} has whole ones, so that the two never look alike. */
    static String needed(long bytes) {
        return bytes > 10_000_000_000L ? (bytes + 999_999_999L) / 1_000_000_000L + " GB" : sizeRoundedUp(bytes);
    }

    /** The same for what is needed, which must not look like less than it is. */
    public static String sizeRoundedUp(long bytes) {
        return size(bytes + 99_999_999L);
    }
}
