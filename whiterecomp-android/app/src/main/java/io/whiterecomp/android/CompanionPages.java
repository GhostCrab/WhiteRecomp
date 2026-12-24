// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.PartyPage;
import java.util.Arrays;
import java.util.List;

/** The Companion's pages, one line each; the tabs' order is Companion.Page's. */
final class CompanionPages {
    private CompanionPages() {}

    static List<CompanionPageView> of(GameActivity game) {
        return Arrays.asList(
                new PartyPageView(game::readGame, new PartyPage()),
                new CompanionMetricsPage(game::metricsFeed, game.metricsRule()));
    }
}
