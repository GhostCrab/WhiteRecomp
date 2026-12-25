// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Backups: makes, lists, names and deletes them. Each is one file that says everything about itself (BackupFile). Restoring one
 * replaces a Save, so CloudSync does that, which also knows whether a game runs.
 *
 * <p>They lie in a folder on the device's shared storage that outlives an uninstall ({@link Lasting}). Where there is none, or it can't
 * be written to, new ones go into the App's own folder, and move from there by {@link #bringAlong} once it can. After a new
 * installation Android may not show the App what the earlier one has put into the lasting folder: then {@link #earlier} says so, and
 * {@link #bringIn} takes them in again through a folder that the Player has picked.
 *
 * <p>The Player's, a Conflict's, those made before the Randomizer and imported ones stay until the Player deletes them, and so does every one with a name. Of the others
 * that the App made before it replaced a Save, the newest {@link #APPS_KEPT} of each Save stay, and the one with the longest play time.
 * The same bytes for the same Save aren't kept twice.
 *
 * <p>Two older kinds of copy are listed too, bare Saves that only their file's name says something about, like
 * {@code ff13-02.dat.steam-20261223-101500}: those the Runtime puts aside, here or in the Shared save folder, which stay in its own
 * folder beside the game's Saves (docs/upstream-touchpoints.md); and those the App itself put aside before it had Backups, until
 * {@link #bringAlong} has made Backups of them.
 *
 * <p>To a folder of the Player's and back they go through BackupExchange.
 */
public final class SaveBackups {
    /** Why it was made. */
    public enum Why {
        /** The Player pressed "Back up". */
        PLAYER,
        /** It had changed on its side, and the other side's was taken. */
        CONFLICT,
        /** The App made it before it replaced a Save. */
        APP,
        /** It came from a folder of the Player's, without a reason of its own. */
        IMPORTED,
        /** Put aside by the Runtime. */
        GAME,
        /** The App made it before the Randomizer was changed, which makes Saves of another game. */
        RANDOMIZER
    }

    /** @param description of the Save in it */
    public record Backup(Path file, BackupFile about, SaveDescription description) {
        /** The name that the Save had, and gets back. */
        public String save() {
            return about.save();
        }

        public Why why() {
            return about.why();
        }

        /** Whether only the Player deletes it. */
        public boolean stays() {
            return about.stays();
        }

        /** Whether it can be given a name: the Runtime's copies have no place for one, until they were exported and imported. */
        public boolean takesName() {
            return why() != Why.GAME || labelled();
        }

        private boolean labelled() {
            return !about.sha1().isEmpty();
        }
    }

    /**
     * The folder that stays when the App is uninstalled. An App may write there without a permission, but files of an earlier installation
     * aren't its own any more, and Android leaves them out of a listing without a word (docs/android-constraints.md).
     *
     * @param shows whether Android shows the App a file there that it lists. True on any device, but for a try that has to pretend
     */
    public record Lasting(Path folder, Predicate<Path> shows) {}

    static final int APPS_KEPT = 10;

    private static final String ENDING = ".backup";
    private static final String UNFINISHED = ".part";
    /** In the App's own folder, which goes with the App: what this installation found in the lasting one before it wrote there. */
    private static final String FOUND = "found-at-first.txt";
    private static final String EARLIER = "files that Android doesn't show\n";
    private static final String NONE = "nothing to bring in\n";
    private static final Pattern BARE = Pattern.compile("(ff13-[0-9]{2}\\.dat)\\.([a-z]+)-([0-9]{8}-[0-9]{6})", Pattern.CASE_INSENSITIVE);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path inApp;
    private final Lasting lasting;
    private final Path saves;
    private final Path runtimes;
    private final LongSupplier now;
    /** Where new ones go; null until it was tried. */
    private volatile Path place;
    private final Dates dates;

    /** When a Save of the game's was written, which its file doesn't always say: one from Steam has the time it came here. */
    interface Dates {
        long writtenAt(String save, byte[] bytes, long fileTime);
    }

    /**
     * @param inApp in the App's own folder; made when something goes there
     * @param lasting null where Android has no such folder for an App
     * @param saves the game's own save folder, which is only read here
     */
    SaveBackups(Path inApp, Lasting lasting, Path saves, LongSupplier now, Dates dates) {
        this.inApp = inApp;
        this.lasting = lasting;
        this.place = lasting == null ? inApp : null;
        this.saves = saves;
        this.runtimes = saves.resolveSibling(saves.getFileName() + "_cloud_backup");
        this.now = now;
        this.dates = dates;
    }

    // ---- what there is

    /** All of them, the newest first. */
    public List<Backup> list() throws IOException {
        List<Backup> found = own();
        for (Path p : Folders.list(runtimes, "")) add(found, p, true);
        found.sort(Comparator.comparingLong((Backup b) -> b.about().madeAt()).reversed().thenComparing(Backup::save).thenComparing(Backup::file));
        return found;
    }

    /** The newest {@code most} of them, and besides those every one that stays: these may be missed. */
    public List<Backup> newest(int most) throws IOException {
        List<Backup> newest = new ArrayList<>();
        int others = 0;
        for (Backup b : list()) {
            if (b.stays() || others++ < most) newest.add(b);
        }
        return newest;
    }

    private List<Backup> own() throws IOException {
        List<Backup> found = new ArrayList<>();
        for (Path p : Folders.list(inApp, "")) add(found, p, false);
        found.addAll(lasting());
        return found;
    }

    /** Those in the lasting folder that Android lets the App read. */
    private List<Backup> lasting() {
        List<Backup> found = new ArrayList<>();
        for (Path p : inLasting("")) {
            try {
                add(found, p, false);
            } catch (IOException e) {
                // (shown, but not to be read)
            }
        }
        return found;
    }

    private List<Path> inLasting(String ending) {
        List<Path> shown = new ArrayList<>();
        if (lasting == null) return shown;
        try {
            for (Path p : Folders.list(lasting.folder(), ending)) {
                if (lasting.shows().test(p)) shown.add(p);
            }
        } catch (IOException e) {
            // (a folder that can't be read hides only what is in it: those in the App's own are still listed)
        }
        return shown;
    }

    private static void add(List<Backup> found, Path file, boolean runtimes) throws IOException {
        String name = file.getFileName().toString();
        try {
            BackupFile about = !runtimes && name.endsWith(ENDING) ? BackupFile.read(file) : bare(file, name, runtimes);
            if (about != null) found.add(new Backup(file, about, Save.described(file)));
        } catch (NoSuchFileException e) {
            // (deleted since the folder was read)
        }
    }

    /** What a copy without a label says; null when it is none. */
    private static BackupFile bare(Path file, String name, boolean runtimes) throws IOException {
        Matcher parts = BARE.matcher(name);
        if (!parts.matches() || Files.size(file) != Save.BYTES) return null;
        Why why;
        switch (runtimes ? "" : parts.group(2).toLowerCase(Locale.ROOT)) {
            case "": why = Why.GAME; break;
            // (it was this device's or Steam's, and had lost to the other)
            case "here":
            case "steam": why = Why.CONFLICT; break;
            // (it was in step on both sides, before one of them changed)
            case "both": why = Why.APP; break;
            default: return null;
        }
        try {
            return new BackupFile(parts.group(1).toLowerCase(Locale.ROOT), why, stamp().parse(parts.group(3)).getTime(), 0, "", 0, "");
        } catch (ParseException e) {
            return null;
        }
    }

    // ---- made

    /**
     * Of the game's Save with that name, as it is now. When there is one of it already that stays, it is that one.
     *
     * @throws IOException also when that Save isn't there or isn't whole
     */
    public synchronized Backup make(String save) throws IOException {
        Path file = Files.isDirectory(saves) ? Save.files(saves).get(save) : null;
        if (file == null) throw new NoSuchFileException(save);
        long fileTime = Files.getLastModifiedTime(file).toMillis(); // (before its bytes: the game may write it in between)
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length != Save.BYTES) throw new IOException(save + " isn't a whole save");
        return keep(Why.PLAYER, save, bytes, dates.writtenAt(save, bytes, fileTime));
    }

    /** Of each of the game's Saves. When one can't be made, those before it stay. */
    public synchronized List<Backup> makeOfAll() throws IOException {
        List<Backup> made = new ArrayList<>();
        for (Save s : Save.in(saves)) made.add(make(s.name()));
        return made;
    }

    /**
     * Returns only once those bytes are whole on the storage; whatever replaces a Save calls this first, and {@link #thinOut} after.
     *
     * @param writtenAt when that Save was written; 0 when nobody knows
     */
    synchronized Backup keep(Why why, String save, byte[] bytes, long writtenAt) throws IOException {
        return keep(BackupFile.of(save, why, now.getAsLong(), writtenAt, "", bytes), bytes, null);
    }

    /** For a plain Save file of a folder of the Player's: what its Backup is to say. */
    BackupFile imported(String save, long writtenAt, byte[] bytes) {
        return BackupFile.of(save, Why.IMPORTED, now.getAsLong(), writtenAt, "", bytes);
    }

    /** One from a folder of the Player's, as it says it was made (BackupExchange). It stays, whatever the reason was. */
    synchronized Backup takeIn(BackupFile about, byte[] bytes) throws IOException {
        return keep(about.importedAt(now.getAsLong()), bytes, null);
    }

    /** @param instead the file that this one takes the place of, so that it isn't found to be there already; null for none */
    private Backup keep(BackupFile about, byte[] bytes, Path instead) throws IOException {
        if (bytes.length != Save.BYTES) throw new IOException(about.save() + " isn't a whole save");
        Backup same = null;
        for (Backup b : own()) {
            // (its bytes, not what its label says of them: this one is relied on)
            if (!b.file().equals(instead) && b.save().equals(about.save()) && b.about().sha1().equals(about.sha1()) && Arrays.equals(bytes, saveIn(b))) same = b;
        }
        if (same != null && (same.stays() || about.why() == Why.APP && about.importedAt() == 0 && same.about().madeAt() >= about.madeAt())) {
            return same.about().name().isEmpty() && !about.name().isEmpty() ? name(same, about.name()) : same;
        }
        // (a restored Save has a newer time than it was written at, so the earliest one that is known is right)
        long before = same == null ? 0 : same.about().writtenAt();
        long writtenAt = before != 0 && (about.writtenAt() == 0 || before < about.writtenAt()) ? before : about.writtenAt();
        BackupFile label = new BackupFile(about.save(), about.why(), about.madeAt(), writtenAt, about.name(), about.importedAt(), about.sha1());
        Path file = writeNew(fileName(label), label.with(bytes));
        if (same != null) deleteIfItCanBe(same.file());
        return new Backup(file, label, SaveDescription.of(bytes));
    }

    /** For people, who find the number and the date in it: ff13-02-20251223-101500. What tells it from others comes behind it. */
    static String fileName(BackupFile about) {
        return about.save().replace(".dat", "") + "-" + stamp().format(new Date(about.madeAt()));
    }

    /** One that can't be deleted now is there twice, which is no harm. */
    private static void deleteIfItCanBe(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            // (the next time)
        }
    }

    /** For a file in the place of a Save that isn't a whole one: it can be no Backup, but nothing of the game's is thrown away. */
    synchronized void putAside(String save, byte[] bytes) throws IOException {
        if (bytes.length > 0) writeWhole(inApp.resolve(save + ".not-whole-" + stamp().format(new Date(now.getAsLong()))), bytes);
    }

    /**
     * Of those that the App made of that Save by itself, only the newest stay, and the one with the longest play time: a single session
     * of play can make more than those. To be called once the Save has been replaced: what is being restored may be the oldest of them.
     *
     * @param justMade the one of the Save that was replaced, which stays too: by a clock that was ahead before, it is none of the newest. Null
     *     for none
     */
    synchronized void thinOut(String save, Backup justMade) {
        try {
            bringAlong(); // (cut short, it leaves one that is there twice, which would push out another)
            List<Backup> apps = new ArrayList<>();
            for (Backup b : own()) {
                if (b.save().equals(save) && !b.stays()) apps.add(b);
            }
            apps.sort(Comparator.comparingLong((Backup b) -> b.about().madeAt()).reversed());
            // (of several that long the newest)
            Backup longest = apps.stream().filter(b -> b.description().played() >= 0).max(Comparator.comparingLong(b -> b.description().played())).orElse(null);
            for (Backup old : apps.subList(Math.min(apps.size(), APPS_KEPT), apps.size())) {
                // (by its bytes: bringAlong may have given it another file)
                boolean made = justMade != null && old.about().sha1().equals(justMade.about().sha1());
                if (!made && old != longest) deleteIfItCanBe(old.file());
            }
        } catch (IOException e) {
            // (one too many is no harm: the next time)
        }
    }

    // ---- by the Player

    /**
     * The Backup's Save, whole.
     *
     * @throws Damaged when it isn't any more what was put there
     */
    public byte[] read(Backup b) throws IOException {
        byte[] bytes = saveIn(b);
        if (bytes == null) throw new Damaged(b.file().getFileName().toString());
        return bytes;
    }

    static final class Damaged extends IOException {
        Damaged(String file) {
            super(file + " is damaged");
        }
    }

    private static byte[] saveIn(Backup b) throws IOException {
        byte[] all = Files.readAllBytes(b.file());
        if (b.labelled()) return all.length > Save.BYTES ? b.about().saveIn(all) : null;
        return all.length == Save.BYTES ? all : null;
    }

    /**
     * Gives it a name, another one, or with an empty one none.
     *
     * @return the Backup as it is now
     */
    public synchronized Backup name(Backup b, String name) throws IOException {
        if (!b.takesName()) throw new IOException("the Runtime's copies take no name");
        if (!b.labelled()) return name(bringAlong(b), name);
        byte[] bytes = read(b);
        BackupFile named = b.about().named(name);
        writeWhole(b.file(), named.with(bytes));
        return new Backup(b.file(), named, b.description());
    }

    /** Only a Backup can be deleted, never one of the game's Saves. One that is gone already is no error. */
    public synchronized void delete(Backup b) throws IOException {
        Path folder = b.file().getParent();
        if (!inApp.equals(folder) && !isLasting(folder) && !runtimes.equals(folder)) throw new IOException(b.file() + " is no backup");
        Files.deleteIfExists(b.file());
    }

    // ---- where they lie

    /**
     * Whether new ones are deleted with the App at an uninstall: there is no lasting folder, or it couldn't be written to. Before that was
     * tried, by {@link #bringAlong} or the first Backup, it is taken to work.
     */
    public boolean goWithTheApp() {
        return place != null && !isLasting(place);
    }

    public boolean isLasting(Path folder) {
        return lasting != null && lasting.folder().equals(folder);
    }

    /** Tried by doing it, since no question to Android tells for sure. */
    private Path place() {
        if (place == null) place = lastingTakesFiles() ? lasting.folder() : inApp;
        return place;
    }

    private boolean lastingTakesFiles() {
        try {
            lookForEarlier(); // (before there is anything of this installation's)
            Path tried = lasting.folder().resolve("try-" + random() + ENDING + UNFINISHED); // (left behind, it is tidied up as any unfinished one)
            writeWhole(tried, tried.toString().getBytes(StandardCharsets.UTF_8));
            Files.delete(tried);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Makes a Backup of each save that the App has put aside before it had Backups, and moves those that lie in the App's own folder to the
     * lasting one, which is tried anew if it didn't work. Each is deleted only once the new one is whole, so that one cut short anywhere is
     * there twice at worst, and the next time puts that right.
     *
     * @return how many there were
     */
    public synchronized int bringAlong() throws IOException {
        if (lasting != null && goWithTheApp()) place = null;
        place();
        List<Path> unfinished = Folders.list(inApp, ENDING + UNFINISHED);
        unfinished.addAll(Folders.list(inApp, ENDING + UNFINISHED + UNFINISHED));
        unfinished.addAll(inLasting(ENDING + UNFINISHED));
        unfinished.addAll(inLasting(ENDING + UNFINISHED + UNFINISHED));
        for (Path p : unfinished) deleteIfItCanBe(p);
        int brought = 0;
        for (Backup b : own()) {
            if (!Files.exists(b.file())) continue; // (it was the same as one before it, which took its place)
            if (b.labelled() && (goWithTheApp() || !inApp.equals(b.file().getParent()))) continue;
            try {
                bringAlong(b);
                brought++;
            } catch (Damaged e) {
                // (it stays as it is, and is listed)
            }
        }
        return brought;
    }

    private Backup bringAlong(Backup b) throws IOException {
        byte[] bytes = read(b);
        Backup made = keep(b.labelled() ? b.about() : BackupFile.of(b.save(), b.why(), b.about().madeAt(), 0, "", bytes), bytes, b.file());
        deleteIfItCanBe(b.file());
        return made;
    }

    // ---- those of an earlier installation

    /** Whether the lasting folder has files from before the App was installed that Android doesn't show it. */
    public boolean earlier() {
        if (lasting == null) return false;
        try {
            Path found = inApp.resolve(FOUND);
            return Files.exists(found) && new String(Files.readAllBytes(found), StandardCharsets.UTF_8).equals(EARLIER);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Once for each installation, and written down, since the App's own files there make it impossible to tell later. An empty listing
     * doesn't mean an empty folder. But only an empty one can be deleted, whatever Android shows of it, and the folder is made anew with
     * the first file: so a Player who has nothing there is never asked for it.
     */
    private void lookForEarlier() throws IOException {
        Path found = inApp.resolve(FOUND);
        if (Files.exists(found)) return;
        boolean earlier = Files.isDirectory(lasting.folder()) && lasting().isEmpty() && !deletedAsEmpty(lasting.folder());
        writeWhole(found, (earlier ? EARLIER : NONE).getBytes(StandardCharsets.UTF_8));
    }

    private static boolean deletedAsEmpty(Path folder) {
        try {
            Files.delete(folder);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** @param notWhole how many files there only look like Backups; they are left alone */
    public record BroughtIn(int backups, int notWhole) {}

    /**
     * Takes in the Backups of an earlier installation: each becomes a file of this one's, with all it says about itself, and only once that is
     * whole is the old one deleted. Cut short, it is done again with the same folder.
     *
     * @param picked the lasting folder, as the Player's picking it lets the App at it
     * @throws IOException when not all could be; {@link #earlier} still says so then
     */
    public synchronized BroughtIn bringIn(PickedFolder picked) throws IOException {
        bringAlong(); // (what is in the App's own folder counts as being there already, and must not go with the App either)
        int backups = 0;
        int notWhole = 0;
        IOException first = null;
        for (PickedFolder.Document d : picked.files()) {
            if (!d.name().endsWith(ENDING)) continue;
            try {
                if (bringIn(picked, d)) backups++;
                else notWhole++;
            } catch (IOException e) { // (the others may still come)
                if (first == null) first = e;
            }
        }
        if (first != null) throw first;
        writeWhole(inApp.resolve(FOUND), NONE.getBytes(StandardCharsets.UTF_8));
        return new BroughtIn(backups, notWhole);
    }

    /** @return false when it isn't whole */
    private boolean bringIn(PickedFolder picked, PickedFolder.Document d) throws IOException {
        byte[] all = BackupFile.bytes(picked.read(d));
        BackupFile about = BackupFile.read(all);
        byte[] bytes = about == null ? null : about.saveIn(all);
        if (bytes == null) return false;
        Path kept = keep(about, bytes, null).file();
        if (!isLasting(kept.getParent())) throw new IOException("the lasting folder can't be written to"); // (that copy goes with the App)
        // (where Android lets the App see the old one after all, that is the one that was kept)
        if (kept.getFileName().toString().equalsIgnoreCase(d.name())) return true;
        try {
            picked.delete(d);
        } catch (IOException e) {
            // (it takes up room, and nobody sees it)
        }
        return true;
    }

    // ---- files

    /** @param name without what tells it from others */
    private Path writeNew(String name, byte[] bytes) throws IOException {
        Path folder = place();
        try {
            return writeNew(folder, name, bytes);
        } catch (IOException e) {
            if (folder.equals(inApp)) throw e;
            place = inApp; // (until bringAlong tries again)
            return writeNew(inApp, name, bytes);
        }
    }

    private static Path writeNew(Path folder, String name, byte[] bytes) throws IOException {
        Path file;
        do {
            // (the random part: a file of an earlier installation can't be replaced, and may not even be listed)
            file = folder.resolve(name + "-" + random() + ENDING);
        } while (Files.exists(file));
        writeWhole(file, bytes);
        return file;
    }

    private static String random() {
        return String.format(Locale.ROOT, "%08x", RANDOM.nextInt());
    }

    private static void writeWhole(Path file, byte[] bytes) throws IOException {
        // (asked first: Android may refuse to make a folder that is there already)
        if (!Files.isDirectory(file.getParent())) Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + UNFINISHED);
        try {
            write(part, bytes);
            if (!Arrays.equals(bytes, Files.readAllBytes(part))) throw new IOException(part + " can't be read back");
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        try (FileChannel folder = FileChannel.open(file.getParent())) {
            folder.force(true); // (its new name is on the storage too)
        } catch (IOException e) {
            // (Windows, where the tests run, opens no folder)
        }
    }

    /** On the storage once this returns. */
    static void write(Path file, byte[] bytes) throws IOException {
        try (FileChannel out = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer left = ByteBuffer.wrap(bytes);
            while (left.hasRemaining()) out.write(left);
            out.force(true);
        }
    }

    private static SimpleDateFormat stamp() {
        return new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT);
    }
}
