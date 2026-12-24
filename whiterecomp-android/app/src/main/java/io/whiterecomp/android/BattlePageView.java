// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.BattlePage;
import io.whiterecomp.android.core.Companion;
import io.whiterecomp.android.core.GameState;
import io.whiterecomp.android.core.PartyPage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Companion's battle page: the paradigm deck, each entry to tap for a shift, and beside it a card for each member of the
 * Player's side, with name, present role, HP and its bar. What is shown, and what a tap asks for, is the core's BattlePage's;
 * what it is made of comes from the game, asked ten times a second while the page is up (GameActivity.readBattle).
 *
 * <p>The deck and the members are built again each for itself, and the deck only when its entries are others: the HP changes
 * all the time, and a card that is built anew under a finger takes no tap. Without a deck the members have the whole width.
 */
final class BattlePageView implements CompanionPageView {
    private static final int PARTY = 3;
    /** The deck's two columns have at least this many rows, so that one paradigm is as large as six. */
    private static final int ROWS = 3;
    /** The deck's and the members' shares of the width. */
    private static final int DECK_WIDTH = 8, MEMBERS_WIDTH = 5;
    /** With more entries than this each name has one line. */
    private static final int TWO_LINES_UP_TO = 6;

    private final Supplier<GameState> game;
    private final BattlePage page;
    private final Consumer<BattlePage.Shift> shift;
    private FrameLayout body;
    private FrameLayout deck, members; // (the row's two, while there is a battle)
    private final List<LinearLayout> entries = new ArrayList<>(); // (the deck's cards, in its order)
    private BattlePage.Shown drawn; // (what the body shows; null: nothing yet)
    private long fingerUp; // (when the finger left the card being tapped, in uptime; 0: a click without one)

    BattlePageView(Supplier<GameState> game, BattlePage page, Consumer<BattlePage.Shift> shift) {
        this.game = game;
        this.page = page;
        this.shift = shift;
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
        clear();
        return body;
    }

    /** Nothing of an earlier showing stays: the battle may be another. */
    @Override
    public void shown(boolean on) {
        if (body != null) clear();
    }

    private void clear() {
        drawn = null;
        deck = null;
        members = null;
        entries.clear();
        body.removeAllViews();
    }

    @Override
    public void update() {
        if (body == null) return;
        BattlePage.Shown now = page.show(game.get());
        if (now.equals(drawn)) return;
        Context c = body.getContext();
        if (!now.notice().isEmpty()) {
            clear();
            body.addView(CompanionParts.empty(c, now.notice()));
            drawn = now;
            return;
        }
        BattlePage.Shown before = members == null ? null : drawn;
        if (before == null) {
            clear();
            deck = new FrameLayout(c);
            members = new FrameLayout(c);
            LinearLayout row = new LinearLayout(c);
            row.addView(deck, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, DECK_WIDTH));
            row.addView(members, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, MEMBERS_WIDTH));
            body.addView(row);
        }
        drawn = now;
        if (before == null || !now.members().equals(before.members())) {
            members.removeAllViews();
            members.addView(members(c, now));
        }
        deck(c, before == null ? null : before.deck(), now.deck());
    }

    private void deck(Context c, BattlePage.Deck before, BattlePage.Deck now) {
        if (now == null) {
            deck.removeAllViews();
            deck.setVisibility(View.GONE); // (no deck: no place for one either)
            entries.clear();
            return;
        }
        if (now.equals(before)) return;
        deck.setVisibility(View.VISIBLE);
        if (before == null || !sameEntries(before, now)) build(c, now);
        for (int i = 0; i < entries.size(); i++) {
            BattlePage.Paradigm paradigm = now.paradigms().get(i);
            LinearLayout card = entries.get(i);
            CompanionParts.look(card, paradigm.active() ? CompanionParts.Look.PICKED : CompanionParts.Look.CARD);
            CompanionParts.usable(card, now.allowed());
            card.setSelected(paradigm.active());
            StringBuilder said = new StringBuilder(paradigm.name());
            for (PartyPage.Role role : paradigm.roles()) said.append(", ").append(role.words());
            card.setContentDescription(said.append(paradigm.active() ? ", active" : ""));
        }
    }

    private static boolean sameEntries(BattlePage.Deck a, BattlePage.Deck b) {
        if (a.paradigms().size() != b.paradigms().size()) return false;
        for (int i = 0; i < a.paradigms().size(); i++) {
            BattlePage.Paradigm one = a.paradigms().get(i), other = b.paradigms().get(i);
            if (!one.name().equals(other.name()) || !one.roles().equals(other.roles())) return false;
        }
        return true;
    }

    /** Two columns in the game's order: across, then down. */
    private void build(Context c, BattlePage.Deck now) {
        deck.removeAllViews();
        entries.clear();
        int count = now.paradigms().size(), rows = Math.max(ROWS, (count + 1) / 2), gap = Ui.dp(c, CompanionStyle.GAP_DP);
        LinearLayout column = Ui.column(c);
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(c);
            for (int i = 2 * r; i < 2 * r + 2; i++) {
                View entry = i < count ? entry(c, now.paradigms().get(i), i, count > TWO_LINES_UP_TO) : new View(c);
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                at.rightMargin = gap; // (the second one's is the space to the members)
                row.addView(entry, at);
            }
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            at.topMargin = r == 0 ? 0 : gap;
            column.addView(row, at);
        }
        deck.addView(column);
    }

    private View entry(Context c, BattlePage.Paradigm paradigm, int index, boolean oneLine) {
        LinearLayout card = CompanionParts.card(c);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int side = Ui.dp(c, CompanionStyle.CARD_PAD_DP);
        card.setPadding(side, 0, side, 0); // (eight have 78 dp each)
        TextView name = CompanionParts.body(c, paradigm.name());
        name.setMaxLines(oneLine ? 1 : 2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(name);
        CharSequence roles = "";
        for (PartyPage.Role role : paradigm.roles()) {
            roles = TextUtils.concat(roles, roles.length() == 0 ? "" : " \u00b7 ", CompanionParts.role(c, PartyPage.ROLES[role.number()], role.number()));
        }
        card.addView(CompanionParts.label(c, roles));
        CompanionParts.tappable(card, () -> tapped(index));
        card.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) fingerUp = e.getEventTime();
            return false; // (the card's own click follows)
        });
        entries.add(card);
        return card;
    }

    /** A tap is as old as the finger's leaving: a click that the App takes up late is dropped by the core. */
    private void tapped(int index) {
        long at = fingerUp != 0 ? fingerUp : SystemClock.uptimeMillis();
        fingerUp = 0;
        if (drawn != null) page.tap(drawn, index, at).ifPresent(shift);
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
