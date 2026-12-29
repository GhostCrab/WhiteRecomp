// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.Option.Group;
import io.whiterecomp.android.core.Option.Line;
import io.whiterecomp.android.core.Option.Takes;
import io.whiterecomp.android.core.Option.Value;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * The options: every row of the Launcher's options screen and of the Dock's over the running game, kept in the Runtime's
 * {@code ff13.cfg}. The game reads that file as it starts, so the file is the only place an option is kept:
 * the screen reads it each time it opens, and a change reads it again and touches that option's lines alone (and what goes along: the other boosters', which go together, and with
 * another level of the Metrics display, Custom's items or the level last shown).
 * Each option also knows which of its values a running game takes at once; PlayingOptions.java does what comes of it.
 *
 * <p>Two of Upstream's sources give the keys and values: cfg_game_lines (launcher_src/build_game.odin) and the menu's rows
 * for Android (the Runtime's xrc_menu.c). docs/upstream-touchpoints.md has what to compare on an upgrade, and scripts/check.sh fails on a key of
 * cfg_game_lines that neither this file nor OptionLines.java or RuntimeConfig.java names. From neither, but the Runtime's vk_d3d9.c alone, are the
 * wait for a shader that isn't ready, and the starter list, which is no option and is written at Play. The group "Metrics on
 * screen" is the App's own, in lines of the fork's that the Runtime passes over (WHITERECOMP_METRICS and those beside it). Left
 * out:
 *
 * <ul>
 *   <li>TAA, FSR, DLSS: Upstream never writes them for Android ("TAA / FSR never on Android"), and its menu there stops
 *       at FXAA. Internal Resolution goes with them: only FSR and DLSS draw smaller and scale up
 *       (XRC_TAA, XRC_FSR, XRC_FSR_DLL, XRC_FSR4_DLL, XRC_DLSS, XRC_DLSS_PRESET, XRC_INTERNAL_RES)
 *   <li>HDR, its peak and paper white: not in the menu on Android, whose screens the Runtime drives in SDR
 *       (XRC_HDR, XRC_HDR_PEAK, XRC_HDR_PAPER)
 *   <li>VSync (XRC_VSYNC, since v0.0.44): not offered yet, the owner's to decide with the release's other new options
 *       (.scratch/upstream-sync/issues/93-new-options-of-v0.0.44.md). Without a line it is on, as before
 *   <li>Fullscreen, Display, Window Size, Keep Mouse in Window: there is no window and no mouse
 *       (XRC_FULLSCREEN, XRC_DISPLAY, XRC_WINDOW_SIZE, XRC_MOUSE_CONFINE)
 *   <li>GPU (XRC_VK_GPU): a handheld has one; what it can choose is the driver, which is here
 *   <li>Return to Orphan's Cradle: no option but something to do, in PlayingOptions.java
 *   <li>13-2 Paradigms (XRC_PARADIGM_TUNE): not in Upstream's releases (XRC_TITLE_PREVIEW)
 *   <li>Pipeline threads (XRC_VK_PIPE_THREADS): Android's Runtime has its own number. Profiler (XRC_PROF): not in an
 *       Android Build. Memory (XRC_GUEST_2GB): only takes the game back from 4 GB to the
 *       2 GB its original program had. The Steam and account options (XRC_NO_STEAM, XRC_SAVE_PER_ACCOUNT): there is no Steam on the device
 *   <li>Hard Mode (XRC_HARD): no option but a Mod, on the page "Mods" (HardMode.java)
 *   <li>HD textures and mods (XRC_HD_DIR, XRC_MOD_DIR), button icons (XRC_BUTTON_ICONS, XRC_BUTTON_ICONS_AUTO): Mods too, whose lines the core's Mods
 *       writes (docs/upstream-mods.md). Force Console Buttons (XRC_FORCE_BUTTONS) is a choice of Better Button Icons there
 *       (ButtonIcons.java): without those icons it would only bring back the game's own pictures, or a keyboard's
 *   <li>Save Folders (XRC_SAVE_DIRS): more places on a PC to look for saves in
 *   <li>The Input Map with the boosters' hotkeys: a page of its own, which has a line of its own in the file (ButtonMap.java:
 *       instead of XRC_PAD_MAP, XRC_BOOST_HOTKEYS and XRC_SPEED_MODE). A keyboard's keys (XRC_KEY_MAP), and which two
 *       buttons open the game's menu (XRC_MENU_COMBO), stay as they are
 *   <li>Cutscene Files ({@code XRC_MOVIES}): the download's to write, not the Player's (ticket 17)
 * </ul>
 */
public final class OptionsTable {
    /** The Runtime's {@code ff13.cfg}, as this class needs it; the shell adapts the file in the App's folder. */
    public interface ConfigFile {
        /** The whole file; empty when there is none yet. */
        String read() throws IOException;

        /** Replaces the whole file. */
        void write(String text) throws IOException;

        /**
         * Whether a game runs that somebody else changes the options of: the file is the Dock's to write then, or the
         * menu's of a game Built without it. False in the running game's own process, for the Dock.
         */
        boolean gameRuns();
    }

    static final String BOOST = "XRC_BOOST";
    static final String LANGUAGE_KEY = "XRC_LANGUAGE";

    private static final List<Value> VOICE_LANGUAGES = Arrays.asList(new Value("english", "English"), new Value("japanese", "Japanese"));
    /** The voices' language. Each has cutscenes of its own, of which CutscenesPage says whether they are there. */
    private static final Option VOICES = new Option(Group.LANGUAGE, false, "Voices", "The spoken language.", VOICE_LANGUAGES, Collections.emptyList(),
            VOICE_LANGUAGES.get(0), false, OptionLines.voices(VOICE_LANGUAGES), Takes.AT_THE_NEXT_START, null);

    /** Whether the cutscenes go by that option. */
    public static boolean voices(Option option) {
        return option.equals(VOICES);
    }

    /** The game's text language. While a translation pack is on, it is the pack's ({@link Translations}). */
    static final Option TEXT_LANGUAGE = keyed(Group.LANGUAGE, false, "Text", "Menus and subtitles.", LANGUAGE_KEY, text -> text, "english",
            Arrays.asList(new Value("english", "English"), new Value("japanese", "Japanese"), new Value("french", "French"), new Value("german", "German"),
                    new Value("italian", "Italian"), new Value("spanish", "Spanish"), new Value("tchinese", "Traditional Chinese")), Takes.AT_THE_NEXT_START, false);

    /** What the page says of the text option while a translation pack has it. */
    public static final String SET_BY_TRANSLATION = "Set by the translation pack that is on. Switch that off under Mods to choose.";

    /** Whether the text option is a translation pack's now, so that it can't be changed. */
    public static boolean textSetByTranslation(ConfigFile file) throws IOException {
        return new RuntimeConfig(file.read()).has(Translations.BEFORE);
    }

    /** Why that option can't be changed now; null when it can. */
    public static String locked(Option option, ConfigFile file) throws IOException {
        return option.equals(TEXT_LANGUAGE) && textSetByTranslation(file) ? SET_BY_TRANSLATION : null;
    }

    /**
     * What the Metrics display shows (MetricsDisplay.java). A line of the fork's own, which the Runtime passes over, as the
     * buttons' is (ButtonMap): the App alone reads it.
     */
    static final Option METRICS_SHOW = keyed(Group.METRICS, false, "Show", "The frame rate and the device's numbers over the game.", "WHITERECOMP_METRICS",
            text -> text, MetricsDisplay.Level.OFF.id,
            Arrays.stream(MetricsDisplay.Level.values()).map(level -> new Value(level.id, level.label)).collect(Collectors.toList()));
    /** How it looks, kept like {@link #METRICS_SHOW}. */
    static final Option METRICS_STYLE = keyed(Group.METRICS, false, "Style", "A table of rows, or one short line.", "WHITERECOMP_METRICS_STYLE",
            text -> text, MetricsDisplay.Style.TABLE.id,
            Arrays.stream(MetricsDisplay.Style.values()).map(style -> new Value(style.id, style.label)).collect(Collectors.toList()));
    /** Where it stands, and how large, kept like {@link #METRICS_SHOW}. */
    static final Option METRICS_PLACE = keyed(Group.METRICS, false, "Place", "The corner or edge it stands at.", "WHITERECOMP_METRICS_PLACE",
            text -> text, MetricsDisplay.Place.TOP_RIGHT.id,
            Arrays.stream(MetricsDisplay.Place.values()).map(place -> new Value(place.id, place.label)).collect(Collectors.toList()));
    static final Option METRICS_SIZE = keyed(Group.METRICS, false, "Size", "Smaller or larger.", "WHITERECOMP_METRICS_SIZE",
            text -> text, "100", Arrays.asList(new Value("75", "75%"), new Value("100", "100%"), new Value("125", "125%"),
                    new Value("150", "150%"), new Value("200", "200%")));
    /**
     * Custom's items, in one line of their own: their names with commas between them, or {@code none}. Without the line, or with no
     * name this App knows, they are Minimal's.
     */
    private static final String METRICS_ITEMS = "WHITERECOMP_METRICS_ITEMS";
    private static final String NO_ITEMS = "none";
    /**
     * The level that was on the screen when the display was last switched off, kept in a line of its own for Custom to begin
     * with; while a level is on, its line above says it.
     */
    private static final String METRICS_LAST = "WHITERECOMP_METRICS_LAST";

    /**
     * Whether the Companion is shown on a second screen while the game runs (Companion.java). A line of the fork's own, which
     * the Runtime passes over. It is in the table of a device with a second screen alone.
     */
    static final Option SECOND_SCREEN = keyed(Group.SCREEN, false, "Second screen", "Your party, paradigms, turbo and more on the other screen while you play.",
            "WHITERECOMP_SECOND_SCREEN", OptionLines::flagUnlessZero, "1", Arrays.asList(new Value("0", "Off"), new Value("1", "On")));

    /** The Runtime's second, read-only list of shader combinations (ShaderList.java). */
    private static final String STARTER_LIST = "XRC_VK_PLIST_SEED";

    private static final List<Value> OFF_ON = Arrays.asList(new Value("0", "Off"), new Value("1", "On"));
    private static final List<Value> OFF_IS_ONE = Arrays.asList(new Value("1", "Off"), new Value("0", "On"));

    /** Custom's switches, one for each item. */
    private static final Map<Option, MetricsDisplay.Item> ITEM_SWITCHES = itemSwitches();

    /** Mesa's Turnip unless the file names another (ADR 0004); {@code system} is the way back to the phone's own. */
    private static final Option DRIVER = keyed(Group.GRAPHICS, true, "Graphics driver", "Turnip is the open one for Adreno GPUs.",
            "XRC_VK_DRIVER", text -> text.equals("turnip") ? "turnip" : "system", "turnip",
            Arrays.asList(new Value("turnip", "Turnip"), new Value("system", "The device's own")), Takes.AT_THE_NEXT_START, false);

    private static final Option ANTI_ALIASING = antiAliasing();
    private static final Option INTERLACE = off(Group.GRAPHICS, "Interlaced 3D", "Faster, a little softer. Not with MSAA.", "XRC_INTERLACE");
    private static final Option SHADER_WAIT = shaderWait();

    private static final Option ANISOTROPIC = keyed(Group.GRAPHICS, true, "Anisotropic filtering", "Sharper ground and walls at a distance.",
            "XRC_VK_ANISO", text -> OptionLines.number(text) >= 2 ? "16" : "0", "16", Arrays.asList(new Value("0", "Off"), new Value("16", "16x")));

    static final Option GAME_SPEED = keyed(Group.BOOSTERS, false, "Game speed", "Everything but the movies runs faster. With a button for it (Buttons, below), only once you press that.", "XRC_BOOST_SPEED",
            OptionLines::speed, "1", speeds());

    /** Whether another value of it can need other shaders, or another pack of them. */
    public static boolean preparesShaders(Option option) {
        return option.equals(DRIVER) || option.equals(ANTI_ALIASING) || option.equals(INTERLACE);
    }

    /** Whether the page has that option's row while the options have those values. */
    public static boolean offered(Option option, Map<Option, Value> values) {
        MetricsDisplay.Item item = ITEM_SWITCHES.get(option);
        return item == null || MetricsDisplay.Level.CUSTOM.id.equals(values.get(METRICS_SHOW).id())
                && MetricsDisplay.Style.of(values.get(METRICS_STYLE).id()).items().contains(item);
    }

    /** Custom's items in that file. */
    static Set<MetricsDisplay.Item> ownItems(RuntimeConfig config) {
        String line = config.get(METRICS_ITEMS);
        if (line == null) return MetricsDisplay.OWN_BY_DEFAULT;
        Set<MetricsDisplay.Item> items = EnumSet.noneOf(MetricsDisplay.Item.class);
        for (String name : line.split(",")) {
            for (MetricsDisplay.Item item : MetricsDisplay.Item.values()) {
                if (item.id.equals(name.trim())) items.add(item);
            }
        }
        return items.isEmpty() && !line.trim().equals(NO_ITEMS) ? MetricsDisplay.OWN_BY_DEFAULT : items;
    }

    /** Those whose switch is on. */
    static Set<MetricsDisplay.Item> ownItems(Map<Option, Value> values) {
        Set<MetricsDisplay.Item> items = EnumSet.noneOf(MetricsDisplay.Item.class);
        ITEM_SWITCHES.forEach((option, item) -> {
            if (values.get(option).equals(OFF_ON.get(1))) items.add(item);
        });
        return items;
    }

    private static void writeOwnItems(RuntimeConfig config, Collection<MetricsDisplay.Item> items) {
        String line = items.stream().sorted().map(item -> item.id).collect(Collectors.joining(","));
        config.set(METRICS_ITEMS, line.isEmpty() ? NO_ITEMS : line);
    }

    /**
     * Custom, picked for the first time, begins with the items of the level shown before, in the style picked, also with the
     * display switched off in between; Minimal's when nothing was ever shown. From then on its items are the Player's own and
     * stay, whatever level is picked meanwhile.
     */
    private static void beginCustom(RuntimeConfig config) {
        if (config.has(METRICS_ITEMS)) return;
        MetricsDisplay.Choice before = MetricsDisplay.choice(config);
        MetricsDisplay.Level level = before.level() == MetricsDisplay.Level.OFF ? MetricsDisplay.Level.of(config.get(METRICS_LAST)) : before.level();
        if (level == MetricsDisplay.Level.OFF || level == MetricsDisplay.Level.CUSTOM) level = MetricsDisplay.Level.MINIMAL;
        writeOwnItems(config, new MetricsDisplay.Choice(before.style(), level).items());
    }

    /** What goes with another level. Before it is written: this goes by the one the file still has. */
    private static void leaveLevel(RuntimeConfig config, String next) {
        if (next.equals(MetricsDisplay.Level.CUSTOM.id)) beginCustom(config);
        MetricsDisplay.Level now = MetricsDisplay.choice(config).level();
        if (next.equals(MetricsDisplay.Level.OFF.id) && now != MetricsDisplay.Level.OFF) config.set(METRICS_LAST, now.id);
    }

    private static Map<Option, MetricsDisplay.Item> itemSwitches() {
        Map<Option, MetricsDisplay.Item> switches = new LinkedHashMap<>();
        for (MetricsDisplay.Item item : MetricsDisplay.Item.values()) {
            Option.Line line = new Option.Line() {
                @Override
                public Value read(RuntimeConfig config) {
                    return config.has(METRICS_ITEMS) ? OFF_ON.get(ownItems(config).contains(item) ? 1 : 0) : null;
                }

                @Override
                public void write(RuntimeConfig config, String id) {
                    Set<MetricsDisplay.Item> items = EnumSet.noneOf(MetricsDisplay.Item.class);
                    items.addAll(ownItems(config));
                    if (id.equals("1")) items.add(item);
                    else items.remove(item);
                    writeOwnItems(config, items);
                }
            };
            Value standard = OFF_ON.get(MetricsDisplay.OWN_BY_DEFAULT.contains(item) ? 1 : 0);
            switches.put(new Option(Group.METRICS, false, item.label, item.note, OFF_ON, Collections.emptyList(), standard, false, line,
                    Takes.AT_ONCE, null), item);
        }
        return Collections.unmodifiableMap(switches);
    }

    private final Option resolution;
    private final Option boosters;
    private final List<Option> rows; // (all of them)
    private final List<Option> options; // (those the file keeps)

    /** For a device with one screen. */
    public OptionsTable(int width, int height) {
        this(width, height, false);
    }

    /**
     * @param width the screen's size in pixels, either way up: its own size is the default resolution
     * @param secondScreen whether the device has a second screen of its own, which the option "Second screen" is about
     */
    public OptionsTable(int width, int height, boolean secondScreen) {
        List<Option> all = new ArrayList<>();
        resolution = resolution(Math.max(width, height), Math.min(width, height));
        boosters = keyed(Group.BOOSTERS, false, "Boosters", "The ones below. Off turns each of them off.", BOOST, OptionLines::boosterFlag, "0", OFF_ON);
        Collections.addAll(all,
                playing("Free camera", "Left stick moves it, right stick turns it, L2 and R2 go down and up, Y brings it back. The party stands still.", "XRC_FREE_CAMERA"),
                playing("Cinematography", "Holds the world still. D-pad right goes on by a frame, up held slowly, down held at full speed.", "XRC_CINEMA"));
        all.add(resolution);
        Collections.addAll(all, frameRate(), shadows(), ANTI_ALIASING, DRIVER,
                keyed(Group.GRAPHICS, true, "Effects resolution", "Fire, sparks and magic. Lower is faster in battle.", "XRC_VK_HALF_FX",
                        OptionLines::numeral, "0", Arrays.asList(new Value("0", "Full"), new Value("1", "Half"), new Value("2", "Quarter"))),
                INTERLACE,
                ANISOTROPIC,
                SHADER_WAIT,
                percent(Group.GRAPHICS, "Field of view", "Higher shows more, lower zooms in.", "XRC_FOV", 80, 150),
                percent(Group.GRAPHICS, "Brightness", "The game's picture, not the cutscenes'.", "XRC_GAME_BRIGHTNESS", 50, 150),
                percent(Group.GRAPHICS, "Contrast", "The game's picture, not the cutscenes'.", "XRC_GAME_CONTRAST", 50, 150),
                percent(Group.GRAPHICS, "Saturation", "Above 100% for richer colors.", "XRC_GAME_SATURATION", 0, 200));

        Collections.addAll(all,
                boosters,
                GAME_SPEED,
                booster("Max stats", "The party's HP, Strength and Magic in battle.", "XRC_BOOST_STATS"),
                booster("One-hit kills", "Any hit takes all of an enemy's HP.", "XRC_BOOST_ONE_HIT"),
                booster("Max gil", "A save made while it is on keeps them.", "XRC_BOOST_GIL"),
                booster("Max CP", "For everyone. A save made with it on keeps them.", "XRC_BOOST_CP"),
                keyed(Group.BOOSTERS, false, "CP multiplier", "What each battle gives.", "XRC_BOOST_CPX", OptionLines::numeral, "1",
                        Arrays.asList(new Value("1", "1x"), new Value("2", "2x"), new Value("4", "4x"), new Value("8", "8x")), Takes.AT_ONCE, true),
                keyed(Group.BOOSTERS, false, "Item drops", "What defeated enemies leave behind.", "XRC_BOOST_DROPS", text -> text, "default",
                        Arrays.asList(new Value("default", "Normal"), new Value("common", "Always common"), new Value("rare", "Always rare")), Takes.AT_ONCE, true));

        all.add(VOICES);
        // (no Korean: this edition's Korean text is placeholders, features.odin)
        all.add(TEXT_LANGUAGE);

        all.add(METRICS_SHOW);
        all.add(METRICS_STYLE);
        all.addAll(ITEM_SWITCHES.keySet());
        all.add(METRICS_PLACE);
        all.add(METRICS_SIZE);

        if (secondScreen) all.add(SECOND_SCREEN);

        Collections.addAll(all,
                percent(Group.SCREEN, "HUD size", "The battle display, menus and button prompts.", "XRC_GUI_SCALE", 50, 200),
                off(Group.SCREEN, "Stretch to fill", "No black bars, but the picture is distorted.", "XRC_STRETCH"),
                keyed(Group.SCREEN, true, "Minimap shape", "The oval is the game's own.", "XRC_MINIMAP_CIRCLE", OptionLines::flag, "0",
                        Arrays.asList(new Value("0", "Oval"), new Value("1", "Circle"))),
                keyed(Group.SCREEN, true, "HUD layout", "For very wide screens.", "XRC_UW_HUD", OptionLines::flag, "0",
                        Arrays.asList(new Value("0", "Middle"), new Value("1", "Edges"))),

                keyed(Group.SOUND, true, "Sound", "Music, sound effects and voices.", "XRC_NO_AUDIO", OptionLines::flag, "0", OFF_IS_ONE),
                percent(Group.SOUND, "Music volume", "100% is the game's own.", "XRC_VOL_MUSIC", 0, 200),
                percent(Group.SOUND, "Effects volume", "100% is the game's own.", "XRC_VOL_SFX", 0, 200),
                percent(Group.SOUND, "Voice volume", "100% is the game's own.", "XRC_VOL_VOICE", 0, 200),

                // (2: game-hooks/touch_controls.c keeps them, where the Runtime alone would hide them for a controller)
                keyed(Group.CONTROLS, true, "On-screen buttons", "Auto hides them while you use a controller.", "XRC_TOUCH",
                        text -> OptionLines.number(text) == 0 ? "0" : OptionLines.number(text) == 2 ? "2" : "1", "1",
                        Arrays.asList(new Value("1", "Auto"), new Value("2", "Always on"), new Value("0", "Off"))),
                on(Group.CONTROLS, "Vibration", "When hits land in battle.", "XRC_VIBRATION"),
                off(Group.CONTROLS, "Better camera", "Keeps the leader in the middle of the screen.", "XRC_BETTER_CAMERA"),
                on(Group.CONTROLS, "Camera damping", "Eases the camera into place.", "XRC_CAMERA_DAMPING"),
                percent(Group.CONTROLS, "Touch camera speed", "For the right side of the touch screen.", "XRC_MOUSE_SENS", 20, 400, 10),
                keyed(Group.CONTROLS, true, "Controller search", "Looks for controllers switched on later.", "XRC_PAD_ONCE",
                        OptionLines::flag, "0", Arrays.asList(new Value("0", "Always"), new Value("1", "Only at the start"))),

                off(Group.GAMEPLAY, "Quick paradigm shift", "Skips the long scene of the first shift.", "XRC_QUICK_SHIFT"),
                off(Group.GAMEPLAY, "Accessorize", "Up to 7 accessories, on a second page.", "XRC_ACCESSORIZE"),
                off(Group.GAMEPLAY, "Airship", "Experimental, may crash. After the ending, portals lead to every area.", "XRC_AIRSHIP"),
                keyed(Group.GAMEPLAY, true, "Hardcore mode", "No retry: straight back to the title after...", "XRC_HARDCORE",
                        OptionLines::numeral, "0", Arrays.asList(new Value("0", "Off"), new Value("1", "A lost battle"), new Value("2", "One of the party falls"))),

                on(Group.CUTSCENES, "Cutscene blur", "Blurred backgrounds, as the game has them.", "XRC_CUTSCENE_BLUR"),
                keyed(Group.CUTSCENES, true, "Cutscene colors", "Original is the PC version's harsher look.", "XRC_MOVIE_COLORS",
                        text -> text.equals("0") ? "original" : text, "corrected", Arrays.asList(new Value("corrected", "Corrected"), new Value("original", "Original"))),
                percent(Group.CUTSCENES, "Cutscene brightness", "The movies' picture.", "XRC_MOVIE_BRIGHTNESS", 50, 150),
                percent(Group.CUTSCENES, "Cutscene contrast", "The movies' picture.", "XRC_MOVIE_CONTRAST", 50, 150),
                percent(Group.CUTSCENES, "Cutscene saturation", "The movies' picture.", "XRC_MOVIE_SATURATION", 50, 150));
        rows = Collections.unmodifiableList(all);
        options = Collections.unmodifiableList(all.stream().filter(o -> o.group() != Group.PLAYING).collect(Collectors.toList()));
    }

    // ---- for ButtonMap, whose switches need the boosters

    /** Whether the option "Airship" is on, which the Seventh Ark's fixes come with (mods/SeventhArk.java). */
    public static boolean airshipOn(ConfigFile file) throws IOException {
        String line = new RuntimeConfig(file.read()).get("XRC_AIRSHIP");
        return line != null && OptionLines.number(line) > 0;
    }

    /** Whether the file has the option "Second screen" on, as it is by default. */
    public static boolean secondScreenOn(ConfigFile file) throws IOException {
        return SECOND_SCREEN.in(new RuntimeConfig(file.read())).id().equals("1");
    }

    /** The page the Player pinned on the Companion (Companion.java), a line of the fork's own that no options page shows. */
    private static final String PIN = "WHITERECOMP_COMPANION_PIN";

    /** That page's name; empty when none is pinned. */
    public static String companionPin(ConfigFile file) throws IOException {
        String page = new RuntimeConfig(file.read()).get(PIN);
        return page == null ? "" : page;
    }

    public static void keepCompanionPin(ConfigFile file, String page) throws IOException {
        RuntimeConfig config = new RuntimeConfig(file.read());
        config.set(PIN, page);
        file.write(config.text());
    }

    static boolean boostersOn(RuntimeConfig config) {
        String text = config.get(BOOST);
        return text != null && !text.isEmpty() && OptionLines.boosterFlag(text).equals("1");
    }

    static void turnBoostersOn(RuntimeConfig config) {
        config.set(BOOST, "1");
    }

    /** The game speed picked, as the options show it. */
    static String gameSpeed(RuntimeConfig config) {
        return GAME_SPEED.in(config).label();
    }

    // ---- the file

    /** "Something that isn't ready", which the Shaders page shows too. */
    public Option shaderWaitOption() {
        return SHADER_WAIT;
    }

    /** Every option the file keeps, in the screen's order. */
    public List<Option> options() {
        return options;
    }

    /** Those, after the ones that are only for while the game runs. */
    List<Option> whilePlaying() {
        return rows;
    }

    /** Each option's value in the file, as the game's own menu would show it. */
    public Map<Option, Value> read(ConfigFile file) throws IOException {
        RuntimeConfig config = new RuntimeConfig(file.read());
        Map<Option, Value> values = new LinkedHashMap<>();
        for (Option option : options) {
            values.put(option, option.in(config));
        }
        return values;
    }

    /**
     * Writes the Player's choice. Boosters go together: the Runtime takes each one's own line whatever {@code XRC_BOOST}
     * says, so turning Boosters off turns each of them off, and turning one on turns Boosters on.
     *
     * @return false when a game runs whose options are changed elsewhere (ConfigFile.gameRuns): then nothing was written
     */
    public boolean choose(ConfigFile file, Option option, Value value) throws IOException {
        if (file.gameRuns()) {
            return false;
        }
        RuntimeConfig config = new RuntimeConfig(file.read());
        String before = config.text();
        change(config, option, value);
        writeIfChanged(file, before, config);
        return true;
    }

    /** The choice in {@code config}, with what goes along with it. */
    void change(RuntimeConfig config, Option option, Value value) {
        if (option.equals(TEXT_LANGUAGE) && config.has(Translations.BEFORE)) return; // (a translation pack's now)
        if (option.equals(METRICS_SHOW)) leaveLevel(config, value.id());
        option.line().write(config, value.id());
        if (option.group() != Group.BOOSTERS) return;
        boolean isSwitch = option.equals(boosters);
        if (!isSwitch && !value.equals(option.standard())) {
            config.set(BOOST, "1");
        }
        if (isSwitch && value.equals(option.standard())) {
            for (Option booster : options) {
                if (booster.group() == Group.BOOSTERS && !booster.in(config).equals(booster.standard())) {
                    booster.line().write(config, booster.standard().id());
                }
            }
        }
    }

    /**
     * The settings that say which combinations the next game needs: the driver ("turnip" or "system"), the anti-aliasing and whether the 3D is
     * interlaced, as Play will set them.
     */
    public record ShaderSettings(String driver, String antiAliasing, boolean interlaced) {}

    public ShaderSettings shaderSettings(ConfigFile file) throws IOException {
        RuntimeConfig config = new RuntimeConfig(file.read());
        return new ShaderSettings(DRIVER.in(config).id(), ANTI_ALIASING.in(config).id(), INTERLACE.in(config).id().equals("1"));
    }

    /**
     * Called when the Player presses Play, before the game starts (app/.../LauncherActivity.java): writes the defaults
     * that aren't the game's own while the file doesn't name them, the starter list's name among them, and makes the two halves of anti-aliasing agree, which
     * the game's menu leaves apart. Every other option's default is what the game does by itself.
     */
    public void prepareForPlay(ConfigFile file) throws IOException {
        if (file.gameRuns()) {
            return;
        }
        RuntimeConfig config = new RuntimeConfig(file.read());
        String before = config.text();
        writeIfMissing(config, DRIVER);
        writeIfMissing(config, resolution);
        ANTI_ALIASING.line().write(config, ANTI_ALIASING.in(config).id());
        writeIfMissing(config, ANISOTROPIC);
        // (by its name alone: the game runs in the folder it is in. An empty value leaves it out, for a check)
        if (!config.has(STARTER_LIST)) config.set(STARTER_LIST, ShaderList.STARTER);
        writeIfChanged(file, before, config);
    }

    /**
     * Cutscenes are on the device: with originals alone the game plays them itself (docs/upstream-touchpoints.md, "Cutscene playback"), and
     * with smaller ones it takes those first, and an original where there is none ("Cutscenes from MP4s"). Without this line the Runtime goes
     * by what else is in their folder.
     */
    public static void playCutscenes(ConfigFile file, boolean smaller) throws IOException {
        RuntimeConfig config = new RuntimeConfig(file.read());
        String before = config.text();
        config.set("XRC_MOVIES", smaller ? "mp4" : "bink");
        writeIfChanged(file, before, config);
    }

    private static void writeIfMissing(RuntimeConfig config, Option option) {
        if (option.line().read(config) == null) option.line().write(config, option.standard().id());
    }

    private static void writeIfChanged(ConfigFile file, String before, RuntimeConfig config) throws IOException {
        if (!config.text().equals(before)) file.write(config.text());
    }

    // ---- the rows

    private static Option keyed(Group group, boolean advanced, String label, String note, String key, UnaryOperator<String> meaning,
            String standard, List<Value> values) {
        return keyed(group, advanced, label, note, key, meaning, standard, values, Takes.AT_ONCE, false);
    }

    /** @param gameKnows the running game may have another value than the file (Option.runningKey) */
    private static Option keyed(Group group, boolean advanced, String label, String note, String key, UnaryOperator<String> meaning,
            String standard, List<Value> values, Takes takes, boolean gameKnows) {
        Line line = OptionLines.key(key, values, meaning);
        return new Option(group, advanced, label, note, values, Collections.emptyList(), OptionLines.listed(values, standard), false, line, takes, gameKnows ? key : null);
    }

    private static Option off(Group group, String label, String note, String key) {
        return keyed(group, true, label, note, key, OptionLines::flag, "0", OFF_ON);
    }

    private static Option on(Group group, String label, String note, String key) {
        return keyed(group, true, label, note, key, OptionLines::flagUnlessZero, "1", OFF_ON);
    }

    private static Option booster(String label, String note, String key) {
        return keyed(Group.BOOSTERS, false, label, note, key, OptionLines::boosterFlag, "0", OFF_ON, Takes.AT_ONCE, true);
    }

    private static Option playing(String label, String note, String key) {
        return keyed(Group.PLAYING, false, label, note, key, OptionLines::flag, "0", OFF_ON, Takes.AT_ONCE, true);
    }

    private static Option percent(Group group, String label, String note, String key, int low, int high) {
        return percent(group, label, note, key, low, high, 5);
    }

    private static Option percent(Group group, String label, String note, String key, int low, int high, int step) {
        List<Value> values = new ArrayList<>();
        for (int n = low; n <= high; n += step) {
            values.add(OptionLines.percent(n));
        }
        return new Option(group, true, label, note, Collections.unmodifiableList(values), Collections.emptyList(), OptionLines.percent(100), false,
                OptionLines.percent(key, low, high), Takes.AT_ONCE, null);
    }

    private static List<Value> speeds() {
        List<Value> values = new ArrayList<>();
        for (int quarters = 4; quarters <= 32; quarters++) {
            String speed = OptionLines.speed(quarters);
            values.add(new Value(speed, speed + "x"));
        }
        return Collections.unmodifiableList(values);
    }

    /**
     * The default is the screen's own size, which the game (1280 x 720 by itself) is told at Play, and the list has sizes of
     * the screen's shape alone. The other shapes leave black bars, and are shown when asked for (the owner's choices,
     * ticket 12). The sizes are the common ones of Upstream's 87 (RESOLUTIONS in launcher_src/options.odin); a screen of none of their
     * shapes gets fractions of its own size.
     */
    private static Option resolution(int screenWidth, int screenHeight) {
        Value own = OptionLines.size(even(screenWidth), even(screenHeight));
        List<int[]> fitting = new ArrayList<>();
        List<int[]> other = new ArrayList<>();
        for (int[] size : UPSTREAM_SIZES) {
            (sameShape(size, screenWidth, screenHeight) ? fitting : other).add(size);
        }
        if (fitting.isEmpty()) {
            for (double scale : new double[] {0.5, 0.75, 1.25, 1.5}) {
                fitting.add(new int[] {even(screenWidth * scale), even(screenHeight * scale)});
            }
        }
        fitting.add(new int[] {even(screenWidth), even(screenHeight)});
        List<Value> values = sorted(fitting);
        List<Value> others = sorted(other);
        List<Value> all = new ArrayList<>(values);
        all.addAll(others);
        return new Option(Group.GRAPHICS, false, "Resolution", "Higher is sharper, and slower.", values, others, OptionLines.listed(values, own.id()), false,
                OptionLines.resolution(all), Takes.AT_THE_NEXT_START, null);
    }

    private static final int[][] UPSTREAM_SIZES = {
        {640, 360}, {854, 480}, {960, 540}, {1280, 720}, {1600, 900}, {1920, 1080}, {2560, 1440}, // (16:9)
        {960, 600}, {1280, 800}, {1920, 1200}, // (16:10)
        {640, 480}, {800, 600}, {960, 720}, {1024, 768}, {1280, 960}, {1440, 1080}, {1600, 1200}, {1920, 1440}, {2048, 1536}, // (4:3)
        {1560, 720}, {2340, 1080}, {2400, 1080}, // (phones: 19.5:9 and 20:9)
    };

    /** Within 1%: 854 x 480 counts as 16:9. */
    private static boolean sameShape(int[] size, int width, int height) {
        return Math.abs((double) size[0] * height / (size[1] * (double) width) - 1) < 0.01;
    }

    private static List<Value> sorted(List<int[]> sizes) {
        return sizes.stream().sorted(Comparator.<int[]>comparingInt(s -> s[1]).thenComparingInt(s -> s[0]))
                .map(s -> OptionLines.size(s[0], s[1])).distinct().collect(Collectors.toList());
    }

    private static int even(double pixels) {
        return (int) Math.round(pixels / 2) * 2;
    }

    private static Option frameRate() {
        List<Value> values = Arrays.asList(new Value("30", "30"), new Value("60", "60"), new Value("90", "90"), new Value("120", "120"), new Value("144", "144"),
                new Value("165", "165"), new Value("240", "240"), new Value("vsync", "The screen's rate (VSync)"));
        return keyed(Group.GRAPHICS, false, "Frame rate", "Above 60 needs a screen that fast.", "XRC_FPS",
                text -> text.equals("max") ? "vsync" : OptionLines.numeral(text), "60", values);
    }

    /** The Runtime reads it once in a game, so a change waits for the next. */
    private static Option shaderWait() {
        List<Value> values = Arrays.asList(new Value("0", "Appears when it is"), new Value("100", "The game waits"));
        return new Option(Group.GRAPHICS, true, "Something that isn't ready", "New things pop in, or the picture waits for them.", values,
                Collections.emptyList(), values.get(0), false, OptionLines.shaderWait(values), Takes.AT_THE_NEXT_START, null);
    }

    /** 1024 is the game's own size, which it takes without being told. A running game keeps its size, and turns them off and on. */
    private static Option shadows() {
        List<Value> values = Arrays.asList(new Value("0", "Off"), OptionLines.square(512), OptionLines.square(1024), OptionLines.square(2048),
                OptionLines.square(4096), OptionLines.square(8192));
        return new Option(Group.GRAPHICS, false, "Shadows", "Off is the fastest.", values, Collections.emptyList(), values.get(2), false,
                OptionLines.shadows(values), (started, id) -> id.equals("0") || id.equals(OptionLines.shadowSize(started)), null);
    }

    /**
     * FXAA 4x is Upstream's default; the game's own would be MSAA 4x (the owner's choice, ticket 12). A running game keeps
     * the MSAA it started with, also under an FXAA picked meanwhile, so only from FXAA or none to another is at once.
     */
    private static Option antiAliasing() {
        List<Value> values = Arrays.asList(new Value("off", "Off"), new Value("fxaa2", "FXAA 2x"), new Value("fxaa4", "FXAA 4x"), new Value("fxaa8", "FXAA 8x"),
                new Value("msaa2", "MSAA 2x"), new Value("msaa4", "MSAA 4x"), new Value("msaa8", "MSAA 8x"));
        return new Option(Group.GRAPHICS, false, "Anti-aliasing", "FXAA is fast, MSAA crisper but slower.", values, Collections.emptyList(), values.get(2),
                false, OptionLines.antiAliasing(values), (started, id) -> !id.startsWith("msaa") && !OptionLines.startsWithMsaa(started), null);
    }
}
