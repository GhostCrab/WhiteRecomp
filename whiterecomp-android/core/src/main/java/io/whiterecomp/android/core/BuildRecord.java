// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Optional;

/**
 * What a **Build** is made from. The last successful one's stands beside the game library it made: {@code KEY=value} lines in
 * {@link #PATH}, {@code upstream=v0.0.43} and so on, written once the library is in place. Home (Home.java) and the Builds page compare it with what this App would Build now,
 * to tell the Player when the game is out of date. A library with no record (one that a device check copied in) is
 * taken as it is, and so is whatever a record doesn't say.
 *
 * @param upstreamTag the pinned Upstream release's tag, e.g. {@code v0.0.43}
 * @param kitTag the pinned Toolchain kit's; empty when the record doesn't say
 * @param options null when it doesn't
 * @param hooks the fork's own files in the game (GameHooks.id); empty likewise. They change with the App alone
 */
public record BuildRecord(String upstreamTag, String kitTag, BuildOptions options, String hooks) {
    /** The record's place inside the App's private folder. */
    public static final String PATH = "game/build-record.txt";

    /** The record in {@code text}; empty when it names no Upstream release. Lines with other keys are skipped. */
    public static Optional<BuildRecord> parse(String text) {
        RuntimeConfig lines = new RuntimeConfig(text);
        String upstream = value(lines, "upstream");
        if (upstream.isEmpty()) return Optional.empty();
        BuildOptions options = lines.has(BuildOptions.LEVEL_KEY) ? BuildOptions.parse(text) : null;
        return Optional.of(new BuildRecord(upstream, value(lines, "kit"), options, value(lines, "hooks")));
    }

    private static String value(RuntimeConfig lines, String key) {
        String value = lines.get(key);
        return value == null ? "" : value.trim();
    }

    public String text() {
        return "upstream=" + upstreamTag + "\nkit=" + kitTag + "\nhooks=" + hooks + "\n" + (options == null ? "" : options.text());
    }

    /** Why a Build made from this is out of date for an App that would make {@code now}, in a sentence for the Player; empty when it isn't. */
    public String outOfDate(BuildRecord now) {
        if (!upstreamTag.equals(now.upstreamTag)) return "This Build is from an older release (" + upstreamTag + ").";
        if (differs(kitTag, now.kitTag) || differs(hooks, now.hooks)) return "This Build is from an older WhiteRecomp.";
        if (options != null && !options.equals(now.options)) return "The Build options were changed since this Build.";
        return "";
    }

    private static boolean differs(String then, String now) {
        return !then.isEmpty() && !then.equals(now);
    }
}
