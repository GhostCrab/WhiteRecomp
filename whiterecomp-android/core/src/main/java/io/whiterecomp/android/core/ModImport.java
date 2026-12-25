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

        /** The game's folder, whose files a Mod may be held against; null while there is none. */
        default Path game() {
            return null;
        }

        /** Whether a picked folder is moved where Android can rename it into the Mods' place, so that it isn't there a second time. */
        default boolean moves() {
            return false;
        }

        /** False where a rename from the one to the other can't work whatever is tried: a test's two storages, which are one disk. */
        default boolean oneStorage(Path from, Path to) {
            return true;
        }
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
     * @param version what its files are, for one that a broken-off import goes on with; null for one that starts anew
     * @param there how many of the bytes such an import has whole already
     * @param about what there is to say of it beyond its name, such as the characters in it; empty for nothing
     * @param moves the folder that was picked is renamed into its place: nothing is copied, and no room is needed
     * @param at where it goes, on whichever storage; null for a Mod that goes to the game's storage whatever its size
     * @param beside the Mod whose storage it has to share, by name; null when the storage is free to choose
     */
    public record Found(String mod, String folder, long bytes, ModKind kind, String version, long there, String about, boolean moves, Path at,
            String beside) {
        Found(String mod, String folder, long bytes, ModKind kind, String version, long there, String about) {
            this(mod, folder, bytes, kind, version, there, about, false, null, null);
        }

        Found(String mod, String folder, long bytes, ModKind kind) {
            this(mod, folder, bytes, kind, null, 0);
        }

        Found(String mod, String folder, long bytes, ModKind kind, String version, long there) {
            this(mod, folder, bytes, kind, version, there, "");
        }
    }

    /** Every kind that can be told. A Mod that comes from a file adds its line here. */
    static final List<ModKind> KINDS;

    static {
        List<ModKind> kinds = new ArrayList<>();
        kinds.add(new TranslationKind()); // (first: its translation.txt says what it is, whatever its files are)
        kinds.add(new ButtonIconsKind());
        kinds.add(new HdTexturesKind()); // (before HD Fonts: its folder may hold that one's too)
        kinds.add(new HdFontsKind());
        kinds.add(new ModelsKind(CharacterModels.Kind.HD_MODELS)); // (first: it takes Body Sculpting's too from a folder of both)
        kinds.add(new ModelsKind(CharacterModels.Kind.SCULPT));
        Collections.addAll(kinds, LaterMods.ALL);
        KINDS = Collections.unmodifiableList(kinds);
    }

    /** Left free by an import: what the game and Android need to go on. */
    static final long MARGIN_BYTES = 256_000_000L;
    static final String NEW = ".new", OLD = ".old";
    /** In a Mod that can be gone on with, written last before it is moved into place: how large it is. */
    static final String MARKER = ".whiterecomp";

    /** Held by an add, a removal and a sweep, on whatever thread: each takes what the others leave beside a Mod's place. */
    private static final Object FILES = new Object();

    private final ModFolders folders;
    private final Device device;
    long partEvery = 256L << 20; // (the tests take less)

    public ModImport(ModFolders folders, Device device) {
        this.folders = folders;
        this.device = device;
    }

    public Found look(ModSource source) throws IOException {
        for (ModKind kind : KINDS) {
            Found found = kind.look(source);
            if (found == null) continue;
            found.kind().check(source, device);
            if (found.version() == null || folders.all().isEmpty()) return found;
            return placed(source, found);
        }
        throw new ModRefused("That isn't a mod that WhiteRecomp knows. Pick the file as you got it from Nexus, or the folder you unpacked it into.");
    }

    /** The free bytes where the next import goes; -1 when that isn't known. */
    public long freeBytes() throws IOException {
        return device.freeBytes(folders.into(""));
    }

    /** The free bytes where {@code found} goes; -1 when that isn't known. */
    public long freeBytes(Found found) throws IOException {
        return device.freeBytes(place(found));
    }

    private Path place(Found found) throws IOException {
        return found.at() != null ? found.at() : folders.into(found.folder());
    }

    /**
     * Where it goes. A Mod goes to the storage where the game is. HD Textures, which may not fit there, go to the first storage that has
     * the room; and since the Runtime reads them and HD Fonts and GUI from one folder, each of the two follows the other to the storage
     * it is on. An import that broke off goes on where its part is.
     */
    private Found placed(ModSource source, Found found) throws IOException {
        List<Path> places = folders.all();
        boolean textures = found.folder().equals(HdTextures.FOLDER), fonts = found.folder().equals(HdFonts.FOLDER);
        // (textures that bring the fonts along take the place of the ones that are there)
        Path shared = textures && !found.kind().replaces(source).isEmpty() ? null : otherPart(found.folder());
        String beside = shared == null ? null : textures ? "HD Fonts and GUI" : "HD Textures";
        List<Path> candidates = shared != null ? Collections.singletonList(shared) : textures ? places : places.subList(0, 1);
        Path from = device.moves() ? found.kind().movable(source) : null;
        Path at = null;
        long there = 0, mostFree = -1;
        boolean moves = false, fits = false;
        for (Path storage : candidates) {
            Path target = storage.resolve(found.folder());
            long part = ModStaging.there(target.resolveSibling(target.getFileName() + NEW), found.version());
            boolean renamed = from != null && device.oneStorage(from, target) && renames(from, target.getParent());
            long free = device.freeBytes(target);
            boolean room = renamed || free < 0 || free >= found.bytes() - part + MARGIN_BYTES;
            // (the first with room; a later one only when more of it is there already. With none, the one with most free is named)
            if (room ? !fits || part > there : !fits && (at == null || free > mostFree)) {
                at = target;
                there = part;
                moves = renamed;
                fits = room;
                mostFree = free;
            }
        }
        return new Found(found.mod(), found.folder(), found.bytes(), found.kind(), found.version(), there, found.about(), moves, at, beside);
    }

    /** The storage that the other of HD Textures and HD Fonts and GUI lies on, which this one has to share; null when it isn't there. */
    private Path otherPart(String folder) {
        boolean textures = folder.equals(HdTextures.FOLDER);
        if (!textures && !folder.equals(HdFonts.FOLDER)) return null;
        String other = textures ? HdFonts.FOLDER : HdTextures.FOLDER;
        for (Path storage : folders.all()) {
            if (Files.isRegularFile(storage.resolve(other).resolve(MARKER))
                    || textures && Files.isRegularFile(storage.resolve(other + ".aside").resolve(MARKER))) {
                return storage;
            }
        }
        return null;
    }

    /** How much of an import is on a storage already. */
    interface Here {
        long bytes(Path storage) throws IOException;
    }

    /** A storage for HD Textures that a PC sends: whether it has the room, and the Mod that it has to share it with, or null. */
    record Room(Path storage, boolean fits, String beside) {}

    /**
     * Where HD Textures that are yet to come from a PC are received, to be moved from there into their place: by the same rule as
     * an import of a folder ({@link #placed}), so that they land where the import would have put them.
     *
     * @param fonts whether they bring HD Fonts and GUI
     */
    Room roomForReceived(long bytes, boolean fonts, Here here) throws IOException {
        Path shared = fonts ? null : otherPart(HdTextures.FOLDER);
        String beside = shared == null ? null : "HD Fonts and GUI";
        List<Path> places = folders.all();
        if (places.isEmpty()) throw new ModRefused("This device's storage can't be reached now.");
        Room best = null;
        long there = 0, mostFree = -1;
        for (Path storage : shared != null ? Collections.singletonList(shared) : places) {
            long part = here.bytes(storage), free = device.freeBytes(storage.resolve(HdTextures.FOLDER));
            boolean fits = free < 0 || free >= bytes - part + MARGIN_BYTES;
            if (fits ? best == null || !best.fits() || part > there : best == null || !best.fits() && free > mostFree) {
                best = new Room(storage, fits, beside);
                there = part;
                mostFree = free;
            }
        }
        return best;
    }

    /** What the question before an import says when it doesn't go to the game's storage; null when it does. */
    public String elsewhere(Found found) {
        List<Path> places = folders.all();
        if (found.at() == null || places.isEmpty() || found.at().startsWith(places.get(0))) return null;
        String storage = ModFolders.called(found.at());
        if (found.beside() != null) return "It goes beside " + found.beside() + ", on " + storage + ".";
        return "The storage where the game is hasn't the room, so it goes to " + storage + " and is used from there.";
    }

    /** Why there isn't the space for it, in a sentence for the Player; null when there is. What is there already counts. */
    public String tooLittleSpace(Found found) throws IOException {
        return tooLittleSpace(found, found.there());
    }

    private String tooLittleSpace(Found found, long there) throws IOException {
        if (found.moves()) return null;
        long needed = found.bytes() - there + MARGIN_BYTES, free = device.freeBytes(place(found));
        if (free < 0 || free >= needed) return null;
        String sizes = size(needed) + " needed, " + freeSize(free) + " free";
        if (found.beside() != null) {
            return found.mod() + " and " + found.beside() + " have to lie on the same storage, and " + ModFolders.called(place(found))
                    + " hasn't the room: " + sizes + ". Remove " + found.beside() + " first, add " + found.mod() + ", then add "
                    + found.beside() + " again.";
        }
        String where = found.folder().equals(HdTextures.FOLDER) && folders.all().size() > 1 ? " on either storage" : "";
        return "Not enough room for " + found.mod() + where + ": " + sizes + ". Free some first, then add it again.";
    }

    /** Whether a folder in {@code from} can be renamed into {@code to}: tried with an empty one, since Android tells no other way. */
    private static boolean renames(Path from, Path to) {
        Path probe = from.resolve(".whiterecomp-probe"), there = to.resolve(".whiterecomp-probe");
        List<Path> made = new ArrayList<>();
        for (Path folder = to; folder != null && !Files.exists(folder); folder = folder.getParent()) made.add(folder);
        try {
            Files.createDirectories(to);
            Files.createDirectories(probe);
            try {
                Folders.move(probe, there);
                return true;
            } finally {
                Files.deleteIfExists(probe);
                Files.deleteIfExists(there);
            }
        } catch (IOException e) {
            return false; // (another volume, or a folder that can't be written)
        } finally {
            for (Path folder : made) folder.toFile().delete();
        }
    }

    /**
     * Renames the folder into the Mod's place, in one step: before it the Player's folder is as it was, after it the Mod is whole.
     * False, with nothing moved, where Android refuses.
     */
    private boolean moveIn(ModSource source, Found found, Path from, Path place) throws IOException {
        Path old = place.resolveSibling(place.getFileName() + OLD);
        Files.createDirectories(place.getParent());
        found.kind().record(source, from);
        Files.write(from.resolve(MARKER), ("bytes=" + found.bytes() + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        notBusy();
        found.kind().gather(folders);
        if (Files.isDirectory(place)) Folders.move(place, old);
        try {
            Folders.move(from, place);
        } catch (IOException e) {
            if (Files.isDirectory(old)) Folders.move(old, place);
            for (String record : found.kind().records()) Folders.deleteFile(from.resolve(record));
            return false;
        }
        return true;
    }

    /**
     * Takes what was found. A Mod that is there already stays until the new one is whole.
     *
     * @throws ModRefused with what is in the way or wrong, for the Player
     * @return what was found, {@link Found#moves} saying whether the folder was moved and {@link Found#at} where it is now
     * @throws Stopped when it was cancelled
     */
    public Found add(ModSource source, Found found, Progress progress) throws IOException {
        synchronized (FILES) {
            return added(source, found, progress);
        }
    }

    private Found added(ModSource source, Found found, Progress progress) throws IOException {
        notBusy();
        List<String> replaced = found.kind().replaces(source); // (asked before the folder may be moved away)
        if (found.version() != null) found = placed(source, found);
        Path place = place(found);
        String name = place.getFileName().toString();
        Path fresh = place.resolveSibling(name + NEW), old = place.resolveSibling(name + OLD);
        sweep();
        // (killed between the two renames of an import again: the one that was there is still whole)
        if (Files.isDirectory(old) && !Files.exists(place)) Folders.move(old, place);
        Folders.discard(old);
        Path from = found.moves() ? found.kind().movable(source) : null;
        if (from != null && moveIn(source, found, from, place)) {
            delete(fresh); // (what a copy had begun)
            replace(found, place, replaced);
            progress.at(found.bytes(), found.bytes());
            return found;
        }
        found = new Found(found.mod(), found.folder(), found.bytes(), found.kind(), found.version(), found.there(), found.about(), false, place,
                found.beside());
        long there = found.version() == null ? 0 : ModStaging.there(fresh, found.version());
        String tooLittle = tooLittleSpace(found, there);
        if (tooLittle != null) throw new ModRefused(tooLittle);
        boolean whole = false;
        try {
            check();
            ModStaging staging;
            if (found.version() == null) {
                delete(fresh);
                Files.createDirectories(fresh);
                staging = new ModStaging(fresh, found.bytes(), this::check, progress);
            } else {
                Files.createDirectories(place.getParent());
                staging = ModStaging.resuming(fresh, found.version(), found.bytes(), this::check, progress);
                staging.partEvery = partEvery;
            }
            found.kind().unpack(source, staging);
            check();
            notBusy();
            if (found.version() != null) Files.write(fresh.resolve(MARKER), ("bytes=" + found.bytes() + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            found.kind().gather(folders);
            if (Files.isDirectory(place)) Folders.move(place, old);
            Folders.move(fresh, place);
            whole = true;
            // (only now: up to the move, what is unpacked can be gone on with)
            if (found.version() != null) Folders.deleteFile(place.resolve(ModStaging.RECORD));
        } finally {
            if (!whole) {
                // (what is whole stays for the next time, beside the place and never in it)
                if (found.version() == null) delete(fresh);
                if (!Files.exists(place) && Files.isDirectory(old)) Folders.move(old, place);
            }
        }
        replace(found, place, replaced);
        return found;
    }

    /** The new one is in place: the one it replaces goes. */
    private void replace(Found found, Path place, List<String> replaced) throws IOException {
        for (Path other : folders.all()) {
            if (place.startsWith(other)) continue;
            for (String folder : replaced) Folders.discard(other.resolve(folder));
        }
        // (one on another storage, from before the game moved, would be found first by no one, and only take room)
        for (Path other : folders.all()) {
            Path elsewhere = other.resolve(found.folder());
            if (!elsewhere.equals(place)) Folders.discard(elsewhere);
        }
        Folders.discard(place.resolveSibling(place.getFileName() + OLD));
    }

    /**
     * Removes a Mod from every storage. Everything of it is renamed first and deleted after ({@link Folders#discard}), so that
     * one cut off leaves the Mod as it was or no Mod, never a half of it under a name that is looked for.
     */
    public void remove(String folder) throws IOException {
        synchronized (FILES) {
            removed(folder);
        }
    }

    private void removed(String folder) throws IOException {
        notBusy();
        if (folder.equals(HdTextures.FOLDER)) HdTextures.gather(folders);
        List<Path> places = new ArrayList<>(folders.all()), gone = new ArrayList<>();
        Collections.reverse(places); // (the game's storage last: its copy is the one that is used)
        // (the names that another stands in for go before the folder's own: none of them is then taken for it)
        List<String> names = new ArrayList<>(Arrays.asList(OLD, NEW));
        if (folder.equals(HdFonts.FOLDER)) names.add(".aside");
        names.add("");
        for (Path place : places) {
            for (String name : names) {
                Path renamed = Folders.renameGone(place.resolve(folder + name));
                if (renamed != null) gone.add(renamed);
            }
        }
        for (Path path : gone) Folders.delete(path);
        for (Path place : places) {
            // (a folder that several Mods share, once nothing is in it)
            Path shared = place.resolve(folder).getParent();
            if (!shared.equals(place) && Files.isDirectory(shared)) {
                try (java.nio.file.DirectoryStream<Path> in = Files.newDirectoryStream(shared)) {
                    if (!in.iterator().hasNext()) Folders.deleteFile(shared);
                }
            }
        }
    }

    /**
     * What an add or a removal that was killed left behind: the old one of a replacing comes back where the new one isn't in
     * place, and everything that was to go, goes. Looked at before an add, and as the App starts and the Mods page opens (app/DeviceMods).
     * A part that the next add of the same file goes on from stays. Never while an add or a removal runs.
     */
    public void sweep() throws IOException {
        synchronized (FILES) {
            swept();
        }
    }

    private void swept() throws IOException {
        List<Path> places = new ArrayList<>(folders.all());
        for (Path place : folders.all()) { // (the packs and the HD Mods have folders of their own)
            places.add(place.resolve(Translations.FOLDER));
            places.add(place.resolve(HdTextures.FOLDER).getParent());
        }
        for (Path place : places) {
            if (!Files.isDirectory(place)) continue;
            List<Path> left = new ArrayList<>();
            try (java.nio.file.DirectoryStream<Path> in = Files.newDirectoryStream(place, "*.{new,old,gone}")) {
                in.forEach(left::add);
            }
            for (Path path : left) {
                String name = path.getFileName().toString();
                if (name.endsWith(NEW)) {
                    if (!Files.isRegularFile(path.resolve(ModStaging.RECORD))) Folders.delete(path);
                } else if (name.endsWith(OLD)) {
                    // (killed between the two renames of an import again: the one that was there is still whole)
                    Path was = place.resolve(name.substring(0, name.length() - OLD.length()));
                    if (Files.exists(was)) Folders.discard(path);
                    else Folders.move(path, was);
                } else {
                    Folders.delete(path);
                }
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

    /** The room that is free, for a sentence that also says a Mod's {@link #size}; never more than there is. */
    public static String freeSize(long bytes) {
        return bytes >= 1_000_000_000L ? gigabytes(bytes / 100_000_000L) : bytes / 1_000_000 + " MB";
    }

    private static String gigabytes(long tenths) {
        return tenths / 10 + "." + tenths % 10 + " GB";
    }

    /** A size for the Player, small ones too: "0.3 MB", "430 MB", "8.1 GB"; never less than it is. */
    public static String size(long bytes) {
        if (bytes >= 1_000_000_000L) {
            long tenths = (bytes + 99_999_999) / 100_000_000; // (with its tenth above 10 GB, too: 12.47 as "12 GB" would be less than it is)
            return tenths / 10 + "." + tenths % 10 + " GB";
        }
        long tenths = (bytes + 99_999) / 100_000;
        return tenths < 100 ? tenths / 10 + "." + tenths % 10 + " MB" : (bytes + 999_999) / 1_000_000 + " MB";
    }
}
