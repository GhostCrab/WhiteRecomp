// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The text of a log for keeping (BadGame.java) and sharing (LogReport.java): whole up to about 1 MB, and before it leaves the
 * device without anything of the Player's Steam account, or their GitHub token.
 */
public final class LogText {
    /** A log on the device; the shell adapts a file. */
    public interface File {
        /** When it was last written, in milliseconds since 1970; -1 when there is none. */
        long writtenAt();

        /** In bytes; 0 when there is none. */
        long size();

        /** At most {@code most} bytes from the byte {@code from} on. */
        byte[] read(long from, int most) throws IOException;
    }

    // (the device and its graphics driver stand at the start of the Runtime's log, a crash at its end)
    private static final int START = 64 * 1024;
    private static final int END = 1024 * 1024;

    private static final String REMOVED = "[removed]";
    // (not V@0676.53, which a graphics driver calls its version)
    /** An email address, which a Steam account's name can be; a sign-in token (a JWT, whose first part is JSON); a 64-bit SteamID; a GitHub token of today's kinds. */
    private static final Pattern LOOKS_PRIVATE = Pattern.compile("[\\w.%+-]+@[\\w-]+(\\.[\\w-]+)*\\.[A-Za-z]{2,}|\\bey[A-Z][\\w-]+\\.[\\w-]+\\.[\\w-]*|(?<!\\d)7656119\\d{10}(?!\\d)"
            + "|\\b(gh[a-z]|github_pat)_\\w{20,}");

    private LogText() {}

    /** The log's text; of a very long one the start and the end, cut at whole lines. */
    static String of(File log) throws IOException {
        long size = log.size();
        if (size <= START + END) return text(log.read(0, START + END));
        String start = text(log.read(0, START));
        String end = text(log.read(size - END, END));
        return start.substring(0, start.lastIndexOf('\n') + 1) + "[... some of this log was left out ...]\n" + end.substring(end.indexOf('\n') + 1);
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /**
     * {@code text} without the {@code secrets}, in capitals or not (empty ones are none), and without anything that looks like
     * one: an account that has signed out since is no longer known by name.
     */
    static String withoutPrivate(String text, List<String> secrets) {
        for (String secret : secrets) {
            if (!secret.isEmpty()) text = Pattern.compile(Pattern.quote(secret), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text).replaceAll(REMOVED);
        }
        return LOOKS_PRIVATE.matcher(text).replaceAll(REMOVED);
    }
}
