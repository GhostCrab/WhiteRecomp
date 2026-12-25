// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.whiterecomp.android.core.files.Folders;

/**
 * Takes a Mod that the Player picked: tells which it is by what is in it (ModKind.java), checks it, and unpacks it first beside its place
 * and then moves it in, so that one cut off at any moment is never in use and never looks whole; and removes one. Nothing is done beside a
 * game, a Build, a preparing of shaders or an update of the App ({@link Device#busy}); the App's parts that start those look at the
 * running import the other way round.
 */
public final class ModImport {
    /** The App, as an import needs it. */
    public interface Device {
        /** Why nothing may be imported or removed now, in a sentence for the Player; null when nothing is in the way. */
        String busy();

        /** The free bytes where {@code folder} is or would be; -1 when Android doesn't say. */
        long freeBytes(Path folder);

        /** The Player cancelled it, or the service ends. */
        boolean stopped();

        /** The battery is low, and no charger is plugged in. */
        boolean batteryLow();

        /** A wait of a second, while it is. */
        void pause();
    }

    /** How far an import is, in bytes written. */
    public interface Progress {
        void at(long done, long of);
    }

    /** It was cancelled: nothing of it is left. */
    public static final class Stopped extends IOException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * What was picked, told.
     *
     * @param mod its name, as the Mods page has it
     * @param folder its folder's name among the Mods' (ModFolders.java)
     * @param bytes what it takes in space, and no more is written
     */
    public record Found(String mod, String folder, long bytes, ModKind kind) {}

    /** Every kind that can be told. A Mod that comes from a file adds its line here. */
    static final List<ModKind> KINDS;

    static {
        List<ModKind> kinds = new ArrayList<>();
        kinds.add(new TranslationKind()); // (first: its translation.txt says what it is, whatever its files are)
        kinds.add(new ButtonIconsKind());
        Collections.addAll(kinds, LaterMods.ALL);
        KINDS = Collections.unmodifiableList(kinds);
    }

    /** Left free by an import: what the game and Android need to go on. */
    private static final long MARGIN_BYTES = 256_000_000L;
    private static final String NEW = ".new", OLD = ".old";

    private final ModFolders folders;
    private final Device device;

    public ModImport(ModFolders folders, Device device) {
        this.folders = folders;
        this.device = device;
    }

    public Found look(ModSource source) throws IOException {
        for (ModKind kind : KINDS) {
            Found found = kind.look(source);
            if (found != null) return found;
        }
        throw new ModRefused("That isn't a mod that WhiteRecomp knows. Pick the file as you got it from Nexus, or the folder you unpacked it into.");
    }

    /** The free bytes where the next import goes; -1 when that isn't known. */
    public long freeBytes() throws IOException {
        return device.freeBytes(folders.into(""));
    }

    /**
     * Takes what was found. A Mod that is there already stays until the new one is whole.
     *
     * @throws ModRefused with what is in the way or wrong, for the Player
     * @throws Stopped when it was cancelled
     */
    public void add(ModSource source, Found found, Progress progress) throws IOException {
        notBusy();
        Path place = folders.into(found.folder());
        Path fresh = place.resolveSibling(place.getFileName() + NEW), old = place.resolveSibling(place.getFileName() + OLD);
        sweep();
        long free = device.freeBytes(place);
        if (free >= 0 && free < found.bytes() + MARGIN_BYTES) {
            throw new ModRefused("Not enough room: it needs " + StorageChoice.sizeRoundedUp(found.bytes() + MARGIN_BYTES) + " free, and there are "
                    + StorageChoice.size(free) + ".");
        }
        boolean whole = false;
        try {
            check();
            Files.createDirectories(fresh);
            found.kind().unpack(source, new ModStaging(fresh, found.bytes(), this::check, progress));
            check();
            notBusy();
            if (Files.isDirectory(place)) Files.move(place, old, StandardCopyOption.ATOMIC_MOVE);
            Files.move(fresh, place, StandardCopyOption.ATOMIC_MOVE);
            whole = true;
        } finally {
            if (!whole) {
                delete(fresh);
                if (!Files.exists(place) && Files.isDirectory(old)) Files.move(old, place, StandardCopyOption.ATOMIC_MOVE);
            }
        }
        // (one on another storage, from before the game moved, would be found first by no one, and only take room)
        for (Path other : folders.all()) {
            Path there = other.resolve(found.folder());
            if (!there.equals(place)) delete(there);
        }
        delete(old);
    }

    /** Removes a Mod from every storage. Renamed first, so that one cut off leaves no half of it that looks like the Mod. */
    public void remove(String folder) throws IOException {
        notBusy();
        for (Path place : folders.all()) {
            Path there = place.resolve(folder), old = place.resolve(folder + OLD);
            delete(old);
            if (Files.isDirectory(there)) Files.move(there, old, StandardCopyOption.ATOMIC_MOVE);
            delete(old);
            delete(place.resolve(folder + NEW));
        }
    }

    /** What an import that was killed left behind goes. Never while one runs. */
    public void sweep() throws IOException {
        List<Path> places = new ArrayList<>(folders.all());
        for (Path place : folders.all()) places.add(place.resolve(Translations.FOLDER)); // (the packs have a folder of their own)
        for (Path place : places) {
            if (!Files.isDirectory(place)) continue;
            List<Path> left = new ArrayList<>();
            try (java.nio.file.DirectoryStream<Path> in = Files.newDirectoryStream(place, "*.{new,old}")) {
                in.forEach(left::add);
            }
            for (Path path : left) {
                // (killed between the two renames of an import again: the one that was there is still whole)
                String name = path.getFileName().toString();
                Path was = place.resolve(name.substring(0, name.length() - OLD.length()));
                if (name.endsWith(OLD) && !Files.exists(was)) Files.move(path, was, StandardCopyOption.ATOMIC_MOVE);
                else delete(path);
            }
        }
    }

    private void check() throws IOException {
        if (device.stopped()) throw new Stopped();
        while (device.batteryLow()) {
            device.pause();
            if (device.stopped()) throw new Stopped();
        }
    }

    private void notBusy() throws ModRefused {
        String why = device.busy();
        if (why != null) throw new ModRefused(why);
    }

    private static void delete(Path path) throws IOException {
        if (Files.exists(path)) Folders.delete(path);
    }

    /** A size for the Player, small ones too: "0.3 MB", "430 MB", "8.1 GB"; never less than it is. */
    public static String size(long bytes) {
        if (bytes >= 1_000_000_000L) return StorageChoice.sizeRoundedUp(bytes);
        long tenths = (bytes + 99_999) / 100_000;
        return tenths < 100 ? tenths / 10 + "." + tenths % 10 + " MB" : (bytes + 999_999) / 1_000_000 + " MB";
    }

    /** Which of the work that shuts an import out is going on; null when none. Each with its sentence, the game first. */
    public static String inTheWay(boolean game, boolean build, boolean shaders, boolean update, boolean files, boolean mod, boolean making) {
        return game ? "Mods are added and removed while no game runs. Quit the game first."
                : build ? "A Build is running. Add or remove Mods after it."
                : shaders ? "Shaders are being prepared. Add or remove Mods after that."
                : update ? "An update of WhiteRecomp is being installed. Add or remove Mods after it."
                : files ? "The game's files are being moved or downloaded. Add or remove Mods after that."
                : mod ? "A Mod is being added. Wait for it to finish."
                : making ? "The Mods' files are being made. Add or remove Mods after that."
                : null;
    }
}
