// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.Log;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.MetricsFeed;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * A thread that asks a feed (the core's MetricsFeed) for what is to be shown, at the feed's own pace, and hands each change to the
 * main one: for the Metrics display (MetricsOverlay) and the Companion's metrics page (CompanionMetricsPage). One for each
 * showing: it runs from its making until {@link #stop}, after which nothing more arrives. Its methods are for the main thread.
 *
 * <p>A reading that fails hands on an empty list rather than leaving numbers from before; it tries on, and says so once the feed
 * has given up.
 */
final class MetricsReader {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HandlerThread thread = new HandlerThread("metrics");
    private boolean stopped; // (main thread's)

    /**
     * @param feeds called and asked on this reader's own thread
     * @param fill what is to be shown now, on the main thread
     * @param giveUp told on the main thread when nothing more is to be expected; this reader has stopped then
     * @param what for the App's log, as "the Metrics display"
     */
    MetricsReader(Supplier<MetricsFeed> feeds, Consumer<List<MetricsDisplay.Entry>> fill, Runnable giveUp, String what) {
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        handler.post(new Runnable() {
            private MetricsFeed feed;
            private List<MetricsDisplay.Entry> last;
            private boolean said; // (a failure: once is enough for the log)

            @Override
            public void run() {
                List<MetricsDisplay.Entry> entries;
                try {
                    if (feed == null) feed = feeds.get();
                    entries = feed.next();
                } catch (RuntimeException e) { // (an extra: the game goes on without it)
                    if (!said) Log.w(LauncherActivity.TAG, what + " can't be filled", e);
                    said = true;
                    if (feed == null || feed.givenUp()) {
                        main.post(() -> {
                            if (stopped) return;
                            stop();
                            giveUp.run();
                        });
                        return;
                    }
                    entries = Collections.emptyList(); // (nothing, rather than old numbers that look current)
                }
                if (!entries.equals(last)) {
                    last = entries;
                    List<MetricsDisplay.Entry> now = entries;
                    main.post(() -> {
                        if (!stopped) fill.accept(now);
                    });
                }
                handler.postDelayed(this, feed.waitMs());
            }
        });
    }

    void stop() {
        stopped = true;
        thread.quit();
    }
}
