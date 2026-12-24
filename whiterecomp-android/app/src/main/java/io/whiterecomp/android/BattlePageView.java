// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.BattlePage;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.GameState;
import java.util.function.Supplier;

/**
 * The Companion's battle page: a card for each member of the Player's side, with name, present role, HP and its bar. What is
 * shown is the core's BattlePage's; what it is made of comes from the game, asked ten times a second while the page is up
 * (GameActivity.readBattle).
 *
 * <p>The members are a column of the page's one row. Ticket 56's paradigm deck goes left of them, in that row; without a deck
 * they have the whole width.
 */
final class BattlePageView implements CompanionPageView {
    private static final int PARTY = 3;

    private final Supplier<GameState> game;
    private final BattlePage page;
    private FrameLayout body;
    private BattlePage.Shown drawn; // (what the body shows; null: nothing yet)

    BattlePageView(Supplier<GameState> game, BattlePage page) {
        this.game = game;
        this.page = page;
    }

    @Override
    public Companion.Page page() {
        return Companion.Page.BATTLE;
    }

    @Override
    public String title() {
        return "Battle";
    }

    @Override
    public View view(Context window) {
        body = new FrameLayout(window);
        drawn = null;
        return body;
    }

    /** Nothing of an earlier showing stays: the battle may be another. */
    @Override
    public void shown(boolean on) {
        drawn = null;
        if (body != null) body.removeAllViews();
    }

    @Override
    public void update() {
        if (body == null) return;
        BattlePage.Shown now = page.show(game.get());
        if (now.equals(drawn)) return;
        drawn = now;
        body.removeAllViews();
        Context c = body.getContext();
        if (!now.notice().isEmpty()) {
            body.addView(CompanionParts.empty(c, now.notice()));
            return;
        }
        LinearLayout row = new LinearLayout(c);
        row.addView(members(c, now), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        body.addView(row);
    }

    private static View members(Context c, BattlePage.Shown shown) {
        LinearLayout column = Ui.column(c);
        int count = Math.max(PARTY, shown.members().size()); // (one or two have cards of the same size as three)
        for (int i = 0; i < count; i++) {
            View card = i < shown.members().size() ? member(c, shown.members().get(i)) : new View(c);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            at.topMargin = i == 0 ? 0 : Ui.dp(c, CompanionStyle.GAP_DP);
            column.addView(card, at);
        }
        ScrollView scroll = new ScrollView(c); // (guests may make more than the three there is room for)
        scroll.setFocusable(false); // (nothing on the second screen takes the controller from the game)
        scroll.setFillViewport(true);
        scroll.addView(column);
        return scroll;
    }

    private static View member(Context c, BattlePage.Member member) {
        LinearLayout card = CompanionParts.card(c);
        card.setGravity(Gravity.CENTER_VERTICAL);
        boolean down = member.health() == BattlePage.Health.DOWN, low = member.health() == BattlePage.Health.LOW;
        CompanionParts.look(card, down ? CompanionParts.Look.BAD : low ? CompanionParts.Look.WARNING : CompanionParts.Look.CARD);
        TextView name = CompanionParts.body(c, member.name());
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        TextView role = CompanionParts.body(c, "");
        if (member.role() != null) role.setText(CompanionParts.role(c, member.role().words(), member.role().number()));
        card.addView(CompanionParts.ends(c, name, role));

        TextView hp = CompanionParts.number(c, CompanionStyle.NUMBER_SP);
        hp.setText(member.hp().isEmpty() ? "" : member.hp() + " / " + member.maxHp());
        if (down || low) hp.setTextColor(c.getColor(down ? CompanionStyle.HP_DOWN : CompanionStyle.HP_LOW));
        TextView sign = CompanionParts.label(c, down ? "Down" : low ? "Low" : ""); // (color is never the only sign)
        card.addView(CompanionParts.ends(c, hp, sign));

        CompanionParts.Bar bar = new CompanionParts.Bar(c);
        bar.show(member.share(), down ? CompanionStyle.HP_DOWN : low ? CompanionStyle.HP_LOW : CompanionStyle.HP);
        card.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, CompanionStyle.HP_BAR_DP)));
        return card;
    }
}
