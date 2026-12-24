// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import io.whiterecomp.android.core.BattlePage;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.DeviceMetrics;
import io.whiterecomp.android.core.Dock;
import io.whiterecomp.android.core.GameState;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.MetricsFeed;
import io.whiterecomp.android.core.MetricsPage;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.PartyPage;
import io.whiterecomp.android.core.PlayingOptions;
import io.whiterecomp.android.core.QuickActions;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * In the debug APK alone: the Companion with a made-up game, so that its look can be judged on a device without the game or a
 * second screen. It is the Companion's own view and core (CompanionView, Companion).
 *
 * <pre>
 * adb shell am start -n io.whiterecomp.android.test/io.whiterecomp.android.CompanionPreviewActivity [--es page actions] [--ez film true] [--ez paused true] [--ez turbo true] [--ei speed 400] [--ez oldbuild true] [--es save companion.png] [--ei dpi 320] [--ez second true]
 *     [--ez calm true] [--ez nograph true] [--ez few true]
 *     [--es game none|release|oldbuild|waiting] [--ez six true] [--ei party 3] [--ez long true] [--ei member 14]
 *     [--es cfg XRC_BOOST_SPEED=2.5,XRC_BOOST_DROPS=rare]
 *     [--ez battle true] [--ez down true] [--ez early true] [--ez pinned true] [--ei deck 8] [--ez refused true] [--ei refusedms 150] [--ei members 4]
 *     [--ez dock true]
 * </pre>
 *
 * (without {@code .test} for the App itself). It fills this screen, and takes taps. With {@code save} it also draws itself at
 * the Thor Max's lower screen's 1240x1080, at {@code dpi} dots an inch, into that file in the App's own folder on shared
 * storage. With {@code second} it is in a window on the second screen instead, the game's own way (CompanionScreen), also on a
 * display that Android only simulates ({@code settings put global overlay_display_devices 1240x1080/320}). {@code speed} is in
 * hundredths, and {@code oldbuild} is a Build from before the Companion. The pages are CompanionPages' own, without a game: the
 * metrics page with the numbers of MetricsPreviewActivity, among them warnings without {@code calm}, and with {@code nograph}
 * as for a game Built before the graph, with {@code few} on a device that tells less; the party page with a made-up game in the lines of the game's own hook
 * (game-hooks/game_state.c): {@code game} for one of the states without a party, {@code six} for a party of six with every role,
 * {@code party} for that many with the roles of the first chapters, {@code long} for German words and all eight places of the
 * equipment, one of them without a name, {@code member} for that record's card alone. {@code cfg} has lines of ff13.cfg for the
 * actions page. {@code battle} has a battle on, and so the battle page up: {@code down} has one of its three at 0 HP,
 * {@code early} is a battle before the game has paradigms; {@code pinned} has the battle page pinned. The battle has a paradigm
 * deck of six, or of {@code deck} entries (0: none, 1 to 8), which the made-up game shifts at a tap; {@code refused} is a moment
 * at which it allows no shift, and {@code refusedms} has such a moment of that length every two seconds. {@code members} has that many in the battle, the fourth a guest; {@code long} there is HP of
 * six digits, German words and a paradigm without a name. {@code dock} opens the Dock (DockDrawer) over an empty page, with the
 * five actions that it has beside a second screen; without one or a game, its numbers are this device's.
 */
public final class CompanionPreviewActivity extends Activity {
    private static final int WIDTH = 1240, HEIGHT = 1080;

    private Companion companion;
    private CompanionScreen second;
    private Integer speed;
    private int active; // (the made-up deck's entry)
    private boolean held;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MetricsPage metrics = new MetricsPage(choice -> {}); // (there is no display to hide here)
    private DockDrawer dock; // (null: the Companion is shown)
    private CompanionView onScreen; // (null: the pages are in a window on the second screen)
    private final PartyPage party = new PartyPage();

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (getIntent().getBooleanExtra("dock", false)) {
            setContentView(new View(this));
            dock = new DockDrawer(this, new MadeUpDock(), () -> new DeviceMetrics.Frames(60, 1_000_000, 20_600, 1_000), madeUpOptions(), open -> {});
            main.postDelayed(() -> dock.open(false, false), 500);
            return;
        }
        speed = getIntent().getBooleanExtra("oldbuild", false) ? null : getIntent().getIntExtra("speed", 100);
        companion = new Companion(new Companion.Game() {
            @Override
            public Integer speed() {
                return speed;
            }

            @Override
            public void turbo(boolean on) {
                Log.i(LauncherActivity.TAG, "the preview's game: turbo " + on);
            }

            @Override
            public void switchSpeed() {
                speed = speed == 100 ? 200 : 100;
            }

            @Override
            public boolean held() {
                return held;
            }

            @Override
            public void holdGame(boolean on) {
                held = on;
            }

            @Override
            public void openOptions() {
                Log.i(LauncherActivity.TAG, "the preview's game: the Dock's options");
            }

            @Override
            public boolean film() {
                return getIntent().getBooleanExtra("film", false);
            }

            @Override
            public boolean battle() {
                return getIntent().getBooleanExtra("battle", false);
            }

            @Override
            public String keptPin() {
                return getIntent().getBooleanExtra("pinned", false) ? "BATTLE" : "";
            }

            @Override
            public void metricsPage(boolean upAndLit) {
                metrics.upAndLit(upAndLit);
            }
        }, true);
        int member = getIntent().getIntExtra("member", -1);
        if (member >= 0) party.tap(member);
        held = getIntent().getBooleanExtra("paused", false);
        List<CompanionPageView> pages = pages();
        companion.pages(pages.stream().map(CompanionPageView::page).collect(Collectors.toList()));
        String page = getIntent().getStringExtra("page");
        if (page != null) companion.pick(Companion.Page.valueOf(page.toUpperCase(Locale.ROOT)));
        boolean window = getIntent().getBooleanExtra("second", false);
        if (window) {
            second = new CompanionScreen(this, companion, () -> true, pages, () -> {}, true);
        } else {
            companion.screen(true);
            companion.front(true);
            companion.drawn();
        }
        if (getIntent().getBooleanExtra("turbo", false)) {
            if (window) getWindow().getDecorView().postDelayed(() -> {
                companion.tapTurbo();
                second.sync();
            }, 500);
            else companion.tapTurbo();
        }
        if (!window) {
            onScreen = view(this, pages);
            setContentView(onScreen);
            String file = getIntent().getStringExtra("save");
            if (file != null) save(file);
        }
    }

    private void redraw() {
        if (second != null) second.sync();
        else if (onScreen != null) show(onScreen);
    }

    private void show(CompanionView view) {
        view.update(companion.bar(), companion.page(), companion.pinned());
        view.dim(companion.dimmed());
    }

    /** A game for the Dock that does nothing. */
    private static final class MadeUpDock implements Dock.Game {
        @Override
        public void holdGame(boolean on) {}

        @Override
        public boolean held() {
            return false;
        }

        @Override
        public boolean takesOptions() {
            return true;
        }

        @Override
        public void showMenu(boolean byController) {}

        @Override
        public void quit() {}

        @Override
        public void takeInput(boolean axesHeld) {}

        @Override
        public Companion.DockEntry companionEntry() {
            return Companion.DockEntry.HIDE;
        }

        @Override
        public void showCompanion(boolean show) {}
    }

    /** The options over a made-up game, with an ff13.cfg in memory that has lines as the App writes them. */
    private PlayingOptions madeUpOptions() {
        String lines = getIntent().getStringExtra("cfg");
        String[] text = {"XRC_BOOST=1\n" + (lines == null ? "XRC_BOOST_STATS=1\nXRC_BOOST_CPX=2" : lines.replace(',', '\n')) + "\n"};
        return new PlayingOptions(new OptionsTable(1920, 1080, true), new OptionsTable.ConfigFile() {
            @Override
            public String read() {
                return text[0];
            }

            @Override
            public void write(String now) {
                text[0] = now;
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
            public void setOption(String key, String value) {}

            @Override
            public void useSpeed(int hundredths) {
                if (speed != null && speed != 100) speed = hundredths;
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
        });
    }

    /** The Companion's pages with made-up contents; a page holds one View, so each showing has its own. */
    private List<CompanionPageView> pages() {
        boolean calm = getIntent().getBooleanExtra("calm", false);
        boolean graph = !getIntent().getBooleanExtra("nograph", false);
        MetricsFeed.Source all = new MetricsPreviewActivity.MadeUp(() -> calm, graph);
        MetricsFeed.Source source = getIntent().getBooleanExtra("few", false) ? withoutSome(all) : all;
        return Arrays.asList(new BattlePageView(this::madeUpBattle, () -> held, new BattlePage(), shift -> {
            Log.i(LauncherActivity.TAG, "the preview's game: " + shift);
            active = shift.index();
        }), new PartyPageView(this::madeUpGame, () -> held, party), new ActionsPage(new QuickActions(companion, madeUpOptions()), this::redraw),
                new CompanionMetricsPage(choice -> new MetricsFeed(choice, source), metrics));
    }

    /** As on a device that tells nothing of its graphics chip, the driver and the game's memory. */
    private static MetricsFeed.Source withoutSome(MetricsFeed.Source all) {
        return new MetricsFeed.Source() {
            @Override
            public DeviceMetrics.Readings read(Set<DeviceMetrics.Reading> wanted) {
                DeviceMetrics.Readings r = all.read(wanted);
                return new DeviceMetrics.Readings(r.frames(), r.battery(), r.processorSensors(), r.cores(), r.memory(), null, null, null);
            }

            @Override
            public long[] intervals() {
                return all.intervals();
            }
        };
    }

    /** The values of a game of chapter 8 as they were read on 2026-12-23 (ticket 51); the rest is made up. */
    private GameState madeUpGame() {
        String state = getIntent().getStringExtra("game");
        if ("oldbuild".equals(state)) return GameState.OLD_BUILD;
        if (state != null) return GameState.of(("state\t" + state + "\n").getBytes(StandardCharsets.ISO_8859_1));
        StringBuilder lines = new StringBuilder("state\tgame\ntime\t44294\ngil\t620\n");
        String[] names = {"Sazh", "Vanille", "Lightning", "Snow", "Fang", "Hope"};
        int[] records = {14, 17, 13, 16, 9, 11};
        String[] roles = {"Sentinel", "Commando", "Ravager", "Synergist", "Saboteur", "Medic"};
        boolean six = getIntent().getBooleanExtra("six", false), wide = getIntent().getBooleanExtra("long", false);
        String[] equipment = {"Vega 42s", "Iron Bangle", "Black Belt"};
        if (wide) {
            roles = new String[] {"Verteidiger", "Brecher", "Verheerer", "Augmentor", "Manipulator", "Heiler"};
            // (0x85 and another: a letter with dots in the game's own characters, core/.../GameText.java)
            equipment = new String[] {"Schutzengel-Doppelpistolen", "Adamantium-Armreif des Titanen", "Erneuerungsamulett der Morgenr\u0085\u00d5te", "",
                    "Kaiserlicher Orden der Verteidigung", "Eisenarmreif", "Schwarzer G\u0085\u00dbrtel", "Ring des Hexenmeisters"};
        }
        for (int i = 0; i < getIntent().getIntExtra("party", six ? 6 : 2); i++) {
            lines.append("member\t").append(records[i]).append("\t").append(six ? 999999 : 10918).append("\t").append(names[i]).append("\n");
            for (int role = 0; role < 6; role++) {
                if (six || role == 1 || role == 2) lines.append("role\t").append(role).append("\t").append(six ? 5 : role).append("\t").append(roles[role]).append("\n");
            }
            for (String item : equipment) lines.append("equip\t").append(item).append("\n");
        }
        return GameState.of(lines.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    /** A made-up deck in the lines of the game's hook: each entry's roles by number, their words (left empty) and its name. */
    private static final String[] PARADIGMS = {
        "2\t1\t2\t\t\t\tRelentless Assault", "5\t0\t5\t\t\t\tCombat Clinic", "4\t1\t3\t\t\t\tTide Turner", "1\t2\t1\t\t\t\tSlash & Burn",
        "2\t0\t2\t\t\t\tUnersch\u0085\u00dbtterliche Verteidigung", "2\t2\t2\t\t\t\tTri-disaster", "1\t2\t5\t\t\t\tDivide & Conquer", "1\t5\t1\t\t\t\tWar & Peace"};

    /** A made-up battle: one of the party low; with {@code down}, one of them at 0; with {@code early}, before paradigms. */
    private GameState madeUpBattle() {
        if (getIntent().getStringExtra("game") != null) return madeUpGame();
        boolean early = getIntent().getBooleanExtra("early", false);
        StringBuilder lines = new StringBuilder("state\tgame\n");
        if (getIntent().getBooleanExtra("battle", false)) {
            lines.append("battle\n");
            boolean wide = getIntent().getBooleanExtra("long", false), down = getIntent().getBooleanExtra("down", false);
            String[] units = {wide ? "0\t13\t999999\t999999\t2\tLightning\tVerheerer" : "0\t13\t815\t815\t2\tLightning\tRavager",
                    wide ? "1\t9\t299999\t999999\t4\tFang\tManipulator" : "1\t9\t247\t910\t1\tFang\tCommando",
                    (wide ? "2\t11\t" + (down ? 0 : 412345) + "\t999999\t0\tHope\tVerteidiger" : "2\t11\t" + (down ? 0 : 612) + "\t825\t5\tHope\tMedic"),
                    "-1\t0\t1450\t1450\t\t\t"};
            for (int i = 0; i < Math.min(units.length, getIntent().getIntExtra("members", 3)); i++) {
                String[] parts = units[i].split("\t", -1);
                if (early) parts[4] = parts[6] = "";
                lines.append("unit\t").append(String.join("\t", parts)).append("\n");
            }
            int entries = early ? 0 : Math.max(0, Math.min(PARADIGMS.length, getIntent().getIntExtra("deck", 6)));
            if (entries > 0) {
                lines.append("deck\t1\t4\t").append(entries).append("\t").append(active).append("\t")
                        .append(getIntent().getBooleanExtra("refused", false) || SystemClock.uptimeMillis() % 2000 < getIntent().getIntExtra("refusedms", 0) ? 0 : 1).append("\n");
                for (int i = 0; i < entries; i++) lines.append("paradigm\t").append(wide && i == 2 ? "4\t1\t3\t\t\t\t" : PARADIGMS[i]).append("\n");
            }
        }
        return GameState.of(lines.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private CompanionView view(Context context, List<CompanionPageView> pages) {
        CompanionView[] made = new CompanionView[1];
        made[0] = new CompanionView(context, new CompanionView.Taps() {
            @Override
            public boolean touched() {
                return companion.touched();
            }

            @Override
            public void pick(Companion.Page page) {
                companion.pick(page);
                show(made[0]);
            }

            @Override
            public void pin() {
                companion.tapPin();
                show(made[0]);
            }

            @Override
            public void turbo() {
                companion.tapTurbo();
                show(made[0]);
            }

            @Override
            public void speed() {
                companion.tapSpeed();
                show(made[0]);
            }

            @Override
            public void resume() {
                companion.tapResume();
                show(made[0]);
            }

            @Override
            public void hide() {
                finish();
            }
        }, pages);
        show(made[0]);
        return made[0];
    }

    /** Off the screen, at the other screen's size and density. */
    private void save(String name) {
        Configuration there = new Configuration(getResources().getConfiguration());
        there.densityDpi = getIntent().getIntExtra("dpi", 320);
        there.screenWidthDp = WIDTH * 160 / there.densityDpi; // (what the look is measured by: CompanionStyle.on)
        there.screenHeightDp = HEIGHT * 160 / there.densityDpi;
        CompanionView view = view(createConfigurationContext(there), pages());
        view.shown(true);
        // (a page reads on a thread of its own: the picture is taken once its numbers are there)
        main.postDelayed(() -> {
            view.tick(); // (a page that comes onto the screen begins empty)
            draw(view, name);
            view.shown(false);
        }, 700);
    }

    private void draw(View view, String name) {
        view.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, WIDTH, HEIGHT);
        Bitmap picture = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(picture));
        File file = new File(getExternalFilesDir(null), new File(name).getName());
        new Thread(() -> write(picture, file)).start();
    }

    private static void write(Bitmap picture, File file) {
        try (FileOutputStream out = new FileOutputStream(file)) {
            picture.compress(Bitmap.CompressFormat.PNG, 100, out);
            Log.i(LauncherActivity.TAG, "the preview is in " + file);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the preview can't be written", e);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (second != null) second.shown(true);
        if (onScreen != null) {
            onScreen.shown(true);
            main.post(tick);
        }
    }

    /** As CompanionScreen's, for the view on this screen. */
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            show(onScreen);
            onScreen.tick();
            main.postDelayed(this, 100);
        }
    };

    @Override
    protected void onStop() {
        if (second != null) second.shown(false);
        if (onScreen != null) {
            main.removeCallbacks(tick);
            onScreen.shown(false);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (second != null) second.destroy();
        if (dock != null) dock.destroy();
        super.onDestroy();
    }
}
