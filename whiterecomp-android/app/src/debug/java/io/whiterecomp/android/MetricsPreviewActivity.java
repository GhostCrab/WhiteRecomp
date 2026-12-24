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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * In the debug APK alone: the Metrics display over a picture, with made-up numbers, so that its look can be judged on a device
 * without the game. It is the game's own display (MetricsOverlay, MetricsView), in the same window and corner.
 *
 * <pre>
 * adb push shot.png /sdcard/Android/data/io.whiterecomp.android.test/files/shot.png
 * adb shell am start -n io.whiterecomp.android.test/io.whiterecomp.android.MetricsPreviewActivity --es picture shot.png [--es level minimal]
 * </pre>
 *
 * (without {@code .test} for the App itself). The picture is a file's name in the App's own folder on shared storage; without
 * one the ground is black. {@code level} is one of the option's values, {@code minimal} without it. Started again, it shows the new ones.
 */
public final class MetricsPreviewActivity extends Activity {
    private ImageView picture;
    private MetricsOverlay metrics;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        picture = new ImageView(this);
        picture.setBackgroundColor(0xFF000000);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        setContentView(picture);
        metrics = new MetricsOverlay(this, MetricsPreviewActivity::madeUp);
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
        MetricsDisplay.Choice choice = new MetricsDisplay.Choice(level);
        getWindow().getDecorView().post(() -> metrics.show(choice)); // (the window is there then)
    }

    /** Sixty frames a second, with a slow frame and a very slow one now and then, so that all three colors show. */
    private static List<MetricsDisplay.Entry> madeUp(MetricsDisplay.Choice choice) {
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < 512; i++) times.add(i % 61 == 30 ? 36_000L : i % 23 == 7 ? 22_000L : 16_400L + i % 7 * 100L);
        long[] intervals = new long[times.size()];
        for (int i = 0; i < intervals.length; i++) intervals[i] = times.get(i);
        DeviceMetrics.Readings readings = new DeviceMetrics.Readings(new DeviceMetrics.Frames(60, 1_000_000, 36_000, 8_000), null,
                Collections.emptyList(), Collections.emptyList(), null);
        return MetricsDisplay.entries(choice, readings, intervals);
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
