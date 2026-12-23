// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Map;
import java.util.TreeMap;

/**
 * What CloudSync has to know from one time to the next, as {@code key=value} lines in a small text file. It belongs to one
 * Steam account: with another signed in, the sync is off, and once switched on it starts afresh. No file means off.
 */
final class SaveSyncRecord {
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
            values.clear();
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

    /** Whether every save has been synced at least once: until then, it is the first sync. */
    boolean begun() {
        return number("last") > 0;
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
        return values.get("synced." + save);
    }

    void synced(String save, String sha1) {
        values.put("synced." + save, sha1);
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
