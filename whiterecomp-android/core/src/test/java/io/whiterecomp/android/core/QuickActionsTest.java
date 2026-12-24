// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): what the Companion's page "Actions" shows and what its taps do, over a made-up running game
// and ff13.cfg in memory.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.QuickActions.Booster;
import io.whiterecomp.android.core.QuickActions.Shown;
import io.whiterecomp.android.core.QuickActions.Speed;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class QuickActionsTest {
    /** The running game: what it was told, and what only it knows of the boosters. */
    private static final class Game implements Companion.Game, PlayingOptions.Game {
        final List<String> told = new ArrayList<>();
        final Map<String, String> running = new HashMap<>();
        Integer speed = 100;
        boolean held;

        @Override
        public Integer speed() {
            return speed;
        }

        @Override
        public void turbo(boolean on) {}

        @Override
        public void switchSpeed() {}

        @Override
        public boolean held() {
            return held;
        }

        @Override
        public void holdGame(boolean on) {
            held = on;
            told.add(on ? "hold" : "go on");
        }

        @Override
        public void openOptions() {
            told.add("open options");
        }

        @Override
        public boolean film() {
            return false;
        }

        @Override
        public String option(String key) {
            return running.get(key);
        }

        @Override
        public void setOption(String key, String value) {
            told.add(key + "=" + value);
            running.put(key, value);
        }

        @Override
        public void useSpeed(int hundredths) {
            told.add("use speed " + hundredths);
        }

        @Override
        public void showMetrics(MetricsDisplay.Choice choice) {}

        @Override
        public void companionOption(boolean on) {}

        @Override
        public boolean canReturnToCradle() {
            return false;
        }

        @Override
        public void returnToCradle() {}
    }

    private static final class File implements OptionsTable.ConfigFile {
        String text = "";

        @Override
        public String read() {
            return text;
        }

        @Override
        public void write(String now) {
            text = now;
        }

        @Override
        public boolean gameRuns() {
            return false;
        }
    }

    private final Game game = new Game();
    private final File file = new File();
    private final Companion companion = up();
    private final QuickActions actions = new QuickActions(companion, new PlayingOptions(new OptionsTable(1920, 1080, true), file, game));

    private Companion up() {
        Companion made = new Companion(game, true);
        made.screen(true);
        made.front(true);
        made.drawn();
        return made;
    }

    private Booster booster(String name) throws IOException {
        return actions.shown().boosters().stream().filter(b -> b.option().label().equals(name)).findFirst().orElseThrow(AssertionError::new);
    }

    private String picked() throws IOException {
        return actions.shown().speeds().stream().filter(Speed::picked).map(s -> s.value().label()).collect(Collectors.joining());
    }

    @Test
    void hasASwitchForEachBoosterAndNoneForTheSpeedOrTheMasterSwitch() throws IOException {
        assertEquals(List.of("Max stats", "One-hit kills", "Max gil", "Max CP", "CP multiplier", "Item drops"),
                actions.shown().boosters().stream().map(b -> b.option().label()).collect(Collectors.toList()));
        assertFalse(booster("Max stats").lit());
    }

    @Test
    void offersTheSpeedsAboveNormalWithTwoTimesWhileNoneIsPicked() throws IOException {
        List<Speed> speeds = actions.shown().speeds();
        assertEquals("1.25x", speeds.get(0).value().label());
        assertEquals("8x", speeds.get(speeds.size() - 1).value().label());
        assertEquals("2x", picked());
    }

    @Test
    void aPickedSpeedIsSavedAndStepsGoOneAtATimeAndStopAtTheEnds() throws IOException {
        actions.pickSpeed(actions.shown().speeds().get(0).value());
        assertEquals("1.25x", picked());
        game.told.clear();
        actions.stepSpeed(-1);
        assertEquals(List.of(), game.told);
        actions.stepSpeed(1);
        assertEquals("1.5x", picked());
        assertTrue(game.told.contains("use speed 150"));
    }

    @Test
    void aBoosterTapGoesOnByOneValueForTheGameAndTheNextStart() throws IOException {
        actions.tapBooster(booster("Max stats").option());
        assertTrue(game.told.contains("XRC_BOOST_STATS=1"));
        assertTrue(file.text.contains("XRC_BOOST_STATS=1\n"));
        assertEquals("On", booster("Max stats").state());
        actions.tapBooster(booster("Max stats").option());
        assertEquals("Off", booster("Max stats").state());
        actions.tapBooster(booster("CP multiplier").option());
        assertEquals("2x", booster("CP multiplier").state());
    }

    @Test
    void aBoosterChangedByAButtonOrTheDockIsShownAsTheGameHasIt() throws IOException {
        game.running.put("XRC_BOOST_GIL", "1");
        assertEquals("On", booster("Max gil").state());
        assertTrue(booster("Max gil").lit());
    }

    @Test
    void showsThatTheGameIsPaused() throws IOException {
        actions.tapPause();
        assertTrue(actions.shown().paused());
        actions.tapPause();
        assertFalse(actions.shown().paused());
        actions.tapOptions();
        assertEquals(List.of("hold", "go on", "open options"), game.told);
    }

    @Test
    void aGameBuiltBeforeThisIsNotReadOrTold() throws IOException {
        game.speed = null;
        Shown shown = actions.shown();
        assertFalse(shown.usable());
        assertTrue(shown.boosters().isEmpty());
        actions.tapPause();
        actions.tapOptions();
        assertEquals(List.of(), game.told);
    }
}
