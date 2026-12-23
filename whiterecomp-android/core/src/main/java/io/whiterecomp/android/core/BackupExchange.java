// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.PickedFolder.Document;
import io.whiterecomp.android.core.PickedFolder.Trouble;
import io.whiterecomp.android.core.SaveBackups.Backup;
import io.whiterecomp.android.core.SaveBackups.Why;
import io.whiterecomp.android.core.files.Sha1;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Backups on their way to a folder that the Player picked and back from one, on this device or another. An exported file is the Backup's
 * own (BackupFile), so an import finds everything in it again; a Save file of the PC game, ff13-02.dat, is taken in too. An import
 * only ever makes Backups: no Save is written here.
 *
 * <p>Every file gets its name only once it is whole in the folder. One that is being written, or was cut short, ends in .part.
 */
public final class BackupExchange {
    private static final String ENDING = ".backup";
    private static final String UNFINISHED = ".part";

    private final SaveBackups backups;

    public BackupExchange(SaveBackups backups) {
        this.backups = backups;
    }

    // ---- out

    /**
     * What came of an export.
     *
     * @param asked how many Backups were to be exported
     * @param written how many of them are new in the folder
     * @param there how many were in it already, the same to the last byte
     * @param unread how many can't be read here, or are damaged
     * @param problem why it stopped before the last one, for the Player; empty when it didn't
     */
    public record Exported(int asked, int written, int there, int unread, String problem) {
        /** For the Player. */
        public String text() {
            List<String> said = new ArrayList<>();
            if (!problem.isEmpty()) said.add(problem + " " + written + " of " + count(asked, "backup") + (written == 1 ? " was" : " were") + " exported.");
            else if (written > 0) said.add(count(written, "backup") + (written == 1 ? " was" : " were") + " exported.");
            if (there > 0) said.add(there + (there == 1 ? " was" : " were") + " in that folder already.");
            if (unread > 0) said.add(unread + (unread == 1 ? " is" : " are") + " damaged and stayed here.");
            return String.join(" ", said);
        }
    }

    /** Puts each of them into the folder, up to the first that it doesn't take. Nothing that is in it is replaced. */
    public Exported exportTo(PickedFolder folder, List<Backup> these) {
        int written = 0;
        int there = 0;
        int unread = 0;
        String problem = "";
        try {
            Map<String, Document> names = new HashMap<>();
            for (Document d : folder.files()) names.put(d.name(), d);
            for (Backup b : these) {
                BackupFile label;
                byte[] all;
                try {
                    byte[] save = backups.read(b);
                    // (one that lies here without a label gets it now; when this device imported it is no part of the Backup)
                    label = b.about().sha1().isEmpty() ? BackupFile.of(b.save(), b.why(), b.about().madeAt(), b.about().writtenAt(), "", save) : b.about().importedAt(0);
                    all = label.with(save);
                } catch (IOException e) {
                    unread++;
                    continue;
                }
                if (put(folder, names, label, all)) written++;
                else there++;
            }
        } catch (IOException e) {
            problem = whyNotThere(e, "can't be written to now: its storage may be full. Pick another one.");
        }
        return new Exported(these.size(), written, there, unread, problem);
    }

    /** @return false when it is there already */
    private static boolean put(PickedFolder folder, Map<String, Document> names, BackupFile label, byte[] all) throws IOException {
        // (the same Backup has the same name each time, so that a second export finds it)
        String base = SaveBackups.fileName(label) + "-" + label.sha1().substring(0, 8);
        String name = base + ENDING;
        for (int i = 2; names.containsKey(name); i++) {
            if (Arrays.equals(all, readOrNull(folder, names.get(name)))) return false;
            name = base + "-" + i + ENDING;
        }
        Document cutShort = names.remove(name + UNFINISHED);
        if (cutShort != null) deleteIfPossible(folder, cutShort);
        Document part = folder.create(name + UNFINISHED);
        try {
            folder.write(part, all);
            if (!Arrays.equals(all, BackupFile.bytes(folder.read(part)))) throw new IOException(name + " can't be read back");
            folder.rename(part, name);
        } catch (IOException e) {
            deleteIfPossible(folder, part);
            throw e;
        }
        names.put(name, part);
        return true;
    }

    private static void deleteIfPossible(PickedFolder folder, Document d) {
        try {
            folder.delete(d);
        } catch (IOException e) {
            // (its name says that it isn't whole)
        }
    }

    // ---- in

    /**
     * What came of an import.
     *
     * @param made the new Backups
     * @param there how many files hold a Save that is among the Backups already, or in another of the files
     * @param notWhole how many files are no Backup and no Save, or not a whole one
     * @param unread how many files the folder didn't give
     * @param problem why it stopped before the last file, for the Player; empty when it didn't
     */
    public record Imported(List<Backup> made, int there, int notWhole, int unread, String problem) {
        /** For the Player. */
        public String text() {
            List<String> said = new ArrayList<>();
            if (!problem.isEmpty()) said.add(problem);
            if (!made.isEmpty()) said.add(count(made.size(), "backup") + (made.size() == 1 ? " was" : " were") + " imported.");
            else said.add("No backup was imported.");
            if (there > 0) said.add(count(there, "file") + (there == 1 ? " holds a save" : " hold saves") + " that you have a backup of already.");
            if (notWhole > 0) said.add(count(notWhole, "file") + (notWhole == 1 ? " isn't a whole save and was" : " aren't whole saves and were") + " passed over.");
            if (unread > 0) said.add(count(unread, "file") + " couldn't be read.");
            if (problem.isEmpty() && made.isEmpty() && there + notWhole + unread == 0) said.add("There are no files right in that folder.");
            return String.join(" ", said);
        }
    }

    /** Makes a Backup of each file right in the folder that is a whole one or a whole Save of the PC game, unless there is one of it. */
    public Imported importFrom(PickedFolder folder) {
        List<Backup> made = new ArrayList<>();
        int there = 0;
        int notWhole = 0;
        int unread = 0;
        String problem = "";
        List<Document> files;
        try {
            files = new ArrayList<>(folder.files());
        } catch (IOException e) {
            return new Imported(made, 0, 0, 0, whyNotThere(e, "can't be read now. Pick it again, or another one."));
        }
        // (a Backup that was exported again with another name is there twice, and the later one counts)
        files.sort(Comparator.comparingLong(Document::writtenAt).reversed().thenComparing(Document::name));
        try {
            backups.bringAlong(); // (what is in the App's own folder must not go with the App either, if it is to count as being there)
            Map<String, Backup> known = known();
            for (Document d : files) {
                byte[] all;
                try {
                    all = d.bytes() >= 0 && !BackupFile.mayBe(d.bytes()) ? new byte[0] : BackupFile.bytes(folder.read(d));
                } catch (IOException e) {
                    unread++;
                    continue;
                }
                BackupFile about = label(d, all);
                if (about == null) {
                    notWhole++;
                    continue;
                }
                String key = key(about.save(), about.sha1());
                if (known.containsKey(key)) {
                    there++;
                    Backup same = known.get(key);
                    if (same != null && same.takesName() && same.about().name().isEmpty() && !about.name().isEmpty()) {
                        known.put(key, backups.name(same, about.name()));
                    }
                } else {
                    made.add(backups.takeIn(about, Arrays.copyOf(all, Save.BYTES)));
                    known.put(key, null); // (of two files with one Save the first gives the name, or none)
                }
            }
        } catch (IOException e) {
            problem = "The import stopped: this device's storage may be full.";
        }
        return new Imported(made, there, notWhole, unread, problem);
    }

    /** What the Backup is to say that this file becomes; null when it can be none. */
    private BackupFile label(Document d, byte[] all) {
        BackupFile label = BackupFile.read(all);
        if (label != null) return label.saveIn(all) == null ? null : label;
        if (all.length != Save.BYTES || !Save.isName(d.name())) return null;
        return backups.imported(Save.name(d.name()), d.writtenAt(), all);
    }

    /** The Saves that need no other Backup. One that the App may throw away by itself does, and one of the Runtime's, which an uninstall takes. */
    private Map<String, Backup> known() throws IOException {
        Map<String, Backup> known = new HashMap<>();
        for (Backup b : backups.list()) {
            if (!b.stays()) continue;
            try {
                known.put(key(b.save(), Sha1.of(backups.read(b))), b);
            } catch (IOException e) {
                // (damaged, or gone: nothing to rely on)
            }
        }
        return known;
    }

    private static String key(String save, String sha1) {
        return save + " " + sha1;
    }

    // ---- both

    private static byte[] readOrNull(PickedFolder folder, Document d) {
        try {
            return BackupFile.bytes(folder.read(d));
        } catch (IOException e) {
            return null;
        }
    }

    private static String whyNotThere(IOException e, String otherwise) {
        if (e instanceof Trouble) {
            switch (((Trouble) e).kind) {
                case FULL: return "That folder's storage is full.";
                case READ_ONLY: return "That folder is read-only. Pick another one.";
                case GONE: return "That folder can't be reached any more. If it is on a card, put the card back in.";
            }
        }
        return "That folder " + otherwise;
    }

    private static String count(int n, String what) {
        return n + " " + what + (n == 1 ? "" : "s");
    }
}
