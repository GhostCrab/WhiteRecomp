// SPDX-License-Identifier: GPL-3.0-or-later
// Seam 1 (the core behind its ports): the options read from, and written to, an in-memory ff13.cfg.
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class OptionsTableTest {
    /** An ff13.cfg in memory; text null: no such file yet. */
    static final class FakeConfig implements OptionsTable.ConfigFile {
        String text;
        int writes;
        boolean gameRuns;

        FakeConfig(String text) {
            this.text = text;
        }

        @Override
        public String read() {
            return text == null ? "" : text;
        }

        @Override
        public void write(String newText) {
            text = newText;
            writes++;
        }

        @Override
        public boolean gameRuns() {
            return gameRuns;
        }
    }

    /** What the App writes at Play into a file without a word about graphics. */
    private static final String AT_PLAY = "XRC_VK_DRIVER=turnip\nXRC_RESOLUTION=1280x960\nXRC_FXAA=4\nXRC_GAME_ARGS=-MSAA=0\nXRC_VK_ANISO=16\nXRC_VK_PLIST_SEED=starter-list.bin\n";

    private final OptionsTable table = new OptionsTable(1280, 960); // (the Nova's screen)

    private Option option(String label) {
        return table.options().stream().filter(o -> o.label().equals(label)).findFirst()
                .orElseThrow(() -> new AssertionError("no option " + label));
    }

    /** What the App's screen shows for that option with {@code text} as the file. */
    private String shown(String label, String text) throws IOException {
        return table.read(new FakeConfig(text)).get(option(label)).label();
    }

    /** The file after the Player picked that value. */
    private String after(String text, String label, String value) throws IOException {
        FakeConfig config = new FakeConfig(text);
        Option option = option(label);
        Option.Value picked = option.values().stream().filter(v -> v.label().equals(value)).findFirst()
                .orElseThrow(() -> new AssertionError(label + " has no value " + value));
        assertTrue(table.choose(config, option, picked));
        assertEquals(value, table.read(config).get(option).label(), label + " is read back");
        return config.text;
    }

    private String atPlay(String text) throws IOException {
        FakeConfig config = new FakeConfig(text);
        table.prepareForPlay(config);
        return config.text;
    }

    // ---- the table

    @Test
    void everyOptionShowsItsDefaultWithNoConfigYet() throws IOException {
        table.read(new FakeConfig(null)).forEach((option, value) -> assertEquals(option.standard(), value, option.label()));
    }

    @Test
    void everyValueOfEveryOptionIsReadBackAsWritten() throws IOException {
        for (Option option : table.options()) {
            assertTrue(option.values().contains(option.standard()), option.label());
            for (Option.Value value : option.values()) {
                FakeConfig config = new FakeConfig("XRC_MENU_KEYS=XRC_FPS\n");
                table.choose(config, option, value);
                assertEquals(value, table.read(config).get(option), option.label());
                assertTrue(config.text.startsWith("XRC_MENU_KEYS=XRC_FPS\n"), option.label());
            }
        }
    }

    @Test
    void theOptionsHaveNamesOfTheirOwn() {
        List<Option> options = table.options();
        assertEquals(options.size(), options.stream().map(Option::label).distinct().count());
    }

    @Test
    void theFirstScreenIsTheOnesTheOwnerPicked() {
        assertEquals(List.of("Resolution", "Frame rate", "Shadows", "Anti-aliasing", "Boosters", "Game speed", "Max stats",
                "One-hit kills", "Max gil", "Max CP", "CP multiplier", "Item drops", "Voices", "Text", "Show", "Style",
                "FPS", "Graph", "1% low", "Frame time", "GPU", "CPU", "Temperature", "Power", "Battery", "Memory", "Driver", "Place", "Size"),
                table.options().stream().filter(o -> !o.advanced()).map(Option::label).collect(Collectors.toList()));
    }

    @Test
    void theSecondScreenHasARowOnADeviceWithOneAloneAndIsOnByDefault() throws IOException {
        assertTrue(table.options().stream().noneMatch(o -> o.label().equals("Second screen")), "one screen");
        OptionsTable two = new OptionsTable(1920, 1080, true);
        Option second = two.options().stream().filter(o -> o.label().equals("Second screen")).findFirst().orElseThrow();
        assertFalse(second.advanced());
        assertEquals("On", two.read(new FakeConfig(null)).get(second).label());
        assertTrue(OptionsTable.secondScreenOn(new FakeConfig(null)));
        FakeConfig config = new FakeConfig("XRC_FPS=30\n");
        two.choose(config, second, second.values().get(0));
        assertEquals("XRC_FPS=30\nWHITERECOMP_SECOND_SCREEN=0\n", config.text);
        assertFalse(OptionsTable.secondScreenOn(config));
        assertEquals("", OptionsTable.companionPin(config));
        OptionsTable.keepCompanionPin(config, "METRICS");
        assertEquals("METRICS", OptionsTable.companionPin(config));
        assertEquals("XRC_FPS=30\nWHITERECOMP_SECOND_SCREEN=0\nWHITERECOMP_COMPANION_PIN=METRICS\n", config.text);
        OptionsTable.keepCompanionPin(config, "");
        assertEquals("", OptionsTable.companionPin(config));
    }

    @Test
    void whatUpstreamLeavesOutOnAndroidIsNotOffered() throws IOException {
        for (Option option : table.options()) {
            for (Option.Value value : option.values()) {
                assertFalse(after("", option.label(), value.label()).matches(
                        "(?s).*XRC_(TAA|FSR|DLSS|HDR|FULLSCREEN|DISPLAY|WINDOW_SIZE|MOUSE_CONFINE|VK_GPU|INTERNAL_RES).*"), option.label());
            }
        }
    }

    @Test
    void noOptionNeedsANewBuildYet() { // (Upstream's Build options come with ticket 19)
        assertTrue(table.options().stream().noneMatch(Option::needsRebuild));
    }

    // ---- reading what the game's own menu, or a person, wrote

    @Test
    void whatTheGamesMenuWritesIsShown() throws IOException {
        // (as the Runtime's cfg_write leaves it: the changed keys, and the list of them)
        String menu = "XRC_VK_DRIVER=turnip\nXRC_FPS=30\nXRC_FXAA=2\nXRC_TAA=0\nXRC_FSR=0\nXRC_DLSS=0\nXRC_FOV=115\n"
                + "XRC_NO_SHADOWS=1\nXRC_NO_AUDIO=1\nXRC_VIBRATION=0\nXRC_MOVIE_COLORS=original\nXRC_VK_HALF_FX=2\n"
                + "XRC_MENU_KEYS=XRC_FPS,XRC_FXAA,XRC_TAA,XRC_FSR,XRC_DLSS,XRC_FOV\n";
        assertEquals("30", shown("Frame rate", menu));
        assertEquals("FXAA 2x", shown("Anti-aliasing", menu));
        assertEquals("115%", shown("Field of view", menu));
        assertEquals("Off", shown("Shadows", menu));
        assertEquals("Off", shown("Sound", menu));
        assertEquals("Off", shown("Vibration", menu));
        assertEquals("Original", shown("Cutscene colors", menu));
        assertEquals("Quarter", shown("Effects resolution", menu));
    }

    @Test
    void aValueOutOfRangeIsShownAsTheGamesMenuTakesIt() throws IOException {
        assertEquals("150%", shown("Field of view", "XRC_FOV=900\n"));
        assertEquals("80%", shown("Field of view", "XRC_FOV=-3\n"));
        assertEquals("103%", shown("Field of view", "XRC_FOV=103\n")); // (between two steps, and used as it is)
        assertEquals("100%", shown("Field of view", "XRC_FOV=\n"));
        assertEquals("60", shown("Frame rate", "XRC_FPS=75\n"));
        assertEquals("The screen's rate (VSync)", shown("Frame rate", "XRC_FPS=max\n"));
        assertEquals("16x", shown("Anisotropic filtering", "XRC_VK_ANISO=8\n"));
        assertEquals("Full", shown("Effects resolution", "XRC_VK_HALF_FX=7\n"));
        assertEquals("On", shown("Vibration", "XRC_VIBRATION=2\n"));
        assertEquals("Off", shown("Stretch to fill", "XRC_STRETCH=yes\n"));
        assertEquals("Off", shown("Hardcore mode", "XRC_HARDCORE=9\n"));
        assertEquals("English", shown("Text", "XRC_LANGUAGE=klingon\n"));
        assertEquals("8x", shown("Game speed", "XRC_BOOST_SPEED=99\n"));
        assertEquals("1x", shown("Game speed", "XRC_BOOST_SPEED=fast\n"));
        assertEquals("1.25x", shown("Game speed", "XRC_BOOST_SPEED=1.3\n"));
        assertEquals("1x", shown("CP multiplier", "XRC_BOOST_CPX=3\n"));
        assertEquals("Auto", shown("On-screen buttons", "XRC_TOUCH=5\n"));
        assertEquals("Off", shown("On-screen buttons", "XRC_TOUCH=no\n"));
    }

    // ---- resolution

    private static List<String> labels(List<Option.Value> values) {
        return values.stream().map(Option.Value::label).collect(Collectors.toList());
    }

    @Test
    void theResolutionsAreTheScreensShapeAndItsOwnSizeTheDefault() {
        Option nova = option("Resolution");
        assertEquals("1280 x 960", nova.standard().label());
        assertEquals(List.of("640 x 480", "800 x 600", "960 x 720", "1024 x 768", "1280 x 960", "1440 x 1080",
                "1600 x 1200", "1920 x 1440", "2048 x 1536"), labels(nova.values()));
        assertTrue(labels(nova.others()).containsAll(List.of("1280 x 720", "1920 x 1080", "1280 x 800")));
        assertTrue(nova.values().stream().noneMatch(nova.others()::contains));
    }

    @Test
    void aWideScreenHeldUprightIsAWideScreen() {
        Option wide = new OptionsTable(1080, 1920).options().get(0);
        assertEquals("1920 x 1080", wide.standard().label());
        assertEquals(List.of("640 x 360", "854 x 480", "960 x 540", "1280 x 720", "1600 x 900", "1920 x 1080", "2560 x 1440"), labels(wide.values()));
    }

    @Test
    void aScreenOfAnUncommonShapeGetsFractionsOfItsOwnSize() {
        Option square = new OptionsTable(1240, 1080).options().get(0);
        assertEquals("1240 x 1080", square.standard().label());
        assertEquals(List.of("620 x 540", "930 x 810", "1240 x 1080", "1550 x 1350", "1860 x 1620"), labels(square.values()));
    }

    @Test
    void aSizeOfAnotherShapeIsReadBackToo() throws IOException {
        Option resolution = option("Resolution");
        FakeConfig config = new FakeConfig("");
        for (Option.Value value : resolution.others()) {
            table.choose(config, resolution, value);
            assertEquals(value, table.read(config).get(resolution));
        }
    }

    @Test
    void aResolutionSetByHandIsShownAndKept() throws IOException {
        assertEquals("1000 x 750", shown("Resolution", "XRC_RESOLUTION=1000x750\n"));
        assertEquals("1600 x 900", shown("Resolution", "XRC_GAME_ARGS=-Width=1600 -Height=900\n"));
        assertEquals("1280 x 960", shown("Resolution", "XRC_RESOLUTION=100x50\n")); // (too small for the Runtime)
        assertEquals("1280 x 960", shown("Resolution", "XRC_RESOLUTION=huge\n"));
    }

    // ---- shadows and anti-aliasing, which are the game's own arguments too

    @Test
    void shadowsTurnedOffKeepTheirSizeForTheGamesMenu() throws IOException {
        String sized = after("XRC_GAME_ARGS=-VoiceJPMode\n", "Shadows", "2048 x 2048");
        assertEquals("XRC_GAME_ARGS=-VoiceJPMode -Shadow=2048\nXRC_NO_SHADOWS=0\n", sized);
        String off = after(sized, "Shadows", "Off");
        assertEquals("XRC_GAME_ARGS=-VoiceJPMode -Shadow=2048\nXRC_NO_SHADOWS=1\n", off);
        assertEquals("2048 x 2048", shown("Shadows", off.replace("XRC_NO_SHADOWS=1", "XRC_NO_SHADOWS=0")));
    }

    @Test
    void fxaaAndMsaaNeverRunTogether() throws IOException {
        String msaa = after("", "Anti-aliasing", "MSAA 4x");
        assertEquals("XRC_FXAA=\nXRC_GAME_ARGS=-MSAA=4\n", msaa);
        assertEquals("XRC_FXAA=8\nXRC_GAME_ARGS=-MSAA=0\n", after(msaa, "Anti-aliasing", "FXAA 8x"));
        assertEquals("XRC_FXAA=1\nXRC_GAME_ARGS=-MSAA=0\n", after(msaa, "Anti-aliasing", "Off"));
    }

    @Test
    void aMethodAndroidHasNotGoesWhenAnotherIsPicked() throws IOException {
        assertEquals("XRC_DLSS=0\nXRC_TAA=0\nXRC_FXAA=2\nXRC_GAME_ARGS=-MSAA=0\n", after("XRC_DLSS=1\nXRC_TAA=1\n", "Anti-aliasing", "FXAA 2x"));
    }

    // ---- what isn't compiled yet when it is to be drawn

    @Test
    void theGameWaitsUpToATenthOfASecondForEachFrame() throws IOException {
        // (the second line: without it the Runtime waits that long once, and lets the rest of a new area pop in)
        String waits = after("", "Something that isn't ready", "The game waits");
        assertEquals("XRC_VK_PIPE_WAIT_MS=100\nXRC_VK_PIPE_BURST_MS=0\n", waits);
        assertEquals("XRC_VK_PIPE_WAIT_MS=0\nXRC_VK_PIPE_BURST_MS=0\n", after(waits, "Something that isn't ready", "Appears when it is"));
    }

    @Test
    void aWaitSetByHandIsShownAsOne() throws IOException {
        assertEquals("The game waits", shown("Something that isn't ready", "XRC_VK_PIPE_WAIT_MS=20\n"));
        assertEquals("Appears when it is", shown("Something that isn't ready", "XRC_VK_PIPE_WAIT_MS=-1\n"));
    }

    // ---- boosters

    @Test
    void aBoosterTurnedOnTurnsBoostersOn() throws IOException {
        assertEquals("XRC_BOOST_STATS=1\nXRC_BOOST=1\n", after("", "Max stats", "On"));
        assertEquals("XRC_BOOST_SPEED=2.5\nXRC_BOOST=1\n", after("", "Game speed", "2.5x"));
        assertEquals("XRC_BOOST_DROPS=rare\nXRC_BOOST=1\n", after("", "Item drops", "Always rare"));
    }

    @Test
    void boostersOffTurnsEachOneOff() throws IOException {
        // (the Runtime takes each booster's own line whatever XRC_BOOST says)
        String off = after("XRC_BOOST=1\nXRC_BOOST_SPEED=4\nXRC_BOOST_GIL=1\nXRC_FPS=30\n", "Boosters", "Off");
        assertEquals("XRC_BOOST=0\nXRC_BOOST_SPEED=1\nXRC_BOOST_GIL=0\nXRC_FPS=30\n", off);
    }

    @Test
    void aBoosterTurnedOffLeavesTheOthersOn() throws IOException {
        assertEquals("XRC_BOOST=1\nXRC_BOOST_GIL=0\n", after("XRC_BOOST=1\nXRC_BOOST_GIL=1\n", "Max gil", "Off"));
    }

    // ---- when the file may be written

    @Test
    void nothingIsWrittenWhileTheGameRuns() throws IOException {
        FakeConfig config = new FakeConfig("XRC_FPS=30\n");
        config.gameRuns = true;
        Option rate = option("Frame rate");
        assertFalse(table.choose(config, rate, rate.standard()));
        table.prepareForPlay(config);
        assertEquals(0, config.writes);
        assertEquals("30", table.read(config).get(rate).label());
    }

    @Test
    void aChangeTheGamesMenuMadeMeanwhileStays() throws IOException {
        FakeConfig config = new FakeConfig("XRC_FPS=30\n");
        table.read(config); // (the screen shows this)
        config.text = "XRC_FPS=60\nXRC_FOV=120\n";
        Option shadows = option("Shadows");
        table.choose(config, shadows, shadows.values().get(0));
        assertEquals("XRC_FPS=60\nXRC_FOV=120\nXRC_NO_SHADOWS=1\n", config.text);
    }

    @Test
    void aConfigThatCannotBeReadIsNeverOverwritten() {
        FakeConfig config = new FakeConfig("XRC_VK_DRIVER=system\n");
        OptionsTable.ConfigFile unreadable = new OptionsTable.ConfigFile() {
            @Override
            public String read() throws IOException {
                throw new IOException("no access");
            }

            @Override
            public void write(String text) {
                config.write(text);
            }

            @Override
            public boolean gameRuns() {
                return false;
            }
        };
        Option rate = option("Frame rate");
        assertThrows(IOException.class, () -> table.prepareForPlay(unreadable));
        assertThrows(IOException.class, () -> table.choose(unreadable, rate, rate.standard()));
        assertEquals(0, config.writes);
    }

    // ---- at Play

    @Test
    void withNoConfigYetPlayWritesTheDefaultsTheGameDoesNotHaveItself() throws IOException {
        assertEquals(AT_PLAY, atPlay(null));
    }

    @Test
    void playLeavesTheOtherLinesAsTheyAre() throws IOException {
        assertEquals("# mine\nXRC_MOVIES=bink\n" + AT_PLAY, atPlay("# mine\nXRC_MOVIES=bink\n"));
        assertEquals("XRC_MOVIES=bink\n" + AT_PLAY, atPlay("XRC_MOVIES=bink")); // (no line end at the end)
    }

    @Test
    void withSmallerCutscenesTheirPlayerComesFirst() throws IOException {
        FakeConfig config = new FakeConfig("# mine\nXRC_MOVIES=bink\n");
        OptionsTable.playCutscenes(config, true);
        assertEquals("# mine\nXRC_MOVIES=mp4\n", config.text);
        OptionsTable.playCutscenes(config, true);
        assertEquals(1, config.writes);
        OptionsTable.playCutscenes(config, false);
        assertEquals("# mine\nXRC_MOVIES=bink\n", config.text);
    }

    @Test
    void playKeepsWhatIsChosen() throws IOException {
        FakeConfig config = new FakeConfig("XRC_VK_DRIVER=system\r\nXRC_FXAA=\r\nXRC_GAME_ARGS=-MSAA=8\r\nXRC_VK_ANISO=0\r\nXRC_RESOLUTION=1280x720\r\nXRC_VK_PLIST_SEED=\r\n");
        table.prepareForPlay(config);
        assertEquals("XRC_VK_DRIVER=system\r\nXRC_FXAA=\r\nXRC_GAME_ARGS=-MSAA=8\r\nXRC_VK_ANISO=0\r\nXRC_RESOLUTION=1280x720\r\nXRC_VK_PLIST_SEED=\r\n", config.text);
        assertEquals(0, config.writes);
    }

    @Test
    void whatTheRuntimeDoesNotReadAsTheKeyIsNoChoice() throws IOException {
        String notTheKey = "#XRC_VK_DRIVER=system\nMY_XRC_VK_DRIVER=system\nXRC_VK_DRIVER\n";
        assertEquals(notTheKey + AT_PLAY, atPlay(notTheKey));
    }

    @Test
    void msaaGoesOnceTheGamesMenuPickedAnother() throws IOException {
        // (its menu changes XRC_FXAA alone, and the game would go on doing the MSAA of its arguments under that)
        assertEquals("XRC_VK_DRIVER=turnip\nXRC_VK_ANISO=16\nXRC_RESOLUTION=960x720\nXRC_GAME_ARGS=-MSAA=0\nXRC_FXAA=2\nXRC_VK_PLIST_SEED=starter-list.bin\n",
                atPlay("XRC_VK_DRIVER=turnip\nXRC_VK_ANISO=16\nXRC_RESOLUTION=960x720\nXRC_GAME_ARGS=-MSAA=4\nXRC_FXAA=2\n"));
        // (with no -MSAA there the game does 4x by itself)
        assertEquals("XRC_VK_DRIVER=turnip\nXRC_VK_ANISO=16\nXRC_RESOLUTION=960x720\nXRC_FXAA=1\nXRC_GAME_ARGS=-MSAA=0\nXRC_VK_PLIST_SEED=starter-list.bin\n",
                atPlay("XRC_VK_DRIVER=turnip\nXRC_VK_ANISO=16\nXRC_RESOLUTION=960x720\nXRC_FXAA=1\n"));
    }

    // ---- the Metrics display's Custom (ticket 49)

    /** The rows the page has in the group "Metrics on screen" with that file. */
    private List<String> metricsRows(String text) throws IOException {
        java.util.Map<Option, Option.Value> values = table.read(new FakeConfig(text));
        return table.options().stream().filter(o -> o.group() == Option.Group.METRICS && OptionsTable.offered(o, values))
                .map(Option::label).collect(Collectors.toList());
    }

    private void pick(FakeConfig config, String label, String value) throws IOException {
        config.text = after(config.text, label, value);
    }

    private static String items(FakeConfig config) {
        return new RuntimeConfig(config.text).get("WHITERECOMP_METRICS_ITEMS");
    }

    @Test
    void customAloneHasASwitchForEachItemAndThePillForThoseItHasAFormFor() throws IOException {
        for (String level : new String[] {"off", "minimal", "normal", "full"}) {
            assertEquals(List.of("Show", "Style", "Place", "Size"), metricsRows("WHITERECOMP_METRICS=" + level + "\n"), level);
        }
        assertEquals(List.of("Show", "Style", "FPS", "Graph", "1% low", "Frame time", "GPU", "CPU", "Temperature", "Power", "Battery", "Memory",
                "Driver", "Place", "Size"), metricsRows("WHITERECOMP_METRICS=custom\n"));
        assertEquals(List.of("Show", "Style", "FPS", "Graph", "1% low", "Temperature", "Power", "Battery", "Memory", "Place", "Size"),
                metricsRows("WHITERECOMP_METRICS=custom\nWHITERECOMP_METRICS_STYLE=pill\n"));
        // (every other option has its row, whatever the display shows)
        java.util.Map<Option, Option.Value> values = table.read(new FakeConfig(null));
        assertTrue(table.options().stream().filter(o -> o.group() != Option.Group.METRICS).allMatch(o -> OptionsTable.offered(o, values)));
    }

    @Test
    void customBeginsWithTheItemsOfTheLevelShownBefore() throws IOException {
        FakeConfig config = new FakeConfig("WHITERECOMP_METRICS=normal\n");
        pick(config, "Show", "Custom");
        assertEquals("fps,graph,low,frametime,temperature,power,battery", items(config));
        FakeConfig pill = new FakeConfig("WHITERECOMP_METRICS=normal\nWHITERECOMP_METRICS_STYLE=pill\n");
        pick(pill, "Show", "Custom");
        assertEquals("fps,temperature", items(pill));
    }

    @Test
    void fromOffCustomBeginsWithTheItemsOfTheLevelLastShown() throws IOException {
        FakeConfig config = new FakeConfig("WHITERECOMP_METRICS=full\n");
        pick(config, "Show", "Off");
        pick(config, "Show", "Custom");
        assertEquals("fps,graph,low,frametime,gpu,cpu,temperature,power,battery,memory,driver", items(config));
        // (the last one, not the first)
        FakeConfig later = new FakeConfig("WHITERECOMP_METRICS=full\n");
        for (String level : new String[] {"Off", "Normal", "Off", "Off"}) pick(later, "Show", level);
        pick(later, "Show", "Custom");
        assertEquals("fps,graph,low,frametime,temperature,power,battery", items(later));
    }

    @Test
    void customBeginsWithMinimalsWhenNothingWasEverShown() throws IOException {
        FakeConfig config = new FakeConfig("");
        pick(config, "Show", "Custom");
        assertEquals("fps,graph", items(config));
    }

    @Test
    void customsItemsStayWhileAnotherLevelIsPicked() throws IOException {
        FakeConfig config = new FakeConfig("WHITERECOMP_METRICS=minimal\n");
        pick(config, "Show", "Custom");
        pick(config, "Graph", "Off");
        pick(config, "Driver", "On");
        for (String level : new String[] {"Off", "Full", "Custom"}) pick(config, "Show", level);
        assertEquals("fps,driver", items(config));
        // (all of them off is the Player's choice too, and stays)
        pick(config, "FPS", "Off");
        pick(config, "Driver", "Off");
        assertEquals("none", items(config));
        pick(config, "Show", "Full");
        pick(config, "Show", "Custom");
        assertEquals("Off", table.read(config).get(option("FPS")).label());
    }

    @Test
    void theChoiceByThePagesValuesIsTheFilesOwn() throws IOException {
        for (String text : new String[] {"", "WHITERECOMP_METRICS=custom\nWHITERECOMP_METRICS_STYLE=pill\nWHITERECOMP_METRICS_PLACE=bottom-left\n"
                + "WHITERECOMP_METRICS_SIZE=75\nWHITERECOMP_METRICS_ITEMS=fps,low\n", "WHITERECOMP_METRICS=normal\nWHITERECOMP_METRICS_PLACE=top-middle\n"}) {
            FakeConfig config = new FakeConfig(text);
            assertEquals(MetricsDisplay.choice(config), MetricsDisplay.choice(table.read(config)), text);
        }
    }
}
