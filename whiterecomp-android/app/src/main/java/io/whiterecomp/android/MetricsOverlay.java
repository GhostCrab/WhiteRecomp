// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.RoundedCorner;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import io.whiterecomp.android.core.MetricsDisplay;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The Metrics display over the running game: a window of its own at the top right, with a MetricsView in it, and a thread that asks
 * for what it is to show four times a second. It takes no touch and no focus, so the game, its on-screen buttons and the swipe
 * that opens the Dock work under it. It is a panel of the game's window, which Android puts over that and under every window the
 * Activity adds by itself, the Dock's among them (DockDrawer). Being the Activity's, it goes with it on Home and comes back with it.
 *
 * <p>Off means no window, no thread and nothing read. All its methods are for the main thread.
 */
final class MetricsOverlay {
    private static final int TICK_MS = 250; // (the graph moves with each; the numbers with every other)
    private static final int MARGIN_DP = 8;

    private final Activity activity;
    private final Function<MetricsDisplay.Choice, List<MetricsDisplay.Entry>> content;
    private final Handler main = new Handler(Looper.getMainLooper());

    private MetricsDisplay.Choice choice = new MetricsDisplay.Choice(MetricsDisplay.Level.OFF);
    private MetricsView view; // (null: off)
    private HandlerThread reader; // (null: nothing is read)
    private boolean inFront = true;
    private boolean logged; // (the first of this showing is in the App's log: the device checks read it there)

    /** @param content what that choice shows now; asked on the overlay's own thread */
    MetricsOverlay(Activity activity, Function<MetricsDisplay.Choice, List<MetricsDisplay.Entry>> content) {
        this.activity = activity;
        this.content = content;
    }

    void show(MetricsDisplay.Choice now) {
        stopReading();
        choice = now;
        if (!now.shown()) {
            remove();
            return;
        }
        if (view == null) {
            if (activity.isFinishing() || activity.getWindow().getDecorView().getWindowToken() == null) return;
            view = new MetricsView(activity);
            activity.getWindowManager().addView(view, placing());
            Log.i(LauncherActivity.TAG, "the Metrics display is on");
        }
        logged = false;
        read();
    }

    /** The Activity came to the front, or left it: nothing is read for nobody. */
    void shown(boolean on) {
        inFront = on;
        if (on) read();
        else stopReading();
    }

    void destroy() {
        stopReading();
        remove();
    }

    private void remove() {
        if (view == null) return;
        activity.getWindowManager().removeViewImmediate(view);
        view = null;
        Log.i(LauncherActivity.TAG, "the Metrics display is off");
    }

    /** At the top right, clear of rounded corners and cutouts. */
    private WindowManager.LayoutParams placing() {
        WindowManager.LayoutParams at = new WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        at.gravity = Gravity.TOP | Gravity.RIGHT;
        at.setTitle("Metrics");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            at.setFitInsetsTypes(0);
        }
        Rect clear = clear();
        at.x = clear.right;
        at.y = clear.top;
        return at;
    }

    /** How far from the top and the right edge it stands. */
    private Rect clear() {
        int margin = Ui.dp(activity, MARGIN_DP);
        Rect clear = new Rect(margin, margin, margin, margin);
        WindowInsets insets = activity.getWindow().getDecorView().getRootWindowInsets();
        if (insets == null) return clear;
        DisplayCutout cutout = insets.getDisplayCutout();
        if (cutout != null) {
            clear.top = Math.max(clear.top, cutout.getSafeInsetTop());
            clear.right = Math.max(clear.right, cutout.getSafeInsetRight());
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RoundedCorner corner = insets.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT);
            if (corner != null) { // (a rectangle's corner is inside the arc from 0.3 of the radius on, both ways)
                int inside = (int) Math.ceil(corner.getRadius() * 0.3);
                clear.top = Math.max(clear.top, inside);
                clear.right = Math.max(clear.right, inside);
            }
        }
        return clear;
    }

    private void read() {
        if (reader != null || view == null || !inFront) return;
        reader = new HandlerThread("metrics");
        reader.start();
        HandlerThread thread = reader;
        Handler handler = new Handler(thread.getLooper());
        MetricsDisplay.Choice shows = choice;
        handler.post(new Runnable() {
            private List<MetricsDisplay.Entry> last;
            private int tick;

            @Override
            public void run() {
                List<MetricsDisplay.Entry> entries;
                try {
                    entries = content.apply(shows);
                } catch (RuntimeException e) { // (the display is an extra: the game goes on without it)
                    Log.w(LauncherActivity.TAG, "the Metrics display can't be filled", e);
                    return;
                }
                if (tick++ % 2 != 0) entries = withNumbersOf(entries, last);
                if (!entries.equals(last)) {
                    last = entries;
                    List<MetricsDisplay.Entry> now = entries;
                    main.post(() -> fill(thread, now));
                }
                handler.postDelayed(this, TICK_MS);
            }
        });
    }

    /** Those, with each number as it was before: the numbers change twice a second. */
    private static List<MetricsDisplay.Entry> withNumbersOf(List<MetricsDisplay.Entry> entries, List<MetricsDisplay.Entry> before) {
        List<MetricsDisplay.Entry> mixed = new ArrayList<>(entries);
        for (int i = 0; before != null && i < mixed.size(); i++) {
            MetricsDisplay.Item item = mixed.get(i).item();
            if (item == MetricsDisplay.Item.GRAPH) continue;
            for (MetricsDisplay.Entry old : before) {
                if (old.item() == item) mixed.set(i, old);
            }
        }
        return mixed;
    }

    private void fill(HandlerThread thread, List<MetricsDisplay.Entry> entries) {
        if (reader != thread || view == null) return; // (stopped meanwhile)
        view.show(entries);
        if (logged || entries.isEmpty()) return;
        logged = true;
        StringBuilder said = new StringBuilder("the Metrics display shows");
        for (MetricsDisplay.Entry entry : entries) {
            said.append(entry.item() == MetricsDisplay.Item.GRAPH ? " [graph of " + entry.bars().size() + "]" : " [" + entry.label() + " " + entry.value() + "]");
        }
        Log.i(LauncherActivity.TAG, said.toString());
    }

    private void stopReading() {
        if (reader != null) reader.quit();
        reader = null;
    }
}
