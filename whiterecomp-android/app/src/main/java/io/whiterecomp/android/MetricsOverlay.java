// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.graphics.PixelFormat;
import android.graphics.Point;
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
import io.whiterecomp.android.core.MetricsFeed;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * The Metrics display over the running game: a window of its own in the place picked, with a MetricsView in it, and a thread that asks
 * the core's feed (MetricsFeed) for what it is to show, twelve times a second with the graph. It takes no touch and no focus, so the game,
 * its on-screen buttons and the swipe that opens the Dock work under it. It is a panel of the game's window, which Android puts
 * over that and under every window the Activity adds by itself, the Dock's among them (DockDrawer). Being the Activity's, it
 * goes with it on Home and comes back with it.
 *
 * <p>Off means no window, no thread and nothing read. All its methods are for the main thread.
 *
 * <p>It is an extra, and nothing in it ends the game. A reading that fails leaves the display empty rather than showing numbers
 * from before; it tries on, and goes when the feed has given up, until the choice is shown anew. It goes too when its window or
 * View fails ({@link #show} then throws, for the caller to say so).
 */
final class MetricsOverlay {
    private static final int MARGIN_DP = 8;

    private final Activity activity;
    private final Function<MetricsDisplay.Choice, MetricsFeed> feeds;
    private final Handler main = new Handler(Looper.getMainLooper());

    private MetricsDisplay.Choice choice = new MetricsDisplay.Choice(MetricsDisplay.Style.TABLE, MetricsDisplay.Level.OFF);
    private MetricsView view; // (null: off)
    private HandlerThread reader; // (null: nothing is read)
    private boolean inFront = true;
    // (the rows of this showing that the App's log has: each is said there when it first comes, for the device checks)
    private final Set<String> logged = new HashSet<>();

    /** @param feeds what says, as time goes on, what that choice shows; called and asked on the Metrics display's own thread */
    MetricsOverlay(Activity activity, Function<MetricsDisplay.Choice, MetricsFeed> feeds) {
        this.activity = activity;
        this.feeds = feeds;
    }

    void show(MetricsDisplay.Choice now) {
        stopReading();
        if (view != null && !now.equals(choice)) view.startOver();
        choice = now;
        if (!now.shown()) {
            remove();
            return;
        }
        try {
            if (view == null) {
                if (activity.isFinishing() || activity.getWindow().getDecorView().getWindowToken() == null) return;
                MetricsView made = new MetricsView(activity);
                fit(activity, made, now);
                activity.getWindowManager().addView(made, placing());
                view = made; // (only once it is on the screen)
                Log.i(LauncherActivity.TAG, "the Metrics display is on");
            } else {
                fit(activity, view, now);
                activity.getWindowManager().updateViewLayout(view, placing());
            }
        } catch (RuntimeException e) {
            remove(); // (nothing reads for it any more: it would keep its last numbers)
            throw e;
        }
        logged.clear();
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
        MetricsView gone = view;
        view = null;
        try {
            activity.getWindowManager().removeViewImmediate(gone);
        } catch (RuntimeException e) { // (also on the game's way out, which this mustn't stop)
            Log.w(LauncherActivity.TAG, "the Metrics display's window can't be taken away", e);
            return;
        }
        Log.i(LauncherActivity.TAG, "the Metrics display is off");
    }

    /** In the place picked, clear of rounded corners and cutouts. */
    private WindowManager.LayoutParams placing() {
        MetricsDisplay.Place place = choice.place();
        WindowManager.LayoutParams at = new WindowManager.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        at.gravity = (place.top() ? Gravity.TOP : Gravity.BOTTOM)
                | (place.side() < 0 ? Gravity.LEFT : place.side() > 0 ? Gravity.RIGHT : Gravity.CENTER_HORIZONTAL);
        at.setTitle("Metrics");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            at.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            at.setFitInsetsTypes(0);
        }
        MetricsDisplay.Offset clear = clear(activity, place);
        at.x = clear.x();
        at.y = clear.y();
        return at;
    }

    /** Gives a view the size of that choice, and the room its table has in the place picked. */
    static void fit(Activity activity, MetricsView view, MetricsDisplay.Choice choice) {
        view.size(choice.size(), screen(activity).y - 2 * clear(activity, choice.place()).y());
    }

    /** The screen the game runs on, in pixels, as it is turned now. */
    @SuppressWarnings("deprecation") // (the newer way is Android 11's)
    static Point screen(Activity activity) {
        Point size = new Point();
        activity.getWindowManager().getDefaultDisplay().getRealSize(size);
        return size;
    }

    /** How far from its own edges the display stands in that place (the core's rule, with this screen's cutouts and corners). */
    static MetricsDisplay.Offset clear(Activity activity, MetricsDisplay.Place place) {
        int margin = Ui.dp(activity, MARGIN_DP);
        WindowInsets insets = activity.getWindow().getDecorView().getRootWindowInsets();
        DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
        int radius = 0;
        if (insets != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            int position = place.top() ? place.side() < 0 ? RoundedCorner.POSITION_TOP_LEFT : RoundedCorner.POSITION_TOP_RIGHT
                    : place.side() < 0 ? RoundedCorner.POSITION_BOTTOM_LEFT : RoundedCorner.POSITION_BOTTOM_RIGHT;
            RoundedCorner corner = insets.getRoundedCorner(position);
            if (corner != null) radius = corner.getRadius();
        }
        return place.offset(margin, cutout == null ? 0 : cutout.getSafeInsetLeft(), cutout == null ? 0 : cutout.getSafeInsetTop(),
                cutout == null ? 0 : cutout.getSafeInsetRight(), cutout == null ? 0 : cutout.getSafeInsetBottom(), radius);
    }

    private void read() {
        if (reader != null || view == null || !inFront) return;
        reader = new HandlerThread("metrics");
        reader.start();
        HandlerThread thread = reader;
        Handler handler = new Handler(thread.getLooper());
        MetricsDisplay.Choice shows = choice;
        handler.post(new Runnable() {
            private MetricsFeed feed;
            private List<MetricsDisplay.Entry> last;
            private boolean said; // (a failure: once is enough for the log)

            @Override
            public void run() {
                List<MetricsDisplay.Entry> entries;
                try {
                    if (feed == null) feed = feeds.apply(shows);
                    entries = feed.next();
                } catch (RuntimeException e) { // (the display is an extra: the game goes on without it)
                    if (!said) Log.w(LauncherActivity.TAG, "the Metrics display can't be filled", e);
                    said = true;
                    if (feed == null || feed.givenUp()) {
                        main.post(() -> giveUp(thread));
                        return;
                    }
                    entries = Collections.emptyList(); // (nothing, rather than old numbers that look current)
                }
                if (!entries.equals(last)) {
                    last = entries;
                    List<MetricsDisplay.Entry> now = entries;
                    main.post(() -> fill(thread, now));
                }
                handler.postDelayed(this, feed.waitMs());
            }
        });
    }

    private void fill(HandlerThread thread, List<MetricsDisplay.Entry> entries) {
        if (reader != thread || view == null) return; // (stopped meanwhile)
        try {
            view.show(choice.style(), entries);
        } catch (RuntimeException e) {
            Log.w(LauncherActivity.TAG, "the Metrics display can't be drawn", e);
            giveUp(thread);
            return;
        }
        if (entries.stream().map(MetricsOverlay::row).allMatch(logged::contains)) return;
        StringBuilder said = new StringBuilder("the Metrics display shows");
        for (MetricsDisplay.Entry entry : entries) {
            logged.add(row(entry));
            said.append(entry.item() == MetricsDisplay.Item.GRAPH ? " [graph of " + entry.bars().size() + "]" : " [" + (entry.label() + " " + entry.value() + " " + entry.unit()).trim() + "]");
        }
        Log.i(LauncherActivity.TAG, said.toString());
    }

    private void giveUp(HandlerThread thread) {
        if (reader != thread) return; // (another choice is shown by now)
        stopReading();
        remove();
    }

    private static String row(MetricsDisplay.Entry entry) {
        return entry.item() + " " + entry.label();
    }

    private void stopReading() {
        if (reader != null) reader.quit();
        reader = null;
    }
}
