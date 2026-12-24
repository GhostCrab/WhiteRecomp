// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which button of the controller does what in the game: the Launcher's Buttons page. It lists the operations, the game's
 * own and the App's (turbo, the boosters' switches, the Metrics display's step), each with the one button that does it, or none. A button has one
 * operation at most, so giving one that is in use swaps the two (the owner's rules, ticket 24).
 *
 * <p>Kept in {@code ff13.cfg} as {@code WHITERECOMP_BUTTONS=a=b,b=a,turbo_a=k98}: the operations whose button isn't the usual
 * one. The Build's own hook reads it as the game starts and after each change (game-hooks/buttons.c, which has the same names: scripts/check.sh
 * compares them). A button is one of the 16 usual ones by its name, {@code k} and Android's key code, {@code s} and the kernel's
 * number where Android has no key code, or {@code none}.
 *
 * <p>Upstream's own keys can't say this: {@code XRC_PAD_MAP} and {@code XRC_BOOST_HOTKEYS} know the 16 usual buttons alone,
 * and no operation without a button. An {@code XRC_PAD_MAP} brought in a file from elsewhere is shown, and taken over
 * with the first change.
 */
public final class ButtonMap {
    static final String KEY = "WHITERECOMP_BUTTONS";
    private static final String UPSTREAM_KEY = "XRC_PAD_MAP";

    /** A button of a controller, or any key that Android reports. */
    public record Button(String id, String label) {
        /**
         * The button of a key event; null when Android gave no number at all.
         *
         * @param keyCode Android's own (KeyEvent.KEYCODE_...), 0 when it has none for this key
         * @param scanCode the kernel's
         */
        public static Button ofKey(int keyCode, int scanCode) {
            switch (keyCode) { // (the usual ones as pad_button in the Runtime's xrc_android.c takes them)
                case 96: return usual("a");
                case 97: return usual("b");
                case 99: return usual("x");
                case 100: return usual("y");
                case 102: return usual("lb");
                case 103: return usual("rb");
                case 104: return usual("lt");
                case 105: return usual("rt");
                case 106: return usual("ls");
                case 107: return usual("rs");
                case 4: case 109: return usual("back");
                case 82: case 108: return usual("start");
                case 19: return usual("up");
                case 20: return usual("down");
                case 21: return usual("left");
                case 22: return usual("right");
                case 0: return scanCode == 0 ? null : extra("s" + scanCode);
                default: return extra("k" + keyCode);
            }
        }

        /** The button that a controller reports as an axis, a trigger or the D-pad; null while none is pressed. */
        public static Button ofAxes(float hatX, float hatY, float leftTrigger, float rightTrigger) {
            if (hatY < -0.5f) return usual("up");
            if (hatY > 0.5f) return usual("down");
            if (hatX < -0.5f) return usual("left");
            if (hatX > 0.5f) return usual("right");
            if (leftTrigger > 0.5f) return usual("lt");
            return rightTrigger > 0.5f ? usual("rt") : null;
        }

        private static Button usual(String id) {
            return USUAL.stream().filter(b -> b.id.equals(id)).findFirst().orElse(null);
        }

        /** By its number: Android doesn't say what is printed on it, and its own names (C, Z) mean nothing on a handheld. */
        private static Button extra(String id) {
            return new Button(id, "Extra button " + (id.charAt(0) == 'k' ? id.substring(1) : id.toUpperCase(Locale.ROOT)));
        }

        private static final Pattern EXTRA = Pattern.compile("[ks][1-9]\\d{0,5}");

        /** As the file has it; null for anything else. */
        private static Button parse(String id) {
            return EXTRA.matcher(id).matches() ? extra(id) : usual(id);
        }
    }

    private static final List<Button> USUAL = Arrays.asList(new Button("a", "A"), new Button("b", "B"), new Button("x", "X"), new Button("y", "Y"),
            new Button("lb", "L1"), new Button("rb", "R1"), new Button("lt", "L2"), new Button("rt", "R2"),
            new Button("back", "Select"), new Button("start", "Start"), new Button("ls", "L3"), new Button("rs", "R3"),
            new Button("up", "D-pad up"), new Button("down", "D-pad down"), new Button("left", "D-pad left"), new Button("right", "D-pad right"));

    /** The headings, in the page's order. */
    public enum Group {
        GAME("The game"),
        TURBO("Turbo"),
        BOOSTERS("Boosters"),
        APP("The app");

        public final String label;

        Group(String label) {
            this.label = label;
        }
    }

    /**
     * Something a button does.
     *
     * @param id its name in the file: the usual button's for the game's own
     * @param usual its button by default; null: none
     */
    public record Operation(String id, Group group, String label, String note, Button usual) {}

    private static final Operation ACCEPT = game("a", "Accept");
    private static final Operation SPEED = new Operation("speed", Group.BOOSTERS, "Game speed on and off", "", null);

    /**
     * The names are what each button was seen to do on the Nova (ticket 24), but Paradigms, which chapter 1 hasn't got yet: two
     * guides name it. L2 and R2 were seen to do nothing, in the field or on the map.
     */
    private static final List<Operation> OPERATIONS = Collections.unmodifiableList(Arrays.asList(
            ACCEPT, game("b", "Cancel"), game("x", "Map"), game("y", "Main menu"),
            game("lb", "Paradigms"), game("rb", "Enemy information"), game("lt", "L2"), game("rt", "R2"),
            game("back", "Minimap"), game("start", "Pause"), onTheMap("ls", "L3"), onTheMap("rs", "R3"),
            game("up", "Up"), game("down", "Down"), game("left", "Left"), game("right", "Right"),
            new Operation("turbo_a", Group.TURBO, "Turbo accept", "Presses Accept 10 times a second while you hold it.", null),
            SPEED,
            booster("stats", "Max stats on and off"),
            booster("one_hit", "One-hit kills on and off"),
            booster("gil", "Max gil on and off"),
            booster("cp", "Max CP on and off"),
            new Operation("cpx", Group.BOOSTERS, "CP multiplier", "Each press goes on: 1x, 2x, 4x, 8x.", null),
            new Operation("drops", Group.BOOSTERS, "Item drops", "Each press goes on: normal, always common, always rare.", null),
            new Operation("metrics", Group.APP, "Metrics on screen", "Each press goes on: off, Minimal, Normal, Full.", null)));

    private static Operation game(String id, String label) {
        Button usual = Button.usual(id);
        return new Operation(id, Group.GAME, label, "Its usual button is " + usual.label() + ".", usual);
    }

    private static Operation onTheMap(String id, String label) {
        return new Operation(id, Group.GAME, label, "On the map: back to where you are.", Button.usual(id));
    }

    private static Operation booster(String id, String label) {
        return new Operation(id, Group.BOOSTERS, label, "While you play, until the game closes.", null);
    }

    /**
     * A line of the page.
     *
     * @param button null: none
     * @param changed whether it isn't the usual one
     */
    public record Row(Operation operation, Button button, String note, boolean changed) {
        /** The button's name, or that there is none. */
        public String value() {
            return button == null ? "None" : button.label();
        }

        /** Whether its button can be taken away: Accept always keeps one. */
        public boolean clearable() {
            return button != null && operation != ACCEPT;
        }
    }

    /** What came of a change. */
    public enum Answer {
        DONE,
        /** Not written: a game runs whose options are changed elsewhere (OptionsTable.ConfigFile.gameRuns). */
        GAME_RUNS,
        /** Not written: it would have left Accept without a button, and the Player with no way to go on. */
        ACCEPT_NEEDS_ONE
    }

    /** Every operation, in the page's order. */
    public List<Row> read(OptionsTable.ConfigFile file) throws IOException {
        RuntimeConfig config = new RuntimeConfig(file.read());
        List<Row> rows = new ArrayList<>();
        buttons(config).forEach((operation, button) -> rows.add(
                new Row(operation, button, note(operation, button, config), !Objects.equals(button, operation.usual()))));
        return rows;
    }

    private static String note(Operation operation, Button button, RuntimeConfig config) {
        if (operation.group() != Group.BOOSTERS) return operation.note();
        // (with no button there is nothing to say: giving one turns Boosters on)
        if (button != null && !OptionsTable.boostersOn(config)) return "Does nothing now: Boosters are off in Options.";
        if (operation != SPEED) return operation.note();
        String speed = OptionsTable.gameSpeed(config);
        // (2x: what the hook takes when none is picked, so that the button never does nothing)
        return speed.equals("1x") ? "Normal at first. A press turns 2x on: pick another speed in Options." : "Normal at first. A press turns " + speed + " on, as picked in Options.";
    }

    /**
     * Gives the operation that button. The one that had it gets this one's old button, or none when it had none. Giving a
     * booster's switch a button turns Boosters on, without which the game takes none of them.
     */
    public Answer give(OptionsTable.ConfigFile file, Operation operation, Button button) throws IOException {
        return change(file, buttons -> give(buttons, operation, button), operation.group() == Group.BOOSTERS);
    }

    /** Takes the operation's button away; never Accept's. */
    public Answer clear(OptionsTable.ConfigFile file, Operation operation) throws IOException {
        if (operation == ACCEPT) return Answer.ACCEPT_NEEDS_ONE;
        return change(file, buttons -> give(buttons, operation, null), false);
    }

    /** Back to the usual button, or to none for an operation without one. */
    public Answer reset(OptionsTable.ConfigFile file, Operation operation) throws IOException {
        return change(file, buttons -> give(buttons, operation, operation.usual()), false);
    }

    /** Every operation back to its default. */
    public Answer resetAll(OptionsTable.ConfigFile file) throws IOException {
        return change(file, buttons -> buttons.replaceAll((operation, button) -> operation.usual()), false);
    }

    private interface Change {
        void in(Map<Operation, Button> buttons);
    }

    private static Answer change(OptionsTable.ConfigFile file, Change change, boolean needsBoosters) throws IOException {
        if (file.gameRuns()) return Answer.GAME_RUNS;
        RuntimeConfig config = new RuntimeConfig(file.read());
        Map<Operation, Button> now = buttons(config);
        Map<Operation, Button> changed = new LinkedHashMap<>(now);
        oneOperationEach(changed);
        change.in(changed);
        if (changed.get(ACCEPT) == null && !changed.containsValue(ACCEPT.usual())) changed.put(ACCEPT, ACCEPT.usual());
        if (changed.get(ACCEPT) == null) return Answer.ACCEPT_NEEDS_ONE;
        if (changed.equals(now)) return Answer.DONE;
        if (config.has(UPSTREAM_KEY)) config.set(UPSTREAM_KEY, "");
        config.set(KEY, text(changed));
        if (needsBoosters) OptionsTable.turnBoostersOn(config);
        file.write(config.text());
        return Answer.DONE;
    }

    /** Of two operations with one button, as a file from elsewhere can have them, the first keeps it. */
    private static void oneOperationEach(Map<Operation, Button> buttons) {
        Set<Button> seen = new HashSet<>();
        for (Operation operation : OPERATIONS) {
            Button button = buttons.get(operation);
            if (button != null && !seen.add(button)) buttons.put(operation, null);
        }
    }

    private static void give(Map<Operation, Button> buttons, Operation operation, Button button) {
        Button old = buttons.get(operation);
        if (Objects.equals(old, button)) return;
        Button left = old; // (what is still to be given to somebody)
        for (Operation other : OPERATIONS) {
            if (button != null && other != operation && button.equals(buttons.get(other))) {
                buttons.put(other, left);
                left = null;
            }
        }
        buttons.put(operation, button);
        for (Operation other : OPERATIONS) { // (nobody took the old one: it works as usual again, if its own operation has none)
            if (left != null && other != operation && left.equals(other.usual()) && buttons.get(other) == null) buttons.put(other, left);
        }
    }

    // ---- the line in the file

    private static final Pattern PAIR = Pattern.compile("([a-z_]+)=([a-z0-9]+)");

    private static Map<Operation, Button> buttons(RuntimeConfig config) {
        Map<Operation, Button> buttons = new LinkedHashMap<>();
        for (Operation operation : OPERATIONS) buttons.put(operation, operation.usual());
        String text = config.get(config.has(KEY) ? KEY : UPSTREAM_KEY);
        for (String pair : (text == null ? "" : text).split(",")) {
            Matcher parts = PAIR.matcher(pair);
            if (!parts.matches()) continue;
            Button button = Button.parse(parts.group(2));
            if (button == null && !parts.group(2).equals("none")) continue;
            for (Operation operation : OPERATIONS) {
                if (operation.id().equals(parts.group(1))) buttons.put(operation, button);
            }
        }
        return buttons;
    }

    private static String text(Map<Operation, Button> buttons) {
        List<String> pairs = new ArrayList<>();
        buttons.forEach((operation, button) -> {
            if (!Objects.equals(button, operation.usual())) pairs.add(operation.id() + "=" + (button == null ? "none" : button.id()));
        });
        return String.join(",", pairs);
    }
}
