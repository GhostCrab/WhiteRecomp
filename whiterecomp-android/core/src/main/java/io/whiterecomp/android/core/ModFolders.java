// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Where the files of imported Mods lie: a folder {@code Mods} in the App's own folder on a storage of the device, which needs no
 * permission and goes with the App. A Mod is put on the storage where the game is, since the large ones are to be used from there; one that
 * lies on another storage is used where it is, after the game moved, or because HD Textures had no room beside it (ModImport).
 */
public final class ModFolders {
    static final String NAME = "Mods";

    private final List<Path> places;

    /** @param places the first is where the next import goes; none while the storage can't be reached */
    public ModFolders(List<Path> places) {
        this.places = places;
    }

    /**
     * The places, the game's storage first.
     *
     * @param gameFolder the game's folder, empty while there is none
     * @param appFolders the App's own folder on each storage that is in, the device's own first
     */
    public static List<Path> places(String gameFolder, List<String> appFolders) {
        List<Path> places = new ArrayList<>();
        for (String folder : appFolders) {
            Path place = Paths.get(folder, NAME);
            if (!gameFolder.isEmpty() && volume(folder).equals(volume(gameFolder))) places.add(0, place);
            else places.add(place);
        }
        return places;
    }

    /** {@code /storage/emulated/0} or a card's {@code /storage/1234-ABCD}. */
    private static String volume(String path) {
        String[] parts = path.split("/");
        int length = parts.length > 3 && parts[2].equals("emulated") ? 4 : Math.min(parts.length, 3);
        return String.join("/", java.util.Arrays.copyOf(parts, length));
    }

    List<Path> all() {
        return places;
    }

    /** Where {@code name} is to be put. */
    Path into(String name) throws ModRefused {
        if (places.isEmpty()) throw new ModRefused("This device's storage can't be reached now.");
        return places.get(0).resolve(name);
    }

    /** The bytes that an unfinished import of {@code name} holds whole. */
    long part(String name) throws java.io.IOException {
        long most = 0;
        for (Path place : places) most = Math.max(most, ModStaging.bytesRecorded(place.resolve(name + ModImport.NEW)));
        return most;
    }

    /** The storage that {@code path} is on, as the Player calls it. */
    static String called(Path path) {
        for (Path part : path) if (part.toString().equals("emulated")) return "this device's own storage";
        return "the SD card";
    }

    /** Where the Mod of that folder was put when it was added: kept in the Mods' record. */
    static String atKey(String folder) {
        return "at." + folder;
    }

    /** The storage a Mod was put on that can't be reached now, as the Player calls it; empty while it can, or nothing was put anywhere. */
    Optional<String> away(Mods.Store store, String folder) throws java.io.IOException {
        String at = new RuntimeConfig(store.read()).get(atKey(folder));
        if (at == null) return Optional.empty();
        Path was = java.nio.file.Paths.get(at.trim());
        return places.stream().anyMatch(was::startsWith) ? Optional.empty() : Optional.of(called(was));
    }

    /** The folder of that name, on whichever storage it is. */
    public Optional<Path> find(String name) {
        return places.stream().map(place -> place.resolve(name)).filter(Files::isDirectory).findFirst();
    }
}
