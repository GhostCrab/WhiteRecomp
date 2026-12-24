// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Option.Line;
import io.whiterecomp.android.core.Option.Value;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The ways an option stands in {@code ff13.cfg}. Each reads a value the way the game's own menu does (choice_of,
 * num_value and aa_mode in the Runtime's xrc_menu.c), odd ones included, so the App's screen never says something else
 * than that menu. Only the wait for a shader has no row there: it is read as the Runtime itself does.
 */
final class OptionLines {
    private OptionLines() {}

    /** The place of a key of its own, whose text {@code meaning} turns into one of {@code values}' ids, or null for none of them. */
    static Line key(String key, List<Value> values, UnaryOperator<String> meaning) {
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                String text = config.get(key);
                return text == null || text.isEmpty() ? null : listed(values, meaning.apply(text));
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                config.set(key, id);
            }
        };
    }

    /** A whole number of percent from {@code low} to {@code high}; one outside counts as the nearer end. */
    static Line percent(String key, int low, int high) {
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                String text = config.get(key);
                return text == null || text.isEmpty() ? null : percent(Math.max(low, Math.min(high, number(text))));
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                config.set(key, id);
            }
        };
    }

    static Value percent(int n) {
        return new Value(Integer.toString(n), n + "%");
    }

    /** The Resolution: its key, which the Runtime puts over the game's own arguments for it. */
    static Line resolution(List<Value> values) {
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                Matcher own = SIZE.matcher(config.has("XRC_RESOLUTION") ? config.get("XRC_RESOLUTION") : "");
                if (own.find()) {
                    int width = number(own.group(1));
                    int height = number(own.group(2));
                    // (the Runtime's bounds, build_cmdline in its hle_kernel32.c)
                    if (width >= 320 && height >= 200 && width <= 16384 && height <= 16384) return size(width, height);
                }
                String width = config.argument("-Width=");
                String height = config.argument("-Height=");
                return width == null || height == null ? null : size(number(width), number(height));
            }

            private Value size(int width, int height) {
                Value value = listed(values, width + "x" + height);
                return value != null ? value : OptionLines.size(width, height);
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                config.set("XRC_RESOLUTION", id);
            }
        };
    }

    private static final Pattern SIZE = Pattern.compile("^\\s*(\\d{1,5})x(\\d{1,5})");

    static Value size(int width, int height) {
        return new Value(width + "x" + height, width + " x " + height);
    }

    /**
     * Shadows: on or off by a key, which is all the game's menu has, and their size by an argument of the game's. Off
     * leaves the size there, so turning them on again in that menu brings the same ones back.
     */
    static Line shadows(List<Value> values) {
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                String off = config.get("XRC_NO_SHADOWS");
                if (off != null && number(off) > 0) return listed(values, "0");
                String size = config.argument("-Shadow=");
                if (size == null || number(size) <= 0) return null;
                Value value = listed(values, Integer.toString(number(size)));
                return value != null ? value : square(number(size));
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                boolean off = id.equals("0");
                if (!off) config.setArgument("-Shadow=", id);
                config.set("XRC_NO_SHADOWS", off ? "1" : "0");
            }
        };
    }

    /** The size a game started with that file has its shadows in, also while they are off. */
    static String shadowSize(RuntimeConfig started) {
        String size = started.argument("-Shadow=");
        return size == null || number(size) <= 0 ? "1024" : Integer.toString(number(size));
    }

    static Value square(int side) {
        return new Value(Integer.toString(side), side + " x " + side);
    }

    /**
     * Anti-aliasing: FXAA, or none, by the Runtime's key; MSAA by an argument of the game's, with the key empty. The
     * game does MSAA 4x when that argument is missing (its own default), and does it under FXAA too when both ask: so
     * both are always written together.
     */
    static Line antiAliasing(List<Value> values) {
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                String fxaa = config.get("XRC_FXAA");
                if (fxaa != null && !fxaa.isEmpty()) return level("fxaa", number(fxaa));
                String msaa = config.argument("-MSAA=");
                return msaa == null ? null : level("msaa", number(msaa));
            }

            private Value level(String method, int n) {
                return listed(values, n < 2 ? "off" : method + (n >= 8 ? 8 : n >= 4 ? 4 : 2));
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                // (another system's methods, in a file brought from there)
                for (String other : new String[] {"XRC_DLSS", "XRC_FSR", "XRC_TAA"}) {
                    if (config.has(other)) config.set(other, "0");
                }
                boolean msaa = id.startsWith("msaa");
                // (none is 1, as the game's menu writes it: empty would mean "the game's own MSAA")
                config.set("XRC_FXAA", msaa ? "" : id.equals("off") ? "1" : id.substring("fxaa".length()));
                config.setArgument("-MSAA=", msaa ? id.substring("msaa".length()) : "0");
            }
        };
    }

    /** Whether a game started with that file does MSAA, which it does 4x by itself when the argument is missing. */
    static boolean startsWithMsaa(RuntimeConfig started) {
        String msaa = started.argument("-MSAA=");
        return msaa == null || number(msaa) > 1;
    }

    /**
     * What the game does about a shader that isn't compiled yet: nothing, or wait up to a tenth of a second in each frame. The second key goes
     * along with the wait: by itself it is as long as the first, and then the Runtime waits that once for all of a new area
     * (pj_await in its vk_d3d9.c).
     */
    static Line shaderWait(List<Value> values) {
        Line wait = key("XRC_VK_PIPE_WAIT_MS", values, text -> number(text) > 0 ? "100" : "0");
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                return wait.read(config);
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                wait.write(config, id);
                if (!id.equals("0")) config.set("XRC_VK_PIPE_BURST_MS", "0");
            }
        };
    }

    /** The voices' language: a key, or else the game's own argument for Japanese. */
    static Line voices(List<Value> values) {
        Line key = key("XRC_VOICE", values, text -> text.equals("jp") ? "japanese" : text.equals("en") ? "english" : text);
        return new Line() {
            @Override
            public Value read(RuntimeConfig config) {
                Value value = key.read(config);
                return value == null && config.argument("-VoiceJPMode") != null ? listed(values, "japanese") : value;
            }

            @Override
            public void write(RuntimeConfig config, String id) {
                key.write(config, id);
            }
        };
    }

    // ---- what a key's text means

    /** A switch that is on from 1 up. */
    static String flag(String text) {
        return number(text) > 0 ? "1" : "0";
    }

    /** A switch that is on unless it is 0. */
    static String flagUnlessZero(String text) {
        return number(text) == 0 ? "0" : "1";
    }

    /** A booster's switch, which the game looks at the first character of (bst_read in its ovr_game.c). */
    static String boosterFlag(String text) {
        return text.startsWith("1") ? "1" : "0";
    }

    /** A number whatever is written round it: the text itself where it isn't one. */
    static String numeral(String text) {
        return Character.isDigit(text.charAt(0)) ? Integer.toString(number(text)) : text;
    }

    /** The game speed, 1 to 8 in quarters (bst_read). */
    static String speed(String text) {
        Matcher decimal = Pattern.compile("^\\s*\\d{1,6}(\\.\\d*)?").matcher(text);
        double asked = decimal.find() ? Double.parseDouble(decimal.group().trim()) : 0;
        return speed((int) Math.max(4, Math.min(32, Math.floor(asked * 4 + 0.5))));
    }

    /** That many quarters, as short as it goes: 1, 1.25, 1.5. */
    static String speed(int quarters) {
        return quarters / 4 + new String[] {"", ".25", ".5", ".75"}[quarters % 4];
    }

    /** C's atoi, which the Runtime reads its numbers with: what a text starts with, else 0. */
    static int number(String text) {
        Matcher digits = Pattern.compile("^\\s*[-+]?\\d+").matcher(text);
        if (!digits.find()) return 0;
        String found = digits.group().trim();
        try {
            return Integer.parseInt(found);
        } catch (NumberFormatException e) { // (more than an int holds)
            return found.startsWith("-") ? Integer.MIN_VALUE : Integer.MAX_VALUE;
        }
    }

    static Value listed(List<Value> values, String id) {
        return values.stream().filter(v -> v.id().equals(id)).findFirst().orElse(null);
    }
}
