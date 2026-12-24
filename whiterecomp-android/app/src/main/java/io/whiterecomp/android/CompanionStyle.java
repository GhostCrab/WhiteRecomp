// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

/**
 * The Companion's measures, colors and type, for its bar (CompanionView) and every page on it, so that the look is set in one
 * place. Measures are in dp and type in sp of the second screen's own density; the colors are resources (res/values/colors.xml).
 */
final class CompanionStyle {
    /** Around everything, and between two things side by side or one above the other. */
    static final int MARGIN_DP = 16, GAP_DP = 12;

    /** A switch of the bar: large enough for a thumb that isn't looked at. */
    static final int SWITCH_HEIGHT_DP = 88, HIDE_WIDTH_DP = 112, RADIUS_DP = 18;

    /** A switch's name, what it stands at, and the one line where that doesn't fit the name. */
    static final float NAME_SP = 16, VALUE_SP = 30, NOTE_SP = 14;

    static final int GROUND = R.color.background;
    static final int SWITCH = R.color.tint;
    /** A switch that is on. */
    static final int LIT = R.color.ice;
    static final int INK = R.color.text;
    static final int INK_ON_LIT = R.color.on_white;
    static final int INK_QUIET = R.color.text_quiet;

    // The metrics page. The frame rate and its graph have the room; the graph takes what the rest leaves.
    static final float METRICS_RATE_SP = 88, METRICS_TEXT_SP = 18;
    static final int METRICS_RATE_HIGH_DP = 84, METRICS_ROW_DP = 30, METRICS_BAR_DP = 2;
    /** A frame in time in the graph, as in the Metrics display, whose colors for a number that isn't fine the page has too. */
    static final int GRAPH_CALM = R.color.ice_deep;

    private CompanionStyle() {}
}
