// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Option.Value;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How a **Build** optimizes the game: the Player's choice, rows on the Options tab that take a new Build. They aren't the
 * Runtime's, so they stand in a file of their own ({@link #PATH}) and not in {@code ff13.cfg}, and the Dock doesn't show them.
 * What a Build was made with is in its record (BuildRecord.java).
 *
 * @param level Clang's {@code -O}. Upstream's launcher offers 0 as well, whose game is far too slow for a handheld
 * @param linkTime Upstream's {@code -flto=thin}: the compiler optimizes across files, as the last step
 */
public record BuildOptions(int level, boolean linkTime) {
    /** The options' place inside the App's private folder. */
    public static final String PATH = "build-options.txt";

    static final String LEVEL_KEY = "optimization";
    static final String LINK_TIME_KEY = "lto";

    private static final Option LEVEL = row("Optimization level", "How hard the compiler works on the game. A higher level Builds longer.", LEVEL_KEY, 1,
            new Value("1", "1"), new Value("2", "2"), new Value("3", "3"));
    private static final Option LINK_TIME = row("Link-time optimization", "Optimizes across the game's files. The Build takes much longer and more memory.", LINK_TIME_KEY, 0,
            new Value("0", "Off"), new Value("1", "On"));

    private static Option row(String label, String note, String key, int standard, Value... values) {
        List<Value> all = Arrays.asList(values);
        return new Option(Option.Group.BUILD, true, label, note, all, Collections.emptyList(), all.get(standard), true,
                OptionLines.key(key, all, text -> text), Option.Takes.AT_THE_NEXT_START, null);
    }

    /** As the Options tab shows them, in its order. */
    public static List<Option> rows() {
        return Arrays.asList(LEVEL, LINK_TIME);
    }

    /** The file's options; what it doesn't say, or says wrong, is as by default. */
    public static BuildOptions parse(String text) {
        Map<Option, Value> values = read(text);
        return new BuildOptions(Integer.parseInt(values.get(LEVEL).id()), values.get(LINK_TIME).id().equals("1"));
    }

    /** Each row's value in the file. */
    public static Map<Option, Value> read(String text) {
        RuntimeConfig config = new RuntimeConfig(text);
        Map<Option, Value> values = new LinkedHashMap<>();
        for (Option row : rows()) values.put(row, row.in(config));
        return values;
    }

    /** The file's text with the Player's choice in it. */
    public static String choose(String text, Option row, Value value) {
        RuntimeConfig config = new RuntimeConfig(text);
        row.line().write(config, value.id());
        return config.text();
    }

    /** As the file has them. */
    String text() {
        return LEVEL_KEY + "=" + level + "\n" + LINK_TIME_KEY + "=" + (linkTime ? 1 : 0) + "\n";
    }

    /** For the Player: the log and the Builds page. */
    public String words() {
        return "optimization level " + level + (linkTime ? ", link-time optimization" : "");
    }
}
