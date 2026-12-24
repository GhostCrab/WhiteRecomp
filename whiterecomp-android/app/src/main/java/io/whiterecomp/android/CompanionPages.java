// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import java.util.Collections;
import java.util.List;

/** The Companion's pages, one line each; the tabs' order is Companion.Page's. A page whose core class is the game's to make is given the game. */
final class CompanionPages {
    private CompanionPages() {}

    static List<CompanionPageView> of(GameActivity game) {
        return Collections.singletonList(new ActionsPage(game.quickActions(), game::companionChanged));
    }
}
