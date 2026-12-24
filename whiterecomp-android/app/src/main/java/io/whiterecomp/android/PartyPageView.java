// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.GameState;
import io.whiterecomp.android.core.PartyPage;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The Companion's party page: play time and gil above, a card for each character below, two side by side, or one character
 * alone with their equipment. What is shown is the core's PartyPage's; what it is made of comes from the game, asked ten times a
 * second while the page is up (GameActivity.readGame). The cards are made again only when they changed, so that a finger on one
 * isn't lost to the play time's next second.
 */
final class PartyPageView implements CompanionPageView {
    private static final int ROLES_IN_A_LINE = 3;

    private final Supplier<GameState> game;
    private final PartyPage page;
    private TextView time;
    private TextView gil;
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
        all.addView(CompanionParts.ends(window, time, gil), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
        PartyPage.Shown now = page.show(game.get());
        time.setText(now.playTime().isEmpty() ? "" : "Play time " + now.playTime());
        gil.setText(now.gil().isEmpty() ? "" : now.gil() + " gil");
        if (drawn != null && drawn.notice().equals(now.notice()) && drawn.cards().equals(now.cards()) && Objects.equals(drawn.alone(), now.alone())) return;
        drawn = now;
        body.removeAllViews();
        Context c = body.getContext();
        if (!now.notice().isEmpty()) body.addView(CompanionParts.empty(c, now.notice()));
        else if (now.alone() != null) body.addView(alone(c, now.alone()));
        else body.addView(cards(c, now.cards()));
    }

    private View cards(Context c, List<PartyPage.Card> cards) {
        LinearLayout rows = Ui.column(c);
        int gap = Ui.dp(c, CompanionStyle.GAP_DP);
        for (int i = 0; i < cards.size(); i += 2) {
            LinearLayout row = new LinearLayout(c);
            for (int k = 0; k < 2; k++) {
                View card = k + i < cards.size() ? small(c, cards.get(i + k)) : new View(c);
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                at.leftMargin = k == 0 ? 0 : gap;
                row.addView(card, at);
            }
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            at.topMargin = i == 0 ? 0 : gap;
            rows.addView(row, at);
        }
        return scrolled(c, rows);
    }

    private View small(Context c, PartyPage.Card card) {
        LinearLayout l = face(c, card, CompanionStyle.LABEL_SP, false);
        l.setMinimumHeight(Ui.dp(c, CompanionStyle.TOUCH_DP));
        return l;
    }

    private View alone(Context c, PartyPage.Card card) {
        LinearLayout l = face(c, card, CompanionStyle.BODY_SP, true);
        for (String item : card.equipment()) {
            TextView t = CompanionParts.body(c, item);
            t.setMinHeight(Ui.dp(c, CompanionStyle.ROW_DP));
            t.setPadding(0, Ui.dp(c, CompanionStyle.GAP_DP), 0, 0);
            l.addView(t);
        }
        ScrollView scroll = scrolled(c, l);
        scroll.setFillViewport(true);
        return scroll;
    }

    /** A card to tap, with what both sizes of it have: the name, CP and the roles. */
    private LinearLayout face(Context c, PartyPage.Card card, float roleSp, boolean columns) {
        LinearLayout l = CompanionParts.card(c);
        CompanionParts.tappable(l, () -> {
            page.tap(card.record());
            update();
        });
        CompanionParts.look(l, CompanionParts.Look.CARD); // (again: with the sign of a finger on it)
        TextView name = CompanionParts.body(c, card.name());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        l.addView(CompanionParts.ends(c, name, CompanionParts.label(c, card.cp().isEmpty() ? "" : "CP " + card.cp())));
        LinearLayout line = null;
        for (int i = 0; i < card.roles().size(); i++) {
            if (i % ROLES_IN_A_LINE == 0) {
                line = new LinearLayout(c);
                l.addView(line);
            }
            PartyPage.Role role = card.roles().get(i);
            TextView word = Ui.text(c, "", roleSp, CompanionStyle.INK, CompanionStyle.MEDIUM);
            word.setText(CompanionParts.role(c, role.words(), role.number()));
            word.setSingleLine(true);
            word.setEllipsize(TextUtils.TruncateAt.END);
            // (a small card has room for three only as wide as their words; alone they stand in columns)
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(columns ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, columns ? 1 : 0);
            at.leftMargin = columns || i % ROLES_IN_A_LINE == 0 ? 0 : Ui.dp(c, 8);
            line.addView(word, at);
        }
        if (columns && line != null) for (int i = line.getChildCount(); i < ROLES_IN_A_LINE; i++) line.addView(new View(c), new LinearLayout.LayoutParams(0, 0, 1));
        return l;
    }

    private static ScrollView scrolled(Context c, View content) {
        ScrollView scroll = new ScrollView(c);
        scroll.setFocusable(false); // (nothing on the second screen takes the controller from the game)
        scroll.addView(content);
        return scroll;
    }
}
