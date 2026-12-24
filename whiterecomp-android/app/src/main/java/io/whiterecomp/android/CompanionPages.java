// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import io.whiterecomp.android.core.BattlePage;
import io.whiterecomp.android.core.PartyPage;
import java.util.Arrays;
import java.util.List;

/** The Companion's pages, one line each; the tabs' order is Companion.Page's. A page whose core class is the game's to make is given the game. */
final class CompanionPages {
    private CompanionPages() {}

    static List<CompanionPageView> of(GameActivity game) {
        return Arrays.asList(
                new BattlePageView(game::readBattle, game::held, new BattlePage(), game::shiftParadigm),
                new PartyPageView(game::readGame, game::held, new PartyPage()),
                new ActionsPage(game.quickActions(), game::companionChanged),
                new CompanionMetricsPage(game::metricsFeed, game.metricsRule()));
    }
}
