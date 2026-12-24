// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import android.view.View;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.MetricsDisplay;
import io.whiterecomp.android.core.MetricsFeed;
import io.whiterecomp.android.core.MetricsPage;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * The Companion's metrics page: the core's MetricsPage says what it shows and when it reads, which also hides the Metrics display
 * over the game; the numbers come on a thread of the page's own (MetricsReader) from the feed the display has too, and
 * CompanionMetricsView draws them. A reading that fails leaves the page empty; once the feed has given up it stays so until the
 * page comes on the screen anew.
 */
final class CompanionMetricsPage implements CompanionPageView {
    private final Function<MetricsDisplay.Choice, MetricsFeed> feeds;
    private final MetricsPage page;
    private CompanionMetricsView view;
    private MetricsReader reader; // (null: nothing is read)
    private boolean onScreen;
    private boolean givenUp;
    // (the rows of this showing that the App's log has, for a try on the device)
    private final Set<String> logged = new HashSet<>();

    /**
     * @param feeds as MetricsOverlay's
     * @param page told by the core's Companion whether this page is up and lit
     */
    CompanionMetricsPage(Function<MetricsDisplay.Choice, MetricsFeed> feeds, MetricsPage page) {
        this.feeds = feeds;
        this.page = page;
    }

    @Override
    public Companion.Page page() {
        return Companion.Page.METRICS;
    }

    @Override
    public String title() {
        return "Metrics";
    }

    @Override
    public View view(Context window) {
        view = new CompanionMetricsView(window);
        return view;
    }

    @Override
    public void shown(boolean on) {
        onScreen = on;
        update();
    }

    @Override
    public void update() {
        if (!onScreen || !page.reads()) {
            stop();
            givenUp = false;
        } else if (reader == null && !givenUp) {
            logged.clear();
            reader = new MetricsReader(() -> feeds.apply(MetricsPage.SHOWS), this::fill, () -> {
                reader = null;
                givenUp = true;
            }, "the Companion's metrics page");
        }
    }

    private void stop() {
        if (reader == null) return;
        reader.stop();
        reader = null;
        view.show(Collections.emptyList()); // (no numbers from before when it is lit again)
    }

    private void fill(List<MetricsDisplay.Entry> entries) {
        try {
            view.show(entries);
        } catch (RuntimeException e) { // (an extra: the game goes on without it)
            Log.w(LauncherActivity.TAG, "the Companion's metrics page can't be drawn", e);
            stop();
            givenUp = true;
            return;
        }
        boolean news = false;
        for (MetricsDisplay.Entry entry : entries) news |= logged.add(entry.item() + " " + entry.label());
        if (!news) return;
        StringBuilder said = new StringBuilder("the Companion's metrics page shows");
        for (MetricsDisplay.Entry entry : entries) {
            said.append(entry.item() == MetricsDisplay.Item.GRAPH ? " [graph of " + entry.bars().size() + "]" : " [" + entry.label() + " " + entry.value() + "]");
        }
        Log.i(LauncherActivity.TAG, said.toString());
    }
}
