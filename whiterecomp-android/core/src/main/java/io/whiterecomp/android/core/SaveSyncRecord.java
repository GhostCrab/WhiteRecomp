// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.steam.CloudFile;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What CloudSync has to know from one time to the next, as {@code key=value} lines in a small text file. It belongs to one
 * Steam account: with another signed in, the sync is off, and once switched on it starts afresh. Only when the Saves here were written
 * has nothing to do with the account. No file means off.
 *
 * <pre>account=name
 * device=123
 * on=1
 * due=1
 * last=1766491200123
 * synced.ff13-00.dat=SHA-1
 * conflict.ff13-00.dat=SHA-1 SIZE TIME, of the one on Steam
 * both.ff13-00.dat=ff13-04.dat SHA-1 SHA-1, of the one here, which moves to that name, and of the one on Steam
 * onsteam=ff13-00.dat ff13-07.dat
 * described.SHA-1=chapter TAB place TAB play time, of one on Steam
 * written.ff13-00.dat=SHA-1 TIME</pre>
 */
final class SaveSyncRecord {
    private static final String CONFLICT = "conflict.";
    private static final String BOTH = "both.";
    private static final String DESCRIBED = "described.";
    private static final String SYNCED = "synced.";
    private static final String WRITTEN = "written.";

    private final CloudSync.Records file;
    private final Map<String, String> values = new TreeMap<>();

    SaveSyncRecord(CloudSync.Records file) {
        this.file = file;
        for (String line : file.read().split("\n")) {
            int equals = line.indexOf('=');
            if (equals > 0) values.put(line.substring(0, equals), line.substring(equals + 1));
        }
    }

    void write() throws IOException {
        StringBuilder text = new StringBuilder();
        values.forEach((key, value) -> text.append(key).append('=').append(value).append('\n'));
        file.write(text.toString());
    }

    boolean on(String account) {
        return !account.isEmpty() && account.equals(values.get("account")) && is("on");
    }

    void switchOn(String account) {
        if (!account.equals(values.get("account"))) {
            values.keySet().removeIf(key -> !key.startsWith(WRITTEN));
            values.put("account", account);
            values.put("device", Long.toString((new SecureRandom().nextLong() & Long.MAX_VALUE) | 1));
        }
        set("on", true);
    }

    void switchOff() {
        set("on", false);
    }

    /** This device's number for Steam. */
    long device() {
        return number("device");
    }

    /** Whether a sync is to be made up for (CloudSync.due). */
    boolean due() {
        return is("due");
    }

    void due(boolean due) {
        set("due", due);
    }

    /** When everything was last in step, in milliseconds since 1970; 0 for never. */
    long last() {
        return number("last");
    }

    void last(long at) {
        values.put("last", Long.toString(at));
    }

    /** The SHA-1 that a save had here and on Steam after it was last synced; null for one that never was. */
    String synced(String save) {
        return values.get(SYNCED + save);
    }

    void synced(String save, String sha1) {
        values.put(SYNCED + save, sha1);
    }

    /** As if it never was. */
    void notSynced(String save) {
        values.remove(SYNCED + save);
    }

    // ---- the Conflicts that wait for the Player

    /** The saves' names. */
    List<String> conflicts() {
        return keys(CONFLICT);
    }

    /** What Steam had in that save when the Conflict was found; null when none waits. */
    CloudFile conflict(String save) {
        String[] parts = values.getOrDefault(CONFLICT + save, "").split(" ");
        try {
            return parts.length == 3 ? new CloudFile(save, Long.parseLong(parts[1]), parts[0], Long.parseLong(parts[2])) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    void conflict(String save, CloudFile there) {
        values.put(CONFLICT + save, there.sha1() + " " + there.size() + " " + there.changedAt());
    }

    /** Nor is there anything left to do of a decision about it. */
    void noConflict(String save) {
        values.remove(CONFLICT + save);
        values.remove(BOTH + save);
    }

    /**
     * That the Player keeps both sides of a Conflict: kept until it is done, so that a sync can do the rest of it.
     *
     * @param to the name that this device's moves to
     * @param here the SHA-1 of this device's, and {@code there} of Steam's: it holds only for these two
     */
    record Both(String to, String here, String there) {}

    /** Null when nothing was decided, or it is done. */
    Both both(String save) {
        String[] parts = values.getOrDefault(BOTH + save, "").split(" ");
        return parts.length == 3 && Save.isName(parts[0]) ? new Both(parts[0], parts[1], parts[2]) : null;
    }

    void both(String save, Both decided) {
        values.put(BOTH + save, decided.to() + " " + decided.here() + " " + decided.there());
    }

    /** The names of what Steam has, whole Saves or not, as far as is known without asking. */
    Set<String> onSteam() {
        Set<String> names = new TreeSet<>(Arrays.asList(values.getOrDefault("onsteam", "").split(" ")));
        names.addAll(keys(SYNCED)); // (what was sent since its list was read)
        return names;
    }

    /** Whether its list was the same when it was last read. */
    boolean listed(Set<String> names) {
        return String.join(" ", names).equals(values.get("onsteam"));
    }

    void list(Set<String> names) {
        values.put("onsteam", String.join(" ", names));
    }

    // ---- what the Saves on Steam say of themselves, by their SHA-1, so that each is fetched once

    boolean describes(String sha1) {
        return values.containsKey(DESCRIBED + sha1);
    }

    /** Nothing when it isn't known. */
    SaveDescription description(String sha1) {
        String[] parts = values.getOrDefault(DESCRIBED + sha1, "").split("\t", -1);
        return parts.length == 3 ? new SaveDescription(parts[0], parts[1], parts[2]) : SaveDescription.NONE;
    }

    void describe(String sha1, SaveDescription d) {
        values.put(DESCRIBED + sha1, d.chapter() + "\t" + d.place() + "\t" + d.playTime());
    }

    /** Whether none but {@code sha1s} are described. */
    boolean describesOnly(Set<String> sha1s) {
        return sha1s.containsAll(keys(DESCRIBED));
    }

    void describeOnly(Set<String> sha1s) {
        for (String sha1 : keys(DESCRIBED)) {
            if (!sha1s.contains(sha1)) values.remove(DESCRIBED + sha1);
        }
    }

    // ---- when a Save here was written, where its file has another time

    /** Whether something is known of it. */
    boolean dated(String save) {
        return values.containsKey(WRITTEN + save);
    }

    /** @param fileTime what holds when nothing else is known of the save with that SHA-1 */
    long writtenAt(String save, String sha1, long fileTime) {
        String known = values.getOrDefault(WRITTEN + save, "");
        try {
            return !sha1.isEmpty() && known.startsWith(sha1 + " ") ? Long.parseLong(known.substring(sha1.length() + 1)) : fileTime;
        } catch (NumberFormatException e) {
            return fileTime;
        }
    }

    void date(String save, String sha1, long writtenAt) {
        values.put(WRITTEN + save, sha1 + " " + writtenAt);
    }

    private List<String> keys(String prefix) {
        List<String> found = new ArrayList<>();
        for (String key : values.keySet()) {
            if (key.startsWith(prefix)) found.add(key.substring(prefix.length()));
        }
        return found;
    }

    private boolean is(String key) {
        return "1".equals(values.get(key));
    }

    private void set(String key, boolean yes) {
        if (yes) values.put(key, "1");
        else values.remove(key);
    }

    private long number(String key) {
        try {
            return Long.parseLong(values.getOrDefault(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
