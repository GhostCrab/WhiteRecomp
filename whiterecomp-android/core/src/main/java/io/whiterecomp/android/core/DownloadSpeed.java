// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

/** How quickly a download gets on, over its last 5 seconds or more, and how long the rest takes at that. Asked again and again by who shows it. */
public final class DownloadSpeed {
    private static final long OVER_MILLIS = 5000;
    /** Slower than this nothing is said: it has only begun, or stands still. */
    private static final long LEAST = 100_000;

    private long from;
    private long fromBytes = -1;
    private long rate;

    /** @param time in milliseconds, of a clock that only goes forward; {@code done} the bytes that are there by then */
    public void at(long time, long done) {
        if (fromBytes < 0 || done < fromBytes) {
            fromBytes = done;
            from = time;
            rate = 0;
        } else if (time - from >= OVER_MILLIS) {
            rate = (done - fromBytes) * 1000 / (time - from);
            fromBytes = done;
            from = time;
        }
    }

    /** It stands still, or another one is meant. */
    public void forget() {
        fromBytes = -1;
        rate = 0;
    }

    /** Like "12 MB/s"; empty while nothing can be said. */
    public String speed() {
        return rate < LEAST ? "" : rate / 1_000_000 + " MB/s";
    }

    /** How long that many bytes take, like "about 1 h 20 min left"; empty while nothing can be said. */
    public String left(long bytes) {
        if (rate < LEAST) return "";
        long minutes = bytes / rate / 60 + 1;
        return "about " + (minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min") + " left";
    }
}
