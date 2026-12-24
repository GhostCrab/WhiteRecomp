// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.GameState;
import io.whiterecomp.android.core.PartyPage;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The Companion's party page: play time and gil above, a card for each character below, or one character alone with their
 * equipment. The cards share the whole room: up to three characters stand side by side in tall ones, with their equipment too
 * where all of it fits, more in two columns. What is shown is the core's PartyPage's; what it is made of comes from the game,
 * asked ten times a second while the page is up (GameActivity.readGame). The cards are made again only when they changed, so
 * that a finger on one isn't lost to the play time's next second.
 */
final class PartyPageView implements CompanionPageView {
    /** A tall card for each up to here; with more, two in a row. */
    private static final int SIDE_BY_SIDE = 3;
    // The lines on a card, and the room that the cards have: what CompanionStyle's page of 344 leaves below the first line.
    private static final int TOP_DP = 26, NAME_DP = 28, CP_DP = 34, LINE_DP = 24, GROUP_GAP_DP = 8;
    /** A line of a tall card, and of one alone, where there are few of them: from the first of these on in larger type. */
    private static final int AIRY_LINE_DP = 30, WIDEST_LINE_DP = 34, WIDEST_ALONE_LINE_DP = 42;
    private static final int ON_A_CARD_DP = 344 - TOP_DP - CompanionStyle.GAP_DP - 2 * CompanionStyle.CARD_PAD_DP;
    /** For the roles and the equipment on a tall card. */
    private static final int LISTS_DP = ON_A_CARD_DP - NAME_DP - CP_DP - 2 * GROUP_GAP_DP;
    /** Alone on the page: the name, and the two lists where they are short. */
    private static final float ALONE_NAME_SP = 28, ALONE_FEW_SP = 24;

    private final Supplier<GameState> game;
    private final PartyPage page;
    private TextView time;
    private TextView gil;
    private View timeName, gilName;
    private TextView hint; // (between the two: what a tap on a card does)
    private FrameLayout body;
    private PartyPage.Shown drawn; // (what the body shows; null: nothing yet)

    PartyPageView(Supplier<GameState> game, PartyPage page) {
        this.game = game;
        this.page = page;
    }

    @Override
    public Companion.Page page() {
        return Companion.Page.PARTY;
    }

    @Override
    public String title() {
        return "Party";
    }

    @Override
    public View view(Context window) {
        LinearLayout all = Ui.column(window);
        time = CompanionParts.number(window, CompanionStyle.NUMBER_SP);
        gil = CompanionParts.number(window, CompanionStyle.NUMBER_SP);
        timeName = CompanionParts.label(window, "Play time");
        gilName = CompanionParts.label(window, "Gil");
        hint = CompanionParts.label(window, "");
        hint.setGravity(Gravity.CENTER);
        LinearLayout top = new LinearLayout(window);
        top.addView(named(window, timeName, time));
        top.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(named(window, gilName, gil));
        all.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(window, TOP_DP)));
        body = new FrameLayout(window);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        rest.topMargin = Ui.dp(window, CompanionStyle.GAP_DP);
        all.addView(body, rest);
        drawn = null;
        return all;
    }

    @Override
    public void shown(boolean on) {}

    @Override
    public void update() {
        if (body == null) return;
        GameState state = game.get();
        PartyPage.Shown now = page.show(state);
        show(timeName, time, now.playTime());
        show(gilName, gil, CompanionParts.grouped(now.gil()));
        if (drawn != null && drawn.notice().equals(now.notice()) && drawn.cards().equals(now.cards()) && Objects.equals(drawn.alone(), now.alone())) return;
        drawn = now;
        body.removeAllViews();
        Context c = body.getContext();
        boolean several = now.cards().size() > 1;
        boolean equipment = now.alone() != null || equipmentFits(now.cards());
        hint.setText(!several ? "" : now.alone() != null ? "Tap for the whole party" : equipment ? "" : "Tap for equipment");
        if (!now.notice().isEmpty()) body.addView(notice(c, state.kind(), now.notice()));
        else if (now.alone() != null) body.addView(alone(c, now.alone()));
        else if (now.cards().size() == 1) body.addView(alone(c, now.cards().get(0)));
        else body.addView(cards(c, now.cards(), equipment));
    }

    /** A quiet name and its number, on one line. */
    private static LinearLayout named(Context c, View name, View number) {
        LinearLayout l = new LinearLayout(c);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.rightMargin = Ui.dp(c, CompanionStyle.GAP_DP);
        l.addView(name, at);
        l.addView(number);
        l.setBaselineAlignedChildIndex(0); // (one line with the hint beside it)
        return l;
    }

    private static void show(View name, TextView number, String now) {
        name.setVisibility(now.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        number.setText(now);
    }

    /** Why there is no party, and what helps. */
    private static View notice(Context c, GameState.Kind kind, String words) {
        return switch (kind) {
            case OLD_BUILD -> CompanionParts.needsNewBuild(c);
            case NO_GAME -> CompanionParts.empty(c, words, "Load a Save or begin a new game.");
            case OTHER_RELEASE -> CompanionParts.empty(c, words, "The game plays on without this page.");
            default -> CompanionParts.empty(c, words);
        };
    }

    // ---- all of them

    private static boolean equipmentFits(List<PartyPage.Card> cards) {
        return cards.size() <= SIDE_BY_SIDE && cards.stream().allMatch(card -> tallLines(card, cards.size(), true) * LINE_DP <= LISTS_DP);
    }

    private View cards(Context c, List<PartyPage.Card> cards, boolean equipment) {
        boolean tall = cards.size() <= SIDE_BY_SIDE;
        int across = tall ? cards.size() : 2;
        int most = cards.stream().mapToInt(card -> tallLines(card, across, equipment)).max().orElse(1);
        int lineDp = Math.min(WIDEST_LINE_DP, LISTS_DP / Math.max(1, most)); // (the same on every card)
        LinearLayout rows = Ui.column(c);
        for (int i = 0; i < cards.size(); i += across) {
            LinearLayout row = new LinearLayout(c);
            for (int k = 0; k < across; k++) {
                View card = k + i >= cards.size() ? new View(c) : tall ? tall(c, cards.get(i + k), across, equipment, lineDp) : small(c, cards.get(i + k), cards.size() <= 2 * across);
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                at.leftMargin = k == 0 ? 0 : Ui.dp(c, CompanionStyle.GAP_DP);
                row.addView(card, at);
            }
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            at.topMargin = i == 0 ? 0 : Ui.dp(c, CompanionStyle.GAP_DP);
            rows.addView(row, at);
        }
        return rows;
    }

    /** One of three rows, or of two with {@code roomy}: the roles take two lines of three there, three of two here. */
    private View small(Context c, PartyPage.Card card, boolean roomy) {
        LinearLayout l = tappable(c, card);
        l.setGravity(Gravity.CENTER_VERTICAL);
        TextView cp = cp(c, card, CompanionStyle.NUMBER_SP);
        LinearLayout top = CompanionParts.ends(c, name(c, card, CompanionStyle.NUMBER_SP), cp);
        l.addView(top, line(c, NAME_DP));
        roles(l, card, roomy ? 2 : 3, roomy ? CompanionStyle.BODY_SP : CompanionStyle.LABEL_SP, roomy ? NAME_DP : LINE_DP - 2);
        return l;
    }

    /** @param across how many stand side by side: with two, the roles have room for two in a line */
    private View tall(Context c, PartyPage.Card card, int across, boolean equipment, int lineDp) {
        float sp = lineDp < AIRY_LINE_DP ? CompanionStyle.BODY_SP : CompanionStyle.HEADING_SP;
        LinearLayout l = tappable(c, card);
        l.addView(name(c, card, CompanionStyle.NUMBER_SP), line(c, NAME_DP));
        l.addView(cp(c, card, CompanionStyle.LARGE_NUMBER_SP), line(c, CP_DP));
        gap(l);
        roles(l, card, rolesInALine(across), sp, lineDp);
        if (!equipment || card.equipment().isEmpty()) return l;
        gap(l);
        l.addView(CompanionParts.label(c, "Equipment"), line(c, lineDp));
        for (String item : card.equipment()) l.addView(word(c, item, sp), line(c, lineDp));
        return l;
    }

    private static int rolesInALine(int across) {
        return across <= 2 ? 2 : 1;
    }

    /** The lines of roles and equipment on a {@link #tall} card. */
    private static int tallLines(PartyPage.Card card, int across, boolean equipment) {
        int inALine = rolesInALine(across), roles = (card.roles().size() + inALine - 1) / inALine;
        return roles + (equipment && !card.equipment().isEmpty() ? 1 + card.equipment().size() : 0);
    }

    // ---- one alone

    /** The name, CP and the roles at the left, what they have equipped at the right. */
    private View alone(Context c, PartyPage.Card card) {
        int most = Math.max(1, Math.max(card.roles().size(), card.equipment().size()));
        int lineDp = Math.min(WIDEST_ALONE_LINE_DP, (ON_A_CARD_DP - 2 * CP_DP - GROUP_GAP_DP) / most);
        float sp = lineDp < WIDEST_LINE_DP ? CompanionStyle.HEADING_SP : ALONE_FEW_SP;
        LinearLayout l = tappable(c, card);
        l.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = Ui.column(c), right = Ui.column(c);
        left.addView(name(c, card, ALONE_NAME_SP), line(c, CP_DP));
        left.addView(cp(c, card, CompanionStyle.LARGE_NUMBER_SP), line(c, CP_DP));
        gap(left);
        roles(left, card, 1, sp, lineDp);
        TextView heading = CompanionParts.label(c, card.equipment().isEmpty() ? "" : "Equipment");
        heading.setGravity(Gravity.CENTER_VERTICAL);
        right.addView(heading, line(c, CP_DP));
        for (String item : card.equipment()) right.addView(word(c, item, sp), line(c, lineDp));
        l.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 2));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3);
        at.leftMargin = Ui.dp(c, CompanionStyle.MARGIN_DP);
        l.addView(right, at);
        return l;
    }

    // ---- what the cards are made of

    private LinearLayout tappable(Context c, PartyPage.Card card) {
        LinearLayout l = CompanionParts.card(c);
        CompanionParts.tappable(l, () -> {
            page.tap(card.record());
            update();
        });
        CompanionParts.look(l, CompanionParts.Look.CARD); // (again: with the sign of a finger on it)
        return l;
    }

    private static TextView name(Context c, PartyPage.Card card, float sp) {
        TextView name = CompanionParts.heading(c, card.name());
        name.setTextSize(sp);
        return new CompanionParts.Fitted(name);
    }

    /** Its word quiet beside the number; empty while it isn't known. */
    private static TextView cp(Context c, PartyPage.Card card, float sp) {
        TextView cp = CompanionParts.number(c, sp);
        if (card.cp().isEmpty()) return cp;
        SpannableString word = new SpannableString("CP  ");
        word.setSpan(new ForegroundColorSpan(c.getColor(CompanionStyle.INK_QUIET)), 0, word.length(), 0);
        word.setSpan(new AbsoluteSizeSpan(Math.round(CompanionStyle.LABEL_SP), true), 0, word.length(), 0);
        cp.setText(TextUtils.concat(word, CompanionParts.grouped(card.cp())));
        return cp;
    }

    /** One in a line or two, in columns; three as wide as their words, which is all the room there is for them. */
    private static void roles(LinearLayout to, PartyPage.Card card, int inALine, float sp, int highDp) {
        Context c = to.getContext();
        for (int i = 0; i < card.roles().size(); i += inALine) {
            List<PartyPage.Role> of = card.roles().subList(i, Math.min(card.roles().size(), i + inALine));
            LinearLayout line = new LinearLayout(c);
            if (inALine > 2) {
                CharSequence all = "";
                for (PartyPage.Role role : of) all = TextUtils.concat(all, all.length() == 0 ? "" : "   ", CompanionParts.role(c, role.words(), role.number()));
                line.addView(word(c, all, sp), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                for (int k = 0; k < inALine; k++) {
                    View word = k < of.size() ? word(c, CompanionParts.role(c, of.get(k).words(), of.get(k).number()), sp) : new View(c);
                    LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                    at.leftMargin = k == 0 ? 0 : Ui.dp(c, CompanionStyle.GAP_DP);
                    line.addView(word, at);
                }
            }
            to.addView(line, line(c, highDp));
        }
    }

    private static TextView word(Context c, CharSequence words, float sp) {
        return new CompanionParts.Fitted(Ui.text(c, words, sp, CompanionStyle.INK, CompanionStyle.MEDIUM));
    }

    private static LinearLayout.LayoutParams line(Context c, int highDp) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, highDp));
    }

    private static void gap(LinearLayout to) {
        to.addView(new View(to.getContext()), line(to.getContext(), GROUP_GAP_DP));
    }
}
