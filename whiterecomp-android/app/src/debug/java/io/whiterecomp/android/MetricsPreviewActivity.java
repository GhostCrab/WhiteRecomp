// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import io.whiterecomp.android.core.DeviceMetrics;
import io.whiterecomp.android.core.MetricsDisplay;
import java.io.File;
import java.util.Arrays;
import java.util.Random;
import java.util.Set;

/**
 * In the debug APK alone: the Metrics display over a picture, with made-up numbers, so that its look can be judged on a device
 * without the game. It is the game's own display (MetricsOverlay, MetricsView), in the same window and place.
 *
 * <pre>
 * adb push shot.png /sdcard/Android/data/io.whiterecomp.android.test/files/shot.png
 * adb shell am start -n io.whiterecomp.android.test/io.whiterecomp.android.MetricsPreviewActivity --es picture shot.png [--es level minimal] [--es style pill] [--es place bottom-left] [--ei size 200] [--ez calm true]
 * </pre>
 *
 * (without {@code .test} for the App itself). The picture is a file's name in the App's own folder on shared storage; without
 * one the ground is black. {@code level} is one of the option's values ({@code minimal}, {@code normal}, {@code full}), the first
 * without it, and {@code style} likewise ({@code table}, {@code pill}), {@code place} ({@code top-right} without it,
 * {@code bottom-middle} and so on) and {@code size} in percent (100). Custom shows the frame rate and the graph here. Started
 * again, it shows the new ones. There is a warm
 * battery (a warning), a hot processor (bad) and memory getting full (a warning) among the numbers, which Normal and Full show
 * in the table and every level in the pill; with {@code calm} all of them are fine.
 */
public final class MetricsPreviewActivity extends Activity {
    private ImageView picture;
    private MetricsOverlay metrics;
    private volatile boolean calm; // (read on the overlay's thread)

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        picture = new ImageView(this);
        picture.setBackgroundColor(0xFF000000);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        setContentView(picture);
        metrics = new MetricsOverlay(this, choice -> new MetricsDisplay.Feed(choice, new MadeUp()));
        showPicture();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showPicture();
        showMetrics();
    }

    private void showPicture() {
        String name = getIntent().getStringExtra("picture");
        File folder = getExternalFilesDir(null);
        if (name == null || folder == null) {
            picture.setImageDrawable(null);
            return;
        }
        File file = new File(folder, new File(name).getName());
        picture.setImageBitmap(BitmapFactory.decodeFile(file.getPath()));
        if (!file.isFile()) Log.w(LauncherActivity.TAG, "no picture at " + file);
    }

    private void showMetrics() {
        String id = getIntent().getStringExtra("level");
        MetricsDisplay.Level level = MetricsDisplay.Level.MINIMAL;
        for (MetricsDisplay.Level each : MetricsDisplay.Level.values()) {
            if (each.id.equals(id)) level = each;
        }
        MetricsDisplay.Style style = MetricsDisplay.Style.TABLE;
        for (MetricsDisplay.Style each : MetricsDisplay.Style.values()) {
            if (each.id.equals(getIntent().getStringExtra("style"))) style = each;
        }
        MetricsDisplay.Place place = MetricsDisplay.Place.TOP_RIGHT;
        for (MetricsDisplay.Place each : MetricsDisplay.Place.values()) {
            if (each.id.equals(getIntent().getStringExtra("place"))) place = each;
        }
        MetricsDisplay.Choice plain = new MetricsDisplay.Choice(style, level);
        MetricsDisplay.Choice choice = new MetricsDisplay.Choice(style, level, place, getIntent().getIntExtra("size", 100), plain.own());
        calm = getIntent().getBooleanExtra("calm", false);
        getWindow().getDecorView().post(() -> metrics.show(choice)); // (the window is there then)
    }

    /**
     * Sixty frames a second as a game held to them has them, each up to a quarter late and made up by the next; and among them two
     * hitches and a slow stretch, so that all three colors show.
     */
    private final class MadeUp implements MetricsDisplay.Feed.Source {
        @Override
        public DeviceMetrics.Readings read(Set<DeviceMetrics.Reading> wanted) {
            long gib = 1L << 30;
            return new DeviceMetrics.Readings(new DeviceMetrics.Frames(60, 1_000_000, 36_000, 8_000),
                    new DeviceMetrics.Battery(81, calm ? 300 : 430, 4000, 1_850_000, false), Arrays.asList(calm ? 62_000 : 109_000),
                    Arrays.asList(new DeviceMetrics.Core(3_000_000, 3_200_000), new DeviceMetrics.Core(2_400_000, 2_800_000)),
                    new DeviceMetrics.Memory(15 * gib, (calm ? 6 : 2) * gib), new DeviceMetrics.Gpu(87, 680_000_000L), 4 * gib + gib / 3, "Turnip");
        }

        @Override
        public long[] intervals() {
            long[] intervals = new long[512];
            Random random = new Random(45);
            long before = 0;
            for (int i = 0; i < intervals.length; i++) {
                long late = random.nextInt(4_000);
                intervals[i] = i == 90 || i == 410 ? 45_000 : (i > 250 && i < 290 ? 22_000 : 16_667) + late - before;
                before = late;
            }
            return intervals;
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        metrics.shown(true);
        showMetrics();
    }

    @Override
    protected void onStop() {
        metrics.shown(false);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        metrics.destroy();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        // (as the game's screen: no bars of Android's)
        if (focused) hideBars();
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
}
