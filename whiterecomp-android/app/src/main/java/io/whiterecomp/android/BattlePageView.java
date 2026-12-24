// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.SystemClock;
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
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Companion's battle page: the paradigm deck, each entry to tap for a shift, and beside it a card for each member of the
 * Player's side, with name, present role, HP and its bar. What is shown, and what a tap asks for, is the core's BattlePage's;
 * what it is made of comes from the game, asked ten times a second while the page is up (GameActivity.readBattle).
 *
 * <p>The deck and the members are built again each for itself, and the deck only when its entries are others: the HP changes
 * all the time, and a card that is built anew under a finger takes no tap. Without a deck the members have the whole page.
 *
 * <p>It is read in the middle of a fight, in a glance: a paradigm is its three colored blocks before it is its name, the active
 * one is the only one whose blocks are full, and a member who needs help is a colored card, not a colored number.
 */
final class BattlePageView implements CompanionPageView {
    private static final int PARTY = 3;
    /** The deck has at least this many rows, so that one paradigm is as large as six. */
    private static final int ROWS = 3;
    /** Up to here a paradigm has a whole row, and larger words; with more there are two columns. */
    private static final int WIDE_UP_TO = 3;
    /** The deck's and the members' shares of the width. */
    private static final int DECK_WIDTH = 8, MEMBERS_WIDTH = 5;
    /** How high the blocks of the roles are, in three rows and in four, and what is between them. */
    private static final int BLOCK_DP = 44, LOW_BLOCK_DP = 32, BLOCK_GAP_DP = 5;
    /**
     * The deck pales and comes back slowly, and not at all for a moment without a shift that is over at once: a page that
     * blinks beside a fight would call for a look each time. What a tap does goes by the game's word alone, without this delay.
     */
    private static final int PALE_AFTER_MS = 200, PALE_MS = 250, BACK_MS = 120;

    private final Supplier<GameState> game;
    private final BooleanSupplier held;
    private final BattlePage page;
    private final Consumer<BattlePage.Shift> shift;
    private FrameLayout body;
    private FrameLayout deck, members; // (the row's two, while there is a battle)
    private final List<Entry> entries = new ArrayList<>(); // (the deck's cards, in its order)
    private BattlePage.Shown drawn; // (what the body shows; null: nothing yet)
    private long fingerUp; // (when the finger left the card being tapped, in uptime; 0: a click without one)

    /** A paradigm's card, and the block of each of its roles. */
    private record Entry(LinearLayout card, List<TextView> blocks) {}

    /** @param held whether the game stands still */
    BattlePageView(Supplier<GameState> game, BooleanSupplier held, BattlePage page, Consumer<BattlePage.Shift> shift) {
        this.game = game;
        this.held = held;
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
        GameState state = game.get();
        BattlePage.Shown now = page.show(state, held.getAsBoolean());
        if (now.equals(drawn)) return;
        Context c = body.getContext();
        if (!now.notice().isEmpty()) {
            clear();
            body.addView(state.kind() == GameState.Kind.GAME ? CompanionParts.empty(c, now.notice(), "The party and its paradigms are here while you fight.")
                    : CompanionParts.notice(c, state.kind(), now.notice()));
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
        if (before == null || !now.members().equals(before.members()) || (now.deck() == null) != (before.deck() == null)) {
            members.removeAllViews();
            members.addView(now.deck() == null ? alone(c, now.members()) : beside(c, now.members()));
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
        boolean anew = before == null || !sameEntries(before, now);
        if (anew) build(c, now);
        for (int i = 0; i < entries.size(); i++) {
            BattlePage.Paradigm paradigm = now.paradigms().get(i);
            Entry entry = entries.get(i);
            entry.card().setEnabled(now.allowed());
            if (!anew && before.paradigms().get(i).active() == paradigm.active()) continue;
            CompanionParts.look(entry.card(), paradigm.active() ? CompanionParts.Look.PICKED : CompanionParts.Look.CARD);
            for (int k = 0; k < entry.blocks().size(); k++) CompanionParts.playRole(entry.blocks().get(k), paradigm.roles().get(k).number(), paradigm.active());
            entry.card().setSelected(paradigm.active());
            StringBuilder said = new StringBuilder(paradigm.name());
            for (PartyPage.Role role : paradigm.roles()) said.append(", ").append(role.words());
            entry.card().setContentDescription(said.append(paradigm.active() ? ", active" : ""));
        }
        float alpha = now.allowed() ? 1 : CompanionStyle.UNUSABLE_ALPHA;
        if (before == null) {
            deck.animate().cancel();
            deck.setAlpha(alpha);
        } else if (before.allowed() != now.allowed()) {
            deck.animate().alpha(alpha).setStartDelay(now.allowed() ? 0 : PALE_AFTER_MS).setDuration(now.allowed() ? BACK_MS : PALE_MS);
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

    /** Two columns in the game's order, across, then down; few paradigms one below the other. */
    private void build(Context c, BattlePage.Deck now) {
        deck.removeAllViews();
        entries.clear();
        int count = now.paradigms().size(), across = count <= WIDE_UP_TO ? 1 : 2, gap = Ui.dp(c, CompanionStyle.GAP_DP);
        int rows = Math.max(ROWS, (count + across - 1) / across);
        LinearLayout column = Ui.column(c);
        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(c);
            for (int i = across * r; i < across * (r + 1); i++) {
                View entry = i < count ? entry(c, now.paradigms().get(i), i, across == 1, rows > ROWS) : new View(c);
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
                at.rightMargin = gap; // (the last one's is the space to the members)
                row.addView(entry, at);
            }
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            at.topMargin = r == 0 ? 0 : gap;
            column.addView(row, at);
        }
        deck.addView(column);
    }

    /** The name on one line, and below it a block for each role, the leader's first: a role is in the same place on every card. */
    private View entry(Context c, BattlePage.Paradigm paradigm, int index, boolean wide, boolean low) {
        LinearLayout card = CompanionParts.card(c);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int side = Ui.dp(c, CompanionStyle.GAP_DP);
        card.setPadding(side, 0, side, 0); // (four rows have 78 dp each)
        TextView name = wide ? CompanionParts.heading(c, paradigm.name()) : CompanionParts.body(c, paradigm.name());
        card.addView(new CompanionParts.Fitted(name));
        LinearLayout roles = new LinearLayout(c);
        List<TextView> blocks = new ArrayList<>();
        for (int i = 0; i < Math.max(PARTY, paradigm.roles().size()); i++) {
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            at.leftMargin = i == 0 ? 0 : Ui.dp(c, BLOCK_GAP_DP);
            if (i >= paradigm.roles().size()) {
                roles.addView(new View(c), at);
                continue;
            }
            int role = paradigm.roles().get(i).number();
            TextView block = CompanionParts.roleBlock(c, PartyPage.ROLES[role], role, wide ? CompanionStyle.HEADING_SP : CompanionStyle.LABEL_SP, paradigm.active());
            blocks.add(block);
            roles.addView(block, at);
        }
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, low ? LOW_BLOCK_DP : BLOCK_DP));
        at.topMargin = Ui.dp(c, low ? 5 : 8);
        card.addView(roles, at);
        CompanionParts.tappable(card, () -> tapped(index));
        card.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) fingerUp = e.getEventTime();
            return false; // (the card's own click follows)
        });
        entries.add(new Entry(card, blocks));
        return card;
    }

    /** A tap is as old as the finger's leaving: a click that the App takes up late is dropped by the core. */
    private void tapped(int index) {
        long at = fingerUp != 0 ? fingerUp : SystemClock.uptimeMillis();
        fingerUp = 0;
        if (drawn != null) page.tap(drawn, index, at).ifPresent(shift);
    }

    // ---- the members

    /** The measures of a member's card, by the room it has. */
    private enum Size {
        /** One of three beside the deck; one of four or more there. */
        BESIDE(CompanionStyle.BODY_SP, CompanionStyle.LARGE_NUMBER_SP, CompanionStyle.HP_BAR_DP, 5),
        LOW(CompanionStyle.LABEL_SP, CompanionStyle.HEADING_SP, 8, 2),
        /** Across the whole page, with the name and the HP on one line: one of four or more, of three, of two, and one alone. */
        QUARTER(CompanionStyle.HEADING_SP, 32, 12, 4),
        THIRD(24, 42, 18, 8),
        HALF(28, 56, 26, 16),
        WHOLE(34, CompanionStyle.HUGE_NUMBER_SP, 34, 24);

        final float nameSp, hpSp;
        final int barDp, gapDp;

        Size(float nameSp, float hpSp, int barDp, int gapDp) {
            this.nameSp = nameSp;
            this.hpSp = hpSp;
            this.barDp = barDp;
            this.gapDp = gapDp;
        }

        boolean across() {
            return ordinal() >= QUARTER.ordinal();
        }
    }

    /** In a column beside the deck. One or two have cards of the same size as three, so that a card stays where it is when others leave. */
    private static View beside(Context c, List<BattlePage.Member> members) {
        return column(c, members, PARTY, members.size() > PARTY ? Size.LOW : Size.BESIDE);
    }

    /** Without a deck: the whole page is the party's. */
    private static View alone(Context c, List<BattlePage.Member> members) {
        return column(c, members, 1, members.size() == 1 ? Size.WHOLE : members.size() == 2 ? Size.HALF : members.size() == PARTY ? Size.THIRD : Size.QUARTER);
    }

    private static View column(Context c, List<BattlePage.Member> members, int atLeast, Size size) {
        LinearLayout column = Ui.column(c);
        for (int i = 0; i < Math.max(atLeast, members.size()); i++) {
            View card = i < members.size() ? member(c, members.get(i), size) : new View(c);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
            at.topMargin = i == 0 ? 0 : Ui.dp(c, CompanionStyle.GAP_DP);
            column.addView(card, at);
        }
        ScrollView scroll = new ScrollView(c); // (guests may make more than there is room for)
        scroll.setFocusable(false); // (nothing on the second screen takes the controller from the game)
        scroll.setFillViewport(true);
        scroll.addView(column);
        return scroll;
    }

    /** Name and present role, the HP large with the highest beside it, and the bar. */
    private static View member(Context c, BattlePage.Member member, Size size) {
        LinearLayout card = CompanionParts.card(c);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int side = Ui.dp(c, CompanionStyle.CARD_PAD_DP), edge = Ui.dp(c, CompanionStyle.STRONG_EDGE_DP + 1);
        card.setPadding(side, edge, side, edge);
        boolean down = member.health() == BattlePage.Health.DOWN, low = member.health() == BattlePage.Health.LOW;
        CompanionParts.look(card, down ? CompanionParts.Look.DOWN : low ? CompanionParts.Look.WARNING : CompanionParts.Look.CARD);
        int ink = c.getColor(down ? CompanionStyle.INK_ON_LIT : CompanionStyle.INK), quiet = down ? ink : c.getColor(CompanionStyle.INK_QUIET);

        TextView name = CompanionParts.body(c, member.name());
        name.setTextSize(size.nameSp);
        name.setTextColor(ink);
        TextView role = CompanionParts.body(c, "");
        role.setIncludeFontPadding(false);
        role.setTextSize(size.nameSp);
        if (member.role() != null) role.setText(down ? member.role().words() : CompanionParts.role(c, member.role().words(), member.role().number()));
        if (down) role.setTextColor(ink);

        TextView hp = CompanionParts.number(c, size.hpSp);
        hp.setText(down ? "Down" : member.hp());
        hp.setTextColor(low ? c.getColor(CompanionStyle.HP_LOW) : ink);
        TextView most = CompanionParts.number(c, Math.max(CompanionStyle.LABEL_SP, size.hpSp / 2));
        most.setText(member.hp().isEmpty() || down ? "" : " / " + member.maxHp());
        most.setTextColor(quiet);
        TextView sign = CompanionParts.body(c, low ? "Low" : ""); // (color is never the only sign)
        sign.setTextSize(Math.max(CompanionStyle.LABEL_SP, size.hpSp / 2));
        sign.setTextColor(c.getColor(CompanionStyle.HP_LOW));
        LinearLayout numbers = new LinearLayout(c); // (on one baseline)
        if (size.across()) {
            LinearLayout.LayoutParams apart = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            apart.rightMargin = Ui.dp(c, 2 * CompanionStyle.GAP_DP);
            numbers.addView(new CompanionParts.Fitted(name), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            numbers.addView(role, apart);
            numbers.addView(sign, apart);
            numbers.addView(hp);
            numbers.addView(most);
            card.addView(numbers);
        } else {
            card.addView(CompanionParts.ends(c, new CompanionParts.Fitted(name), role));
            numbers.addView(hp);
            numbers.addView(new CompanionParts.Fitted(most), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            numbers.addView(sign);
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            at.topMargin = Ui.dp(c, size.gapDp);
            card.addView(numbers, at);
        }

        if (down) return card; // (an empty bar on red says less than the word)
        CompanionParts.Bar bar = new CompanionParts.Bar(c);
        bar.show(member.share(), low ? CompanionStyle.HP_LOW : CompanionStyle.HP);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(c, size.barDp));
        under.topMargin = Ui.dp(c, size.gapDp);
        card.addView(bar, under);
        return card;
    }
}
