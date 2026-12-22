// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.Arrays;
import java.util.Optional;

/**
 * What the last successful **Build** was made from, as kept beside the game library it made: {@code KEY=value} lines
 * in {@link #PATH}, today {@code upstream=v0.0.43}. Home (Home.java) compares it with what this App would Build now,
 * to tell the Player when the game is out of date. A library with no record (one that a device check copied in) is
 * taken as it is.
 *
 * @param upstreamTag the pinned Upstream release's tag, e.g. {@code v0.0.43}
 */
public record BuildRecord(String upstreamTag) {
    /** The record's place inside the App's private folder. */
    public static final String PATH = "game/build-record.txt";

    private static final String UPSTREAM_KEY = "upstream=";

    /** The record in {@code text}; empty when it names no Upstream release. Lines with other keys are skipped. */
    public static Optional<BuildRecord> parse(String text) {
        return Arrays.stream(text.split("\n"))
                .filter(line -> line.startsWith(UPSTREAM_KEY))
                .map(line -> line.substring(UPSTREAM_KEY.length()).trim())
                .filter(tag -> !tag.isEmpty())
                .findFirst()
                .map(BuildRecord::new);
    }
}
