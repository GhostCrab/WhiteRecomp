// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Option.Group;
import io.whiterecomp.android.core.Option.Value;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The options over the running game, for the Dock's options page: OptionsTable's, and what the game does about a change.
 * Every change is saved in {@code ff13.cfg} for the next start. The running game is told as well when it goes over to the
 * new value at once; the other changes wait for that start, and the page says so.
 *
 * <p>The Metrics display's button changes its option through here too, on the same thread as the page does.
 *
 * <p>While the game runs, this is the file's one writer: the Launcher writes nothing then, and the Runtime's own menu, which
 * writes there too, can't be opened in a game that takes its options from here (game-hooks/dock.c).
 *
 * <p>A button can have switched a booster without the file knowing (ButtonMap), and Photo Mode is never in the file. For
 * those the page shows what the game says. The game speed is the exception: the page shows the one picked, which its button
 * switches on and off.
 */
public final class PlayingOptions {
    /** The running game: the Build's own hook answers (game-hooks/options.c). */
    public interface Game {
        /** What it has for one of the file's keys now, or will have with its next frame; null while it doesn't know. */
        String option(String key);

        void setOption(String key, String value);

        /**
         * The speed that the speed switch and its button bring from now on, in hundredths: taken at once only while a faster one is
         * on (game-hooks/buttons.c).
         */
        void useSpeed(int hundredths);

        /** The Metrics display is to show this from now on: the App's own, not the game's. */
        void showMetrics(MetricsDisplay.Choice choice);

        /** The Companion's option, "Second screen", is now this: the App's own too. */
        void companionOption(boolean on);

        /** Whether it is away from Orphan's Cradle, with Airship on, after the ending. */
        boolean canReturnToCradle();

        void returnToCradle();
    }

    private final OptionsTable table;
    private final OptionsTable.ConfigFile file;
    private final Game game;
    private RuntimeConfig started; // (the file as the game started with it: until the first change here, as it is)

    /** One for the whole life of the running game: it remembers what that started with. */
    public PlayingOptions(OptionsTable table, OptionsTable.ConfigFile file, Game game) {
        this.table = table;
        this.file = file;
        this.game = game;
    }

    /** Every option, in the page's order. */
    public List<Option> options() {
        return table.whilePlaying();
    }

    /** Each option's value: the one picked, also where the running game doesn't have it yet. */
    public Map<Option, Value> read() throws IOException {
        RuntimeConfig config = now(readFile());
        Map<Option, Value> values = new LinkedHashMap<>();
        for (Option option : options()) values.put(option, option.in(config));
        return values;
    }

    /** Why that option can't be changed now; null when it can. */
    public String locked(Option option) throws IOException {
        return OptionsTable.locked(option, file);
    }

    /** Saves the Player's choice, and has the running game go over to it where it can. */
    public void choose(Option option, Value value) throws IOException {
        if (option.group() == Group.PLAYING) {
            game.setOption(option.runningKey(), value.id());
            return;
        }
        String text = readFile();
        table.choose(file, option, value);
        if (option.group() == Group.METRICS) {
            game.showMetrics(MetricsDisplay.choice(file));
            return;
        }
        if (option.equals(OptionsTable.SECOND_SCREEN)) {
            game.companionOption(value.id().equals("1"));
            return;
        }
        if (!option.takes().atOnce(started, value.id())) return;
        // (its own keys whatever the file said: the game may not have had that. The others are the boosters that go along)
        RuntimeConfig own = new RuntimeConfig("");
        option.line().write(own, value.id());
        Map<String, String> told = own.values();
        RuntimeConfig before = now(text);
        RuntimeConfig after = now(text);
        table.change(after, option, value);
        after.values().forEach((key, now) -> {
            if (!now.equals(before.get(key))) told.put(key, now);
        });
        told.remove(RuntimeConfig.ARGUMENTS); // (the game reads those as it starts alone)
        told.forEach(game::setOption);
    }

    /**
     * The speed picked on the Companion's page "Actions": the option "Game speed", saved as the page does it, but the running game
     * only brings it where {@link #choose} would have it run at it at once, so that the pick never switches a faster speed on.
     */
    public void pickSwitchSpeed(Value value) throws IOException {
        readFile();
        table.choose(file, OptionsTable.GAME_SPEED, value);
        game.useSpeed(Math.round(Float.parseFloat(value.id()) * 100));
        game.setOption(OptionsTable.BOOST, "1"); // (as the file has it now; after the speed, which the hook would take back otherwise)
    }

    /** A press of the button for the Metrics display (game-hooks/buttons.c): one level on, kept as if picked on the page. */
    public void stepMetrics() throws IOException {
        String next = MetricsDisplay.choice(file).level().next().id;
        Option show = OptionsTable.METRICS_SHOW;
        choose(show, show.values().stream().filter(value -> value.id().equals(next)).findFirst().orElseThrow(AssertionError::new));
    }

    /** Whether that value is one the running game doesn't have, and won't before its next start. */
    public boolean waits(Option option, Value value) {
        return started != null && !option.takes().atOnce(started, value.id()) && !value.equals(option.in(started));
    }

    /** Whether every change of that option waits for the next start. */
    public boolean alwaysWaits(Option option) {
        return started != null && option.values().stream().allMatch(value -> waits(option, value) || value.equals(option.in(started)));
    }

    /** The file for the Buttons page (ButtonMap): the running game goes over to what is written there too. */
    public OptionsTable.ConfigFile buttonsFile() {
        return new OptionsTable.ConfigFile() {
            @Override
            public String read() throws IOException {
                return readFile();
            }

            @Override
            public void write(String text) throws IOException {
                RuntimeConfig before = new RuntimeConfig(readFile());
                RuntimeConfig after = new RuntimeConfig(text);
                file.write(text);
                for (String key : new String[] {ButtonMap.KEY, OptionsTable.BOOST}) {
                    String now = after.get(key);
                    if (now != null && !now.equals(before.get(key))) game.setOption(key, now);
                }
            }

            @Override
            public boolean gameRuns() {
                return file.gameRuns();
            }
        };
    }

    public boolean canReturnToCradle() {
        return game.canReturnToCradle();
    }

    public void returnToCradle() {
        game.returnToCradle();
    }

    private String readFile() throws IOException {
        String text = file.read();
        if (started == null) started = new RuntimeConfig(text);
        return text;
    }

    /** That file, with what only the running game knows. */
    private RuntimeConfig now(String text) {
        RuntimeConfig config = new RuntimeConfig(text);
        for (Option option : options()) {
            String running = option.runningKey() == null ? null : game.option(option.runningKey());
            if (running != null) config.set(option.runningKey(), running);
        }
        return config;
    }
}
