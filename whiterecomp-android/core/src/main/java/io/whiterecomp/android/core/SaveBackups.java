// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Folders;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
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
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Backups: makes, lists, names and deletes them. Each is one file in a folder of the App's, which says everything about it
 * (BackupFile). Restoring one replaces a Save, so CloudSync does that, which also knows whether a game runs.
 *
 * <p>The Player's, a Conflict's and imported ones stay until the Player deletes them, and so does every one with a name. Of the others
 * that the App made before it replaced a Save, the newest {@link #APPS_KEPT} of each Save stay. The same bytes for the same Save
 * aren't kept twice.
 *
 * <p>Two older kinds of copy are listed too, bare Saves that only their file's name says something about, like
 * {@code ff13-02.dat.steam-20261223-101500}: those the Runtime puts aside, here or in the Shared save folder, which stay in its own
 * folder beside the game's Saves (docs/upstream-touchpoints.md); and those the App itself put aside before it had Backups, until
 * {@link #bringAlong} has made Backups of them.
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
        GAME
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
            return why() == Why.PLAYER || why() == Why.CONFLICT || why() == Why.IMPORTED || !about.name().isEmpty();
        }

        /** Whether it can be given a name: the Runtime's copies have no place for one. */
        public boolean takesName() {
            return why() != Why.GAME;
        }

        private boolean labelled() {
            return !about.sha1().isEmpty();
        }
    }

    static final int APPS_KEPT = 10;

    private static final String ENDING = ".backup";
    private static final String UNFINISHED = ".part";
    private static final Pattern BARE = Pattern.compile("(ff13-[0-9]{2}\\.dat)\\.([a-z]+)-([0-9]{8}-[0-9]{6})", Pattern.CASE_INSENSITIVE);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path own;
    private final Path saves;
    private final Path runtimes;
    private final LongSupplier now;

    /**
     * @param own where the App keeps them; made when the first one is
     * @param saves the game's own save folder, which is only read here
     */
    SaveBackups(Path own, Path saves, LongSupplier now) {
        this.own = own;
        this.saves = saves;
        this.runtimes = saves.resolveSibling(saves.getFileName() + "_cloud_backup");
        this.now = now;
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
        for (Path p : Folders.list(own, "")) add(found, p, false);
        return found;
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
            return new BackupFile(parts.group(1).toLowerCase(Locale.ROOT), why, stamp().parse(parts.group(3)).getTime(), 0, "", "");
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
        long writtenAt = Files.getLastModifiedTime(file).toMillis(); // (before its bytes: the game may write it in between)
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length != Save.BYTES) throw new IOException(save + " isn't a whole save");
        return keep(Why.PLAYER, save, bytes, writtenAt);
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
        return keep(BackupFile.of(save, why, now.getAsLong(), writtenAt, "", bytes), bytes);
    }

    private Backup keep(BackupFile about, byte[] bytes) throws IOException {
        if (bytes.length != Save.BYTES) throw new IOException(about.save() + " isn't a whole save");
        Backup same = null;
        for (Backup b : own()) {
            // (its bytes, not what its label says of them: this one is relied on)
            if (b.save().equals(about.save()) && b.about().sha1().equals(about.sha1()) && Arrays.equals(bytes, saveIn(b))) same = b;
        }
        if (same != null && (same.stays() || about.why() == Why.APP && same.about().madeAt() >= about.madeAt())) return same;
        // (a restored Save has a newer time than it was written at, so the earliest one that is known is right)
        long before = same == null ? 0 : same.about().writtenAt();
        long writtenAt = before != 0 && (about.writtenAt() == 0 || before < about.writtenAt()) ? before : about.writtenAt();
        BackupFile label = new BackupFile(about.save(), about.why(), about.madeAt(), writtenAt, about.name(), about.sha1());
        Path file;
        do {
            // (the random part: where Backups outlive an uninstall, a file of an earlier installation can't be replaced)
            file = own.resolve(label.save().replace(".dat", "") + "-" + stamp().format(new Date(label.madeAt())) + "-" + String.format(Locale.ROOT, "%08x", RANDOM.nextInt()) + ENDING);
        } while (Files.exists(file));
        writeWhole(file, label.with(bytes));
        if (same != null) Files.delete(same.file());
        return new Backup(file, label, SaveDescription.of(bytes));
    }

    /** For a file in the place of a Save that isn't a whole one: it can be no Backup, but nothing of the game's is thrown away. */
    synchronized void putAside(String save, byte[] bytes) throws IOException {
        if (bytes.length > 0) writeWhole(own.resolve(save + ".not-whole-" + stamp().format(new Date(now.getAsLong()))), bytes);
    }

    /**
     * Of those that the App made of that Save by itself, only the newest stay. To be called once the Save has been replaced: what is
     * being restored may be the oldest of them.
     */
    synchronized void thinOut(String save) {
        try {
            bringAlong(); // (cut short, it leaves one that is there twice, which would push out another)
            List<Backup> apps = new ArrayList<>();
            for (Backup b : own()) {
                if (b.save().equals(save) && !b.stays()) apps.add(b);
            }
            apps.sort(Comparator.comparingLong((Backup b) -> b.about().madeAt()).reversed());
            for (Backup old : apps.subList(Math.min(apps.size(), APPS_KEPT), apps.size())) Files.delete(old.file());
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
        if (!own.equals(folder) && !runtimes.equals(folder)) throw new IOException(b.file() + " is no backup");
        Files.deleteIfExists(b.file());
    }

    // ---- the copies from before there were Backups

    /**
     * Makes a Backup of each save that the App has put aside so far. Each is deleted only once its Backup is whole, so that one cut short
     * anywhere is there twice at worst, and the next time puts that right.
     *
     * @return how many there were
     */
    public synchronized int bringAlong() throws IOException {
        for (Path unfinished : Folders.list(own, ENDING + UNFINISHED)) Files.delete(unfinished);
        int brought = 0;
        for (Backup b : own()) {
            if (b.labelled()) continue;
            bringAlong(b);
            brought++;
        }
        return brought;
    }

    private Backup bringAlong(Backup bare) throws IOException {
        byte[] bytes = read(bare);
        Backup made = keep(BackupFile.of(bare.save(), bare.why(), bare.about().madeAt(), 0, "", bytes), bytes);
        Files.delete(bare.file());
        return made;
    }

    // ---- files

    private void writeWhole(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(own);
        Path part = file.resolveSibling(file.getFileName() + UNFINISHED);
        try {
            write(part, bytes);
            if (!Arrays.equals(bytes, Files.readAllBytes(part))) throw new IOException(part + " can't be read back");
            Files.move(part, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        try (FileChannel folder = FileChannel.open(own)) {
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
