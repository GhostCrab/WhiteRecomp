// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.SaveBackups.Why;
import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.files.Streams;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a Backup's file says about it. The file is all there is of a Backup, so that it can lie in any folder, be carried to another
 * device, and be read by an App that has never seen it: the Save as the game wrote it, 300,600 bytes, and behind it a label:
 *
 * <pre>WhiteRecomp backup 1
 * save=ff13-02.dat
 * why=player
 * made=1766491200123
 * written=1766400000000
 * sha1=4de473e926e51675e23d217b1f96041e5df460a7
 * name=before the boss
 * end</pre>
 *
 * <p>One that came from a folder of the Player's has a line more, {@code imported=1766491200123}: when it did.
 *
 * <p>With the label last, a file that was cut short has no end and is no Backup. What the file is called says nothing: that is only for
 * people. A line with a key that isn't known is passed over.
 *
 * @param save the name that the Save had, and gets back: ff13-02.dat
 * @param madeAt in milliseconds since 1970, like {@code writtenAt}
 * @param writtenAt when the Save in it was written; 0 when nobody knows
 * @param name the Player's for it; empty when it has none
 * @param importedAt when it came from a folder of the Player's; 0 when it was made here
 * @param sha1 the Save's; empty for a copy that lies there without a label (SaveBackups)
 */
public record BackupFile(String save, Why why, long madeAt, long writtenAt, String name, long importedAt, String sha1) {
    /** The longest name, in characters. */
    public static final int NAME_LENGTH = 60;

    private static final String FIRST = "WhiteRecomp backup 1";
    private static final String LAST = "end";
    /** More than any label has. */
    private static final int LABEL_BYTES = 4096;
    /** No Backup's file is larger. */
    static final int LONGEST = Save.BYTES + LABEL_BYTES;

    /** @param name as the Player typed it */
    static BackupFile of(String save, Why why, long madeAt, long writtenAt, String name, byte[] bytes) {
        return new BackupFile(save, why, madeAt, writtenAt, onOneLine(name), 0, Sha1.of(bytes));
    }

    BackupFile named(String name) {
        return new BackupFile(save, why, madeAt, writtenAt, onOneLine(name), importedAt, sha1);
    }

    BackupFile importedAt(long at) {
        return new BackupFile(save, why, madeAt, writtenAt, name, at, sha1);
    }

    /** Whether only the Player deletes it. */
    boolean stays() {
        return why == Why.PLAYER || why == Why.CONFLICT || why == Why.RANDOMIZER || why == Why.IMPORTED || importedAt != 0 || !name.isEmpty();
    }

    private static String onOneLine(String name) {
        String line = name.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        return line.codePointCount(0, line.length()) <= NAME_LENGTH ? line : line.substring(0, line.offsetByCodePoints(0, NAME_LENGTH)).trim();
    }

    /** The whole file, for that Save. */
    byte[] with(byte[] saveBytes) {
        String label = "\n" + FIRST + "\nsave=" + save + "\nwhy=" + why.name().toLowerCase(Locale.ROOT) + "\nmade=" + madeAt + "\nwritten=" + writtenAt
                + (importedAt == 0 ? "" : "\nimported=" + importedAt) + "\nsha1=" + sha1 + "\nname=" + name + "\n" + LAST + "\n";
        byte[] end = label.getBytes(StandardCharsets.UTF_8);
        byte[] all = Arrays.copyOf(saveBytes, saveBytes.length + end.length);
        System.arraycopy(end, 0, all, saveBytes.length, end.length);
        return all;
    }

    /** The Save in the file that this was read from; null when it isn't the one that was put there. */
    byte[] saveIn(byte[] all) {
        byte[] bytes = Arrays.copyOf(all, Save.BYTES);
        return Sha1.of(bytes).equals(sha1) ? bytes : null;
    }

    /** All of a file that may be one; no more than that of a larger file, which is then none. Closes {@code in}. */
    static byte[] bytes(InputStream in) throws IOException {
        byte[] most = new byte[LONGEST + 1];
        try (in) {
            return Arrays.copyOf(most, Streams.readUpTo(in, most, most.length));
        }
    }

    /** Whether a file of that size can be a whole Backup, or a whole Save. */
    static boolean mayBe(long bytes) {
        return bytes >= Save.BYTES && bytes <= LONGEST;
    }

    /** Reads only the label; null when the file is no whole Backup. */
    public static BackupFile read(Path file) throws IOException {
        long size = Files.size(file) - Save.BYTES;
        if (size <= 0 || size > LABEL_BYTES) return null;
        ByteBuffer label = ByteBuffer.allocate((int) size);
        try (FileChannel in = FileChannel.open(file)) {
            while (label.hasRemaining() && in.read(label, Save.BYTES + label.position()) >= 0) {
                // (until it is all there)
            }
        }
        return label(label.array());
    }

    /** The same of a whole file's bytes, wherever they came from. */
    public static BackupFile read(byte[] all) {
        int size = all.length - Save.BYTES;
        return size <= 0 || size > LABEL_BYTES ? null : label(Arrays.copyOfRange(all, Save.BYTES, all.length));
    }

    private static BackupFile label(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (!text.startsWith("\n" + FIRST + "\n") || !text.endsWith("\n" + LAST + "\n")) return null;
        Map<String, String> values = new TreeMap<>();
        for (String line : text.split("\n")) {
            int equals = line.indexOf('=');
            if (equals > 0) values.put(line.substring(0, equals), line.substring(equals + 1));
        }
        String save = values.getOrDefault("save", "").toLowerCase(Locale.ROOT);
        String sha1 = values.getOrDefault("sha1", "");
        if (!Save.isName(save) || sha1.isEmpty()) return null;
        try {
            return new BackupFile(save, why(values.getOrDefault("why", "")), Long.parseLong(values.getOrDefault("made", "")),
                    Long.parseLong(values.getOrDefault("written", "")), onOneLine(values.getOrDefault("name", "")),
                    Long.parseLong(values.getOrDefault("imported", "0")), sha1);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** One that a later App has come up with is taken for the Player's, which is never thrown away. */
    private static Why why(String text) {
        for (Why w : Why.values()) {
            if (w.name().toLowerCase(Locale.ROOT).equals(text)) return w;
        }
        return Why.PLAYER;
    }
}
