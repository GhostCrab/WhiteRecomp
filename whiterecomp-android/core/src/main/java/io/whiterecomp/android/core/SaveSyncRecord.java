// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.steam.CloudFile;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What CloudSync has to know from one time to the next, as {@code key=value} lines in a small text file. It belongs to a
 * Steam account, the switch too: with another signed in, that one's own lines count, and the first one's wait under {@code of.} until it is
 * signed in again. Only when the Saves here were written has nothing to do with the account. No file means off.
 *
 * <pre>account=name
 * device=123
 * on=1
 * due=1
 * setup=NO, where setup's question about the Saves stands (SavesInSetup)
 * last=1766491200123
 * synced.ff13-00.dat=SHA-1
 * conflict.ff13-00.dat=SHA-1 SIZE TIME, of the one on Steam
 * replaced.ff13-00.dat=SHA-1 TIME, of what an upload from here replaced on Steam, and when
 * both.ff13-00.dat=ff13-04.dat SHA-1 SHA-1, of the one here, which moves to that name, and of the one on Steam
 * described.SHA-1=chapter TAB place TAB play time, of one on Steam
 * written.ff13-00.dat=SHA-1 TIME
 * looked=1766491200123
 * steam.ff13-00.dat=SHA-1 SIZE TIME, of what Steam had then
 * stuck=STORAGE
 * of.NAME TAB key=value, of another account</pre>
 */
final class SaveSyncRecord {
    private static final String CONFLICT = "conflict.";
    private static final String BOTH = "both.";
    private static final String DESCRIBED = "described.";
    private static final String SYNCED = "synced.";
    private static final String REPLACED = "replaced.";
    private static final String WRITTEN = "written.";
    private static final String ON_STEAM = "steam.";
    private static final String OF = "of.";

    private final CloudSync.Records file;
    private final Map<String, String> values = new TreeMap<>();

    /** @param signedIn the account whose record it is; empty for that of the last one */
    SaveSyncRecord(CloudSync.Records file, String signedIn) {
        this.file = file;
        for (String line : file.read().split("\n")) {
            int equals = line.indexOf('=');
            if (equals > 0) values.put(line.substring(0, equals), line.substring(equals + 1));
        }
        String last = values.getOrDefault("account", "");
        if (signedIn.isEmpty() || signedIn.equals(last)) return;
        // (no last one: something was written for an account that had no record of its own, and the others' still wait)
        for (String key : new ArrayList<>(values.keySet())) {
            if (!last.isEmpty() && !key.startsWith(WRITTEN) && !key.startsWith(OF)) values.put(of(last) + key, values.remove(key));
        }
        for (String key : keys(of(signedIn))) values.put(key, values.remove(of(signedIn) + key));
    }

    private static String of(String account) {
        return OF + account + "\t";
    }

    void write() throws IOException {
        StringBuilder text = new StringBuilder();
        values.forEach((key, value) -> text.append(key).append('=').append(value).append('\n'));
        file.write(text.toString());
    }

    boolean on(String account) {
        return !account.isEmpty() && account.equals(values.get("account")) && is("on");
    }

    /** Whether it has been begun for that account. */
    boolean isOf(String account) {
        return account.equals(values.get("account"));
    }

    /** Begins it, with the switch off. */
    void begin(String account) {
        if (isOf(account)) return;
        values.put("account", account);
        values.put("device", Long.toString((new SecureRandom().nextLong() & Long.MAX_VALUE) | 1));
    }

    void switchOn(String account) {
        begin(account);
        set("on", true);
    }

    void switchOff() {
        set("on", false);
    }

    SavesInSetup.Question inSetup() {
        return SavesInSetup.Question.kept(values.get("setup"));
    }

    void inSetup(SavesInSetup.Question now) {
        values.put("setup", now.name());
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
        values.remove(REPLACED + save);
    }

    /** As if it never was. */
    void notSynced(String save) {
        values.remove(SYNCED + save);
    }

    // ---- an upload that Steam's list doesn't have yet

    /** How long after an upload Steam's list may lack it. From then on another device may as well have put the old one back. */
    private static final long LATE_MILLIS = 3_600_000;

    /** An upload from here has just replaced the one with that SHA-1. */
    void replaced(String save, String sha1, long at) {
        values.put(REPLACED + save, sha1 + " " + at);
    }

    /** Whether Steam has listed {@code there} at every look since an upload from here replaced it. */
    boolean replaced(String save, CloudFile there) {
        return values.getOrDefault(REPLACED + save, "").startsWith(there.sha1() + " ");
    }

    /** Whether the last of these looks was so soon after the upload that Steam's list may only be late. */
    boolean justReplaced(String save, CloudFile there) {
        if (!replaced(save, there)) return false;
        try {
            // (by the time of the look, not of now: without another one there is nothing new to go by)
            long since = looked() - Long.parseLong(values.get(REPLACED + save).substring(there.sha1().length() + 1));
            return since >= 0 && since < LATE_MILLIS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ---- the Conflicts that wait for the Player

    /** The saves' names. */
    List<String> conflicts() {
        return keys(CONFLICT);
    }

    /** What Steam had in that save when the Conflict was found; null when none waits. */
    CloudFile conflict(String save) {
        return file(CONFLICT, save);
    }

    private CloudFile file(String prefix, String save) {
        String[] parts = values.getOrDefault(prefix + save, "").split(" ");
        try {
            return parts.length == 3 ? new CloudFile(save, Long.parseLong(parts[1]), parts[0], Long.parseLong(parts[2])) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    void conflict(String save, CloudFile there) {
        file(CONFLICT, save, there);
    }

    private void file(String prefix, String save, CloudFile there) {
        values.put(prefix + save, there.sha1() + " " + there.size() + " " + there.changedAt());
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
        Set<String> names = new TreeSet<>(keys(ON_STEAM));
        names.addAll(keys(SYNCED));
        return names;
    }

    // ---- what Steam had when it was last looked at

    /** In milliseconds since 1970; 0 for never. */
    long looked() {
        return number("looked");
    }

    /** By the saves' names. */
    Map<String, CloudFile> steamHas() {
        Map<String, CloudFile> found = new TreeMap<>();
        for (String save : keys(ON_STEAM)) {
            CloudFile there = file(ON_STEAM, save);
            if (there != null) found.put(save, there);
        }
        return found;
    }

    /** All that it has. */
    void steamHas(Map<String, CloudFile> all, long at) {
        values.keySet().removeIf(key -> key.startsWith(ON_STEAM));
        for (String save : keys(REPLACED)) {
            if (!all.containsKey(save) || !replaced(save, all.get(save))) values.remove(REPLACED + save);
        }
        all.forEach(this::steamHas);
        values.put("looked", Long.toString(at));
    }

    void steamHas(String save, CloudFile there) {
        file(ON_STEAM, save, there);
    }

    /** Why the last sync got nowhere, when the Player has to see to it. */
    SyncNeed stuck() {
        return SyncNeed.kept(values.get("stuck"));
    }

    void stuck(SyncNeed why) {
        if (why == SyncNeed.NOTHING) values.remove("stuck");
        else values.put("stuck", why.name());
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
