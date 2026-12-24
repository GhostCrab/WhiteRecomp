// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the options over a running game. What is saved in an in-memory ff13.cfg, what the game is told, and
// what the page says about the rest.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.whiterecomp.android.core.Option.Group;
import io.whiterecomp.android.core.Option.Value;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class PlayingOptionsTest {
    private static final String STARTED = "XRC_VK_DRIVER=turnip\nXRC_FPS=60\nXRC_FXAA=4\nXRC_GAME_ARGS=-MSAA=0\n";

    private final OptionsTableTest.FakeConfig file = new OptionsTableTest.FakeConfig(STARTED);
    private final Map<String, String> running = new HashMap<>(); // (what the game says it has)
    private final List<String> told = new ArrayList<>();
    private final PlayingOptions playing = new PlayingOptions(new OptionsTable(1280, 960), file, new PlayingOptions.Game() {
        @Override
        public String option(String key) {
            return running.get(key);
        }

        @Override
        public void useSpeed(int hundredths) {
            told.add("use speed " + hundredths);
        }

        @Override
        public void setOption(String key, String value) {
            told.add(key + "=" + value);
            running.put(key, value);
        }

        @Override
        public void companionOption(boolean on) {
            told.add(on ? "Companion on" : "Companion off");
        }

        @Override
        public void showMetrics(MetricsDisplay.Choice choice) {
            told.add("metrics " + choice.level() + (choice.style() == MetricsDisplay.Style.PILL ? " pill" : ""));
        }

        @Override
        public boolean canReturnToCradle() {
            return false;
        }

        @Override
        public void returnToCradle() {
            told.add("return");
        }
    });

    private Option option(String label) {
        return playing.options().stream().filter(o -> o.label().equals(label)).findFirst().orElseThrow(() -> new AssertionError("no option " + label));
    }

    private Value value(String label, String value) {
        return option(label).values().stream().filter(v -> v.label().equals(value)).findFirst()
                .orElseThrow(() -> new AssertionError(label + " has no value " + value));
    }

    private String shown(String label) throws IOException {
        return playing.read().get(option(label)).label();
    }

    /** Picks it, and gives what the game was told of it. */
    private List<String> pick(String label, String value) throws IOException {
        told.clear();
        playing.choose(option(label), value(label, value));
        assertEquals(value, shown(label));
        return List.copyOf(told);
    }

    private boolean waits(String label, String value) throws IOException {
        playing.read();
        return playing.waits(option(label), value(label, value));
    }

    // ---- the speed picked on the Companion

    @Test
    void theSpeedPickedForTheSwitchIsSavedAndSwitchesNothingOn() throws IOException {
        told.clear();
        playing.pickSwitchSpeed(value("Game speed", "4x"));
        assertEquals(List.of("use speed 400", "XRC_BOOST=1"), told);
        assertEquals("4x", shown("Game speed"));
    }

    // ---- the App's own

    @Test
    void theMetricsDisplayIsTheAppsToChangeAndTheGameIsntTold() throws IOException {
        assertEquals("Off", shown("Show"));
        assertEquals(List.of("metrics MINIMAL"), pick("Show", "Minimal"));
        assertTrue(file.text.contains("WHITERECOMP_METRICS=minimal\n"));
        assertEquals(List.of("metrics OFF"), pick("Show", "Off"));
        assertFalse(waits("Show", "Minimal"));
    }

    @Test
    void theMetricsStyleIsATableUntilAPillIsPickedAndTakesEffectAtOnce() throws IOException {
        assertEquals("Table", shown("Style"));
        pick("Show", "Normal");
        assertEquals(List.of("metrics NORMAL pill"), pick("Style", "Pill"));
        assertTrue(file.text.contains("WHITERECOMP_METRICS_STYLE=pill\n"));
        assertEquals(List.of("metrics NORMAL"), pick("Style", "Table"));
        assertFalse(waits("Style", "Pill"));
    }

    @Test
    void placeSizeAndCustomsItemsTakeEffectAtOnce() throws IOException {
        pick("Show", "Normal");
        assertEquals("Top right", shown("Place"));
        assertEquals("100%", shown("Size"));
        assertEquals(List.of("metrics NORMAL"), pick("Place", "Bottom left"));
        assertEquals(List.of("metrics NORMAL"), pick("Size", "200%"));
        assertTrue(file.text.contains("WHITERECOMP_METRICS_PLACE=bottom-left\nWHITERECOMP_METRICS_SIZE=200\n"), file.text);
        assertEquals(List.of("metrics CUSTOM"), pick("Show", "Custom"));
        assertEquals(List.of("metrics CUSTOM"), pick("GPU", "On"));
        for (String[] each : new String[][] {{"Place", "Top left"}, {"Size", "75%"}, {"GPU", "Off"}}) assertFalse(waits(each[0], each[1]));
    }

    // ---- at once, or at the next start

    @Test
    void aChangeIsSavedAndTheGameIsTold() throws IOException {
        assertEquals(List.of("XRC_FPS=30"), pick("Frame rate", "30"));
        assertEquals(STARTED.replace("FPS=60", "FPS=30"), file.text);
        assertFalse(waits("Frame rate", "120"));
    }

    @Test
    void theseWaitForTheNextStartAndAreSavedAllTheSame() throws IOException {
        playing.read();
        List<String> waiting = playing.options().stream().filter(playing::alwaysWaits).map(Option::label).collect(Collectors.toList());
        assertEquals(List.of("Resolution", "Graphics driver", "Something that isn't ready", "Voices", "Text"), waiting);
        assertEquals(List.of(), pick("Resolution", "640 x 480"));
        assertEquals(List.of(), pick("Text", "French"));
        assertEquals(STARTED + "XRC_RESOLUTION=640x480\nXRC_LANGUAGE=french\n", file.text);
        assertTrue(waits("Resolution", "640 x 480"));
        assertFalse(waits("Resolution", "1280 x 960")); // (what it runs with)
    }

    @Test
    void everyOtherOptionTellsTheGameItsOwnLines() throws IOException {
        playing.read();
        for (Option option : playing.options()) {
            if (playing.alwaysWaits(option)) continue;
            for (Value value : option.values()) {
                told.clear();
                playing.choose(option, value);
                assertEquals(playing.waits(option, value), told.isEmpty(), option.label() + " " + value.label());
                assertTrue(told.stream().noneMatch(line -> line.startsWith("XRC_GAME_ARGS")), option.label());
            }
        }
    }

    @Test
    void shadowsGoOffAndOnAtOnceButTheirSizeWaits() throws IOException {
        assertEquals(List.of("XRC_NO_SHADOWS=1"), pick("Shadows", "Off"));
        assertEquals(List.of(), pick("Shadows", "2048 x 2048"));
        assertTrue(waits("Shadows", "2048 x 2048"));
        assertFalse(playing.alwaysWaits(option("Shadows")));
        // (the file says on already, and the game still has them off)
        assertEquals(List.of("XRC_NO_SHADOWS=0"), pick("Shadows", "1024 x 1024"));
        assertFalse(waits("Shadows", "1024 x 1024"));
    }

    @Test
    void shadowsOffFromTheStartComeBackInTheSizeTheGameHas() throws IOException {
        file.text = "XRC_NO_SHADOWS=1\nXRC_GAME_ARGS=-Shadow=2048 -MSAA=0\n";
        assertTrue(waits("Shadows", "1024 x 1024"));
        assertEquals(List.of("XRC_NO_SHADOWS=0"), pick("Shadows", "2048 x 2048"));
    }

    @Test
    void fxaaIsAtOnceAndMsaaWaits() throws IOException {
        assertEquals(List.of("XRC_FXAA=8"), pick("Anti-aliasing", "FXAA 8x"));
        assertEquals(List.of(), pick("Anti-aliasing", "MSAA 4x"));
        assertTrue(waits("Anti-aliasing", "MSAA 4x"));
        assertEquals(List.of("XRC_FXAA=1"), pick("Anti-aliasing", "Off"));
        assertEquals("XRC_VK_DRIVER=turnip\nXRC_FPS=60\nXRC_FXAA=1\nXRC_GAME_ARGS=-MSAA=0\n", file.text);
    }

    @Test
    void aGameThatStartedWithMsaaKeepsIt() throws IOException {
        file.text = "XRC_FXAA=\nXRC_GAME_ARGS=-MSAA=4\n";
        playing.read();
        assertTrue(playing.alwaysWaits(option("Anti-aliasing")));
        assertEquals(List.of(), pick("Anti-aliasing", "FXAA 4x"));
        assertFalse(waits("Anti-aliasing", "MSAA 4x"));
    }

    // ---- boosters

    @Test
    void aBoosterIsKeptAndBringsBoostersAlong() throws IOException {
        assertEquals(List.of("XRC_BOOST_STATS=1", "XRC_BOOST=1"), pick("Max stats", "On"));
        assertEquals(STARTED + "XRC_BOOST_STATS=1\nXRC_BOOST=1\n", file.text);
        assertEquals(List.of("XRC_BOOST_SPEED=2.5"), pick("Game speed", "2.5x"));
    }

    @Test
    void aBoosterSwitchedByItsButtonShowsAndIsNotSaved() throws IOException {
        file.text = STARTED + "XRC_BOOST=1\n";
        running.put("XRC_BOOST_GIL", "1");
        running.put("XRC_BOOST_CPX", "4");
        assertEquals("On", shown("Max gil"));
        assertEquals("4x", shown("CP multiplier"));
        assertEquals(List.of("XRC_BOOST_STATS=1"), pick("Max stats", "On"));
        assertEquals(STARTED + "XRC_BOOST=1\nXRC_BOOST_STATS=1\n", file.text);
        assertEquals(List.of("XRC_BOOST_GIL=0"), pick("Max gil", "Off")); // (from what it shows)
    }

    @Test
    void boostersOffTurnsOffThoseTheirButtonsSwitchedOnToo() throws IOException {
        file.text = "XRC_BOOST=1\nXRC_BOOST_SPEED=4\n";
        running.put("XRC_BOOST_GIL", "1");
        running.put("XRC_BOOST_STATS", "0");
        assertEquals(Set.of("XRC_BOOST=0", "XRC_BOOST_SPEED=1", "XRC_BOOST_GIL=0"), Set.copyOf(pick("Boosters", "Off")));
        assertEquals("XRC_BOOST=0\nXRC_BOOST_SPEED=1\n", file.text);
        assertEquals("Off", shown("Max gil"));
    }

    /** Presses the metrics' button once; gives what the game was told, after a look at what the file and the page say. */
    private List<String> step() throws IOException {
        told.clear();
        playing.stepMetrics();
        return List.copyOf(told);
    }

    @Test
    void eachPressOfTheMetricsButtonIsKeptAndShownAsIfPickedOnThePage() throws IOException {
        assertEquals(List.of("metrics MINIMAL"), step());
        assertEquals("Minimal", shown("Show"));
        assertEquals(STARTED + "WHITERECOMP_METRICS=minimal\n", file.text);
        assertEquals(List.of("metrics NORMAL"), step());
        assertEquals("Normal", shown("Show"));
        assertEquals(List.of("metrics FULL"), step());
        assertEquals("Full", shown("Show"));
        assertEquals(List.of("metrics OFF"), step());
        assertEquals("Off", shown("Show"));
        assertEquals(STARTED + "WHITERECOMP_METRICS=off\nWHITERECOMP_METRICS_LAST=full\n", file.text);
    }

    /** Story 17: a press that hides the display leaves what was seen. */
    @Test
    void customPickedAfterThePressHidTheDisplayBeginsWithWhatWasSeen() throws IOException {
        pick("Show", "Full");
        assertEquals(List.of("metrics OFF"), step());
        pick("Show", "Custom");
        assertEquals("On", shown("Driver"));
    }

    @Test
    void aPressGoesOnFromWhatWasPickedOnThePage() throws IOException {
        pick("Show", "Normal");
        assertEquals(List.of("metrics FULL"), step());
    }

    @Test
    void aPressChangesTheLevelAndThePillStays() throws IOException {
        pick("Style", "Pill");
        for (String level : new String[] {"MINIMAL", "NORMAL", "FULL", "OFF", "MINIMAL"}) {
            assertEquals(List.of("metrics " + level + " pill"), step());
            assertEquals("Pill", shown("Style"));
            assertTrue(file.text.contains("WHITERECOMP_METRICS_STYLE=pill\n"));
            assertTrue(file.text.contains("WHITERECOMP_METRICS=" + level.toLowerCase(Locale.ROOT) + "\n"));
        }
    }

    @Test
    void customGoesToOffAtAPressAndItsItemsAreThereWhenItIsPickedAgain() throws IOException {
        pick("Show", "Full");
        pick("Show", "Custom");
        pick("GPU", "Off");
        assertEquals(List.of("metrics OFF"), step());
        assertEquals(List.of("metrics MINIMAL"), step());
        pick("Show", "Custom");
        assertEquals("Off", shown("GPU"));
        assertEquals("On", shown("Driver"));
    }

    /** Also from a level that isn't a step, such as Custom (ticket 49), which goes to off. */
    @Test
    void fromEveryLevelThePressGoesOneOn() {
        for (MetricsDisplay.Level level : MetricsDisplay.Level.values()) {
            MetricsDisplay.Level next;
            switch (level) {
                case OFF: next = MetricsDisplay.Level.MINIMAL; break;
                case MINIMAL: next = MetricsDisplay.Level.NORMAL; break;
                case NORMAL: next = MetricsDisplay.Level.FULL; break;
                default: next = MetricsDisplay.Level.OFF;
            }
            assertEquals(next, level.next(), level.label);
        }
    }

    // ---- only while playing

    @Test
    void photoModeIsTheGamesAloneAndNeverSaved() throws IOException {
        assertEquals(List.of("Free camera", "Cinematography"),
                playing.options().stream().filter(o -> o.group() == Group.PLAYING).map(Option::label).collect(Collectors.toList()));
        assertEquals("Off", shown("Free camera"));
        assertEquals(List.of("XRC_FREE_CAMERA=1"), pick("Free camera", "On"));
        assertEquals(List.of("XRC_CINEMA=1"), pick("Cinematography", "On"));
        assertEquals(0, file.writes);
        assertTrue(new OptionsTable(1280, 960).options().stream().noneMatch(o -> o.group() == Group.PLAYING));
    }

    // ---- the file

    @Test
    void linesThatCameMeanwhileStay() throws IOException {
        playing.read();
        file.text = STARTED + "XRC_FOV=120\n# mine\n";
        pick("Vibration", "Off");
        assertEquals(STARTED + "XRC_FOV=120\n# mine\nXRC_VIBRATION=0\n", file.text);
    }

    @Test
    void whatCannotBeSavedIsNotToldEither() {
        PlayingOptions unsaved = new PlayingOptions(new OptionsTable(1280, 960), new OptionsTable.ConfigFile() {
            @Override
            public String read() {
                return STARTED;
            }

            @Override
            public void write(String text) throws IOException {
                throw new IOException("full");
            }

            @Override
            public boolean gameRuns() {
                return false;
            }
        }, new PlayingOptions.Game() {
            @Override
            public String option(String key) {
                return null;
            }

            @Override
            public void setOption(String key, String value) {
                told.add(key);
            }

            @Override
            public void useSpeed(int hundredths) {}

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
        });
        assertThrows(IOException.class, () -> unsaved.choose(option("Vibration"), value("Vibration", "Off")));
        assertEquals(List.of(), told);
    }

    @Test
    void theSecondScreenIsTheAppsToChangeAndTheGameIsntTold() throws IOException {
        PlayingOptions withTwo = new PlayingOptions(new OptionsTable(1920, 1080, true), file, new PlayingOptions.Game() {
            @Override
            public String option(String key) {
                return null;
            }

            @Override
            public void setOption(String key, String value) {
                told.add(key + "=" + value);
            }

            @Override
            public void useSpeed(int hundredths) {}

            @Override
            public void showMetrics(MetricsDisplay.Choice choice) {}

            @Override
            public void companionOption(boolean on) {
                told.add(on ? "Companion on" : "Companion off");
            }

            @Override
            public boolean canReturnToCradle() {
                return false;
            }

            @Override
            public void returnToCradle() {}
        });
        Option second = withTwo.options().stream().filter(o -> o.label().equals("Second screen")).findFirst().orElseThrow();
        withTwo.choose(second, second.values().get(0));
        withTwo.choose(second, second.values().get(1));
        assertEquals(List.of("Companion off", "Companion on"), told);
        assertTrue(file.text.contains("WHITERECOMP_SECOND_SCREEN=1\n"));
    }

    @Test
    void theButtonsPageTellsTheGameToo() throws IOException {
        ButtonMap map = new ButtonMap();
        ButtonMap.Operation speed = map.read(playing.buttonsFile()).stream().map(ButtonMap.Row::operation).filter(o -> o.id().equals("speed")).findFirst().orElseThrow();
        assertEquals(ButtonMap.Answer.DONE, map.give(playing.buttonsFile(), speed, ButtonMap.Button.ofKey(98, 306)));
        assertEquals(List.of("WHITERECOMP_BUTTONS=speed=k98", "XRC_BOOST=1"), told);
        assertEquals(STARTED + "WHITERECOMP_BUTTONS=speed=k98\nXRC_BOOST=1\n", file.text);
        told.clear();
        map.resetAll(playing.buttonsFile());
        assertEquals(List.of("WHITERECOMP_BUTTONS="), told);
    }
}
