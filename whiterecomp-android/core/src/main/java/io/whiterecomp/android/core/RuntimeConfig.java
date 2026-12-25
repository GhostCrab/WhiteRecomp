// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The text of the Runtime's {@code ff13.cfg}, KEY=value lines, read by the Runtime's own rules (cfg_apply in its
 * xrc_android.c): a line starting with # is skipped, a key is everything before the first =, and of two lines with the
 * same key the first counts. A change touches that key's line alone; every other line stays as it is, byte for byte.
 *
 * <p>One key, {@code XRC_GAME_ARGS}, holds the game's own arguments ({@code -Shadow=1024 -MSAA=0}), which are read and
 * changed one at a time too.
 */
final class RuntimeConfig {
    static final String ARGUMENTS = "XRC_GAME_ARGS";

    private String text;

    RuntimeConfig(String text) {
        this.text = text;
    }

    String text() {
        return text;
    }

    /** The key's value, which may be empty; null when no line has the key. */
    String get(String key) {
        for (String line : text.split("\n")) {
            if (line.startsWith(key + "=")) {
                return withoutLineEnd(line).substring(key.length() + 1);
            }
        }
        return null;
    }

    /** Every key with its value, in the file's order. */
    Map<String, String> values() {
        Map<String, String> values = new LinkedHashMap<>();
        for (String line : text.split("\n")) {
            int equals = line.indexOf('=');
            if (equals > 0 && !line.startsWith("#")) values.putIfAbsent(line.substring(0, equals), withoutLineEnd(line).substring(equals + 1));
        }
        return values;
    }

    boolean has(String key) {
        return get(key) != null;
    }

    /** Changes the key's line in its place, or adds one at the end. The value already there changes nothing. */
    void set(String key, String value) {
        if (value.equals(get(key))) {
            return;
        }
        StringBuilder changed = new StringBuilder();
        boolean written = false;
        for (String line : text.split("(?<=\n)")) { // (each with its line end)
            if (!line.startsWith(key + "=")) {
                changed.append(line);
            } else if (!written) { // (a second line of the key means nothing to the Runtime, and goes)
                changed.append(key).append('=').append(value).append(line.substring(withoutLineEnd(line).length()));
                written = true;
            }
        }
        if (!written) {
            if (changed.length() > 0 && changed.charAt(changed.length() - 1) != '\n') changed.append('\n');
            changed.append(key).append('=').append(value).append('\n');
        }
        text = changed.toString();
    }

    /** Takes the key's line out, and no other. */
    void remove(String key) {
        StringBuilder changed = new StringBuilder();
        for (String line : text.split("(?<=\n)")) { // (each with its line end)
            if (!line.startsWith(key + "=")) changed.append(line);
        }
        text = changed.toString();
    }

    /** What follows {@code name} in the game's arguments, e.g. {@code -Shadow=}; null when it isn't among them. */
    String argument(String name) {
        String found = null;
        for (String argument : arguments()) {
            if (argument.startsWith(name)) found = argument.substring(name.length()); // (the game takes the last)
        }
        return found;
    }

    void setArgument(String name, String value) {
        List<String> changed = new ArrayList<>();
        boolean written = false;
        for (String argument : arguments()) {
            if (!argument.startsWith(name)) {
                changed.add(argument);
            } else if (!written) {
                changed.add(name + value);
                written = true;
            }
        }
        if (!written) changed.add(name + value);
        if (!changed.equals(arguments())) set(ARGUMENTS, String.join(" ", changed));
    }

    private List<String> arguments() {
        String all = get(ARGUMENTS);
        return Arrays.stream((all == null ? "" : all).split("[ \t]+")).filter(a -> !a.isEmpty()).collect(Collectors.toList());
    }

    private static String withoutLineEnd(String line) {
        int end = line.length();
        while (end > 0 && (line.charAt(end - 1) == '\n' || line.charAt(end - 1) == '\r')) end--;
        return line.substring(0, end);
    }
}
