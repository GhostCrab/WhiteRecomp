// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.PlayingOptions;
import io.whiterecomp.android.core.QuickActions;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * In the debug APK alone: the Companion with a made-up game, so that its look can be judged on a device without the game or a
 * second screen. It is the Companion's own view and core (CompanionView, Companion).
 *
 * <pre>
 * adb shell am start -n io.whiterecomp.android.test/io.whiterecomp.android.CompanionPreviewActivity [--es page actions] [--ez film true] [--ez paused true] [--ez turbo true] [--ei speed 400] [--ez oldbuild true] [--es save companion.png] [--ei dpi 320] [--ez second true]
 * </pre>
 *
 * (without {@code .test} for the App itself). It fills this screen, and takes taps. With {@code save} it also draws itself at
 * the Thor Max's lower screen's 1240x1080, at {@code dpi} dots an inch, into that file in the App's own folder on shared
 * storage. With {@code second} it is in a window on the second screen instead, the game's own way (CompanionScreen), also on a
 * display that Android only simulates ({@code settings put global overlay_display_devices 1240x1080/320}). {@code speed} is in
 * hundredths, and {@code oldbuild} is a Build from before the Companion. The pages are CompanionPages' own, without a game.
 */
public final class CompanionPreviewActivity extends Activity {
    private static final int WIDTH = 1240, HEIGHT = 1080;

    private Companion companion;
    private CompanionScreen second;
    private Integer speed;
    private boolean held;
    private CompanionView shown; // (null: in the second screen's window, or not made yet)

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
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
        }, true);
        held = getIntent().getBooleanExtra("paused", false);
        // (a page with made-up contents: add it here)
        List<CompanionPageView> pages = Collections.singletonList(new ActionsPage(new QuickActions(companion, madeUpOptions()), this::redraw));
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
            setContentView(view(this, pages));
            String file = getIntent().getStringExtra("save");
            if (file != null) save(file, pages);
        }
    }

    private void redraw() {
        if (second != null) second.sync();
        else if (shown != null) show(shown);
    }

    private void show(CompanionView view) {
        view.update(companion.bar(), companion.page());
        view.dim(companion.dimmed());
    }

    /** The options over a made-up game, with an ff13.cfg in memory that has lines as the App writes them. */
    private PlayingOptions madeUpOptions() {
        String[] text = {"XRC_BOOST=1\nXRC_BOOST_STATS=1\nXRC_BOOST_CPX=2\n"};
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
            public void hide() {
                finish();
            }
        }, pages);
        show(made[0]);
        shown = made[0];
        return made[0];
    }

    /** Off the screen, at the other screen's size and density. */
    private void save(String name, List<CompanionPageView> pages) {
        Configuration there = new Configuration(getResources().getConfiguration());
        there.densityDpi = getIntent().getIntExtra("dpi", 320);
        View view = view(createConfigurationContext(there), pages);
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
    }

    @Override
    protected void onStop() {
        if (second != null) second.shown(false);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (second != null) second.destroy();
        super.onDestroy();
    }
}
