// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.res.Configuration;

/**
 * The Companion's measures, colors and type, for its bar (CompanionView) and every page on it, so that the look is set in one
 * place; the Views made of them that more than one page needs are CompanionParts'. The colors are resources
 * (res/values/colors.xml).
 *
 * <p>Measures are in dp and type in sp of a screen that is always {@link #WIDTH_DP} by {@link #HEIGHT_DP}, whatever density
 * Android gives it: {@link #on} makes the Context for that, CompanionView hands it to every page, and a View made with another
 * one comes out at another size. On the Thor Max's lower screen (1240x1080, 3.9 inches across) one of them is two pixels and
 * 0.12 mm, three quarters of what a dp is elsewhere. So a thumb needs {@link #TOUCH_DP} at least, and no type is below
 * {@link #LABEL_SP}, which is there what 12 is on a phone.
 *
 * <p>What the looks mean, on every page: a full ice blue is a switch that is on, an edge of it is what is picked among several,
 * full white is the game held, full red is a member who is down, the blocks of a paradigm are full while it is active, and nothing else is; yellow and red are the Metrics display's warning and bad. What is fine or off stays calm. Color is never the only sign.
 */
final class CompanionStyle {
    /** The screen that everything here is measured for. */
    static final int WIDTH_DP = 620, HEIGHT_DP = 540;

    // ---- the room: a page has 596 by 344 between the tabs and the bar

    /** Around everything, and between two things side by side or one above the other. */
    static final int MARGIN_DP = 12, GAP_DP = 10;
    /** The row of tabs and the pin at its end. */
    static final int TABS_HEIGHT_DP = 60, PIN_WIDTH_DP = 88;
    /** The pushpin over the pin's word, and beside the name of the page that is pinned. */
    static final int PIN_DP = 22, TAB_PIN_DP = 18;
    /** The bar under every page: its switches are hit by a thumb that isn't looked at. */
    static final int BAR_HEIGHT_DP = 92, HIDE_WIDTH_DP = 104;
    /** The least height of anything to tap on a page, and of a row in a list that is only read. */
    static final int TOUCH_DP = 60, ROW_DP = 40;

    // ---- shapes

    static final int RADIUS_DP = 14, CARD_PAD_DP = 12;
    /** The edge of a calm card, and of one that is to stand out. */
    static final int EDGE_DP = 1, STRONG_EDGE_DP = 3;
    static final int HP_BAR_DP = 12;

    // ---- type

    /** What names a thing and what explains it; a name, a row, a tab; a page's or a group's heading. */
    static final float LABEL_SP = 16, BODY_SP = 18, HEADING_SP = 20;
    /** A number in a row; one that is read at a glance, as HP; one that a page is there for, as the frame rate. */
    static final float NUMBER_SP = 20, LARGE_NUMBER_SP = 28, HUGE_NUMBER_SP = 76;
    /** How narrow the letters of a CompanionParts.Fitted get for a long name, before it ends in an ellipsis. */
    static final float NARROWEST = 0.8f;
    /** What a switch of the bar stands at. */
    static final float SWITCH_SP = 34;
    static final int REGULAR = 400, MEDIUM = 600, BOLD = 700;

    // ---- colors

    static final int GROUND = R.color.background;
    static final int CARD = R.color.card, CARD_EDGE = R.color.card_edge;
    /** Behind the tab of the page that is up; behind what is picked on a page. */
    static final int TAB = R.color.tint, PICKED = R.color.picked_ground;
    /** A switch that is on. */
    static final int LIT = R.color.ice;
    static final int INK = R.color.text, INK_QUIET = R.color.text_quiet, INK_ON_LIT = R.color.on_white;
    /** The ground of what says that the game is held. */
    static final int HELD = R.color.text;
    static final int WARNING = R.color.warning, WARNING_GROUND = R.color.warning_ground;
    static final int BAD = R.color.bad, BAD_GROUND = R.color.bad_ground;
    /** HP, as a number and a bar: calm, below a third. */
    static final int HP = R.color.ice_deep, HP_LOW = WARNING;
    /** Behind a bar's filled part. */
    static final int TRACK = R.color.card_edge;
    /** The roles in the order of the game's memory: Sentinel, Commando, Ravager, Synergist, Saboteur, Medic. */
    static final int[] ROLES = {R.color.role_sentinel, R.color.role_commando, R.color.role_ravager, R.color.role_synergist, R.color.role_saboteur, R.color.role_medic};
    /** The ground of a role that isn't being played now, in its color; and the corners of such a block. */
    static final int ROLE_GROUND_ALPHA = 0x2B, ROLE_RADIUS_DP = 8;

    /** What can't be tapped now, as a paradigm while the game allows no shift: still to be read. */
    static final float UNUSABLE_ALPHA = 0.45f;
    /** Black over the whole Companion while it is dimmed. */
    static final int DIM = 0xC8000000;

    // The metrics page. The frame rate and its graph have the room: the graph takes what the rest leaves, and without one the
    // frame rate does, in larger digits.
    static final float METRICS_RATE_SP = 124, METRICS_RATE_ALONE_SP = 190, METRICS_BESIDE_SP = 32;
    static final int METRICS_RATE_HIGH_DP = 96, METRICS_TILE_DP = 48, METRICS_TILE_PAD_DP = 8, METRICS_BAR_DP = 2;
    /** A frame in time in the graph, as in the Metrics display, whose colors for a number that isn't fine the page has too. */
    static final int GRAPH_CALM = R.color.ice_deep;

    private CompanionStyle() {}

    /** The Context for every View of the Companion: {@code window}'s, with its density set so that the measures above fit the screen. */
    static Context on(Context window) {
        Configuration there = new Configuration(window.getResources().getConfiguration());
        float fits = Math.min((float) there.screenWidthDp / WIDTH_DP, (float) there.screenHeightDp / HEIGHT_DP);
        there.densityDpi = Math.max(1, Math.round(there.densityDpi * fits));
        there.fontScale = 1; // (the room is as fixed as the screen: larger letters would push out what is to be seen)
        return window.createConfigurationContext(there);
    }
}
