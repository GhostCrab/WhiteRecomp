// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.files;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads JSON: what GitHub answers about releases. An object is a {@code Map<String, Object>}, an array a {@code List<Object>}, and
 * the rest String, Double, Boolean and null. (Android has a reader of its own, which the core, plain Java, can't use.)
 */
public final class Json {
    /** (deeper than any answer; a hostile one ends here and not in a stack overflow) */
    private static final int DEEPEST = 50;

    private final String text;
    private int at;

    private Json(String text) {
        this.text = text;
    }

    /** @throws IOException when it isn't JSON */
    public static Object read(String text) throws IOException {
        Json json = new Json(text);
        Object value = json.value(0);
        json.space();
        if (json.at < text.length()) throw json.bad();
        return value;
    }

    private Object value(int depth) throws IOException {
        if (depth > DEEPEST) throw bad();
        space();
        switch (at < text.length() ? text.charAt(at) : 0) {
            case '{': return object(depth);
            case '[': return array(depth);
            case '"': return string();
            case 't': return word("true", Boolean.TRUE);
            case 'f': return word("false", Boolean.FALSE);
            case 'n': return word("null", null);
            default: return number();
        }
    }

    private Map<String, Object> object(int depth) throws IOException {
        Map<String, Object> members = new LinkedHashMap<>();
        at++;
        if (skip('}')) return members;
        do {
            space();
            if (at >= text.length() || text.charAt(at) != '"') throw bad();
            String name = string();
            if (!skip(':')) throw bad();
            members.put(name, value(depth + 1));
        } while (skip(','));
        if (!skip('}')) throw bad();
        return members;
    }

    private List<Object> array(int depth) throws IOException {
        List<Object> items = new ArrayList<>();
        at++;
        if (skip(']')) return items;
        do {
            items.add(value(depth + 1));
        } while (skip(','));
        if (!skip(']')) throw bad();
        return items;
    }

    private String string() throws IOException {
        StringBuilder s = new StringBuilder();
        for (at++; at < text.length(); at++) {
            char c = text.charAt(at);
            if (c == '"') {
                at++;
                return s.toString();
            }
            if (c != '\\') {
                s.append(c);
                continue;
            }
            if (++at >= text.length()) break;
            char escaped = text.charAt(at);
            int plain = "\"\\/bfnrt".indexOf(escaped);
            if (plain >= 0) {
                s.append("\"\\/\b\f\n\r\t".charAt(plain));
            } else if (escaped == 'u' && at + 4 < text.length()) {
                try {
                    s.append((char) Integer.parseInt(text.substring(at + 1, at + 5), 16));
                } catch (NumberFormatException e) {
                    throw bad();
                }
                at += 4;
            } else {
                throw bad();
            }
        }
        throw bad();
    }

    private Object word(String word, Object value) throws IOException {
        if (!text.startsWith(word, at)) throw bad();
        at += word.length();
        return value;
    }

    private Double number() throws IOException {
        int from = at;
        while (at < text.length() && "+-0123456789.eE".indexOf(text.charAt(at)) >= 0) at++;
        try {
            return Double.valueOf(text.substring(from, at));
        } catch (NumberFormatException e) {
            throw bad();
        }
    }

    private boolean skip(char c) {
        space();
        if (at >= text.length() || text.charAt(at) != c) return false;
        at++;
        return true;
    }

    private void space() {
        while (at < text.length() && " \t\r\n".indexOf(text.charAt(at)) >= 0) at++;
    }

    private IOException bad() {
        return new IOException("not JSON at character " + at);
    }
}
