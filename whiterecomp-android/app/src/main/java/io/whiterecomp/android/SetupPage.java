// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.Readiness;
import io.whiterecomp.android.core.SetupFlow;
import io.whiterecomp.android.core.SetupFlow.Step;
import java.util.function.Supplier;

/**
 * The guided setup, at the step the core says is due (SetupFlow.java): the steps in a list at the left on a wide screen, or one
 * line above on a narrow one, and the step itself in a card. A step whose ticket hasn't come yet says so.
 */
final class SetupPage implements Page {
    interface Actions {
        /** The Player has read what setup needs. */
        void welcomed();

        void openStorage();

        void goHome();
    }

    private final View view;
    private View firstFocus;
    private final SteamPane steam; // (null but at its step)

    /** @param storage the Storage step's content; {@code steam}, {@code download} and {@code prepare} are those of their steps; {@code readiness} is
     *     asked for at the Welcome step */
    SetupPage(Activity a, Step now, boolean wide, StoragePane storage, SteamPane steam, DownloadPane download, PreparePane prepare,
            Supplier<Readiness> readiness, Actions actions) {
        this.steam = now == Step.STEAM ? steam : null;
        LinearLayout column = Ui.column(a);
        LinearLayout header = Ui.below(column, Ui.headerWithBack(a, "Set up", actions::goHome), 0);
        firstFocus = header.getChildAt(0);
        LinearLayout card = Ui.card(a);
        if (wide) {
            LinearLayout row = new LinearLayout(a);
            row.addView(steps(a, now), new LinearLayout.LayoutParams(Ui.dp(a, 176), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            rest.leftMargin = Ui.dp(a, 16);
            row.addView(card, rest);
            Ui.below(column, row, 12);
        } else {
            Ui.below(column, Ui.section(a, "Step " + (now.ordinal() + 1) + " of " + Step.values().length + ": " + now.label), 12);
            Ui.below(column, card, 8);
        }
        switch (now) {
            case WELCOME: welcome(card, readiness.get(), actions); break;
            case STORAGE:
                storage.show(card);
                if (storage.first() != null) firstFocus = storage.first();
                break;
            case STEAM: {
                LinearLayout content = Ui.below(card, Ui.column(a), 0); // (it draws itself anew, and only that)
                steam.show(content);
                changePlace(card, actions);
                firstFocus = steam.first();
                break;
            }
            case DOWNLOAD: {
                View first = download.show(card);
                if (!DownloadService.status().running()) changePlace(card, actions);
                if (first != null) firstFocus = first;
                break;
            }
            case PREPARE: {
                View first = prepare.show(card);
                if (first != null) firstFocus = first;
                break;
            }
            case BUILD: later(card, now, "Building the game on this device comes in a later version of WhiteRecomp.", actions); break;
            case DONE:
                Ui.below(card, Ui.heading(a, "Ready to play"), 0);
                Ui.below(card, Ui.body(a, "The game is on this device, Built for it."), 6);
                primary(card, "Go to Home", actions::goHome);
                break;
        }
        view = Ui.page(a, column);
    }

    private void welcome(LinearLayout card, Readiness device, Actions actions) {
        Context c = card.getContext();
        Ui.below(card, Ui.heading(c, "Welcome to WhiteRecomp"), 0);
        Ui.below(card, Ui.body(c, "It downloads your own copy of FINAL FANTASY XIII from Steam and Builds it for this device. You can stop at any time and go on later."), 6);
        Ui.below(card, Ui.section(c, "This device"), 14);
        Ui.below(card, HelpPane.verdict(c, device), 2);
        for (Readiness.Check check : device.checks()) {
            if (!check.problem().isEmpty()) Ui.below(card, Ui.body(c, check.problem()), 2);
        }
        Ui.below(card, Ui.section(c, "Space"), 12);
        Ui.below(card, Ui.body(c, "About 19 GB for the game, and 43 GB more with its cutscenes. The Build needs 1.2 GB of the device's own storage as well."), 2);
        Ui.below(card, Ui.section(c, "Time"), 12);
        Ui.below(card, Ui.body(c, "About 25 minutes to download at 100 Mbit/s, or an hour and a half with the cutscenes. "
                + "The Build takes about 6 minutes on a Snapdragon 8 Gen 2."), 2);
        primary(card, device.level() == Readiness.Level.UNABLE ? "Set up anyway" : "Start", actions::welcomed);
    }

    private void later(LinearLayout card, Step step, String text, Actions actions) {
        Context c = card.getContext();
        Ui.below(card, Ui.heading(c, step.label), 0);
        Ui.below(card, Ui.warning(c, "Not in this version yet"), 6);
        Ui.below(card, Ui.body(c, text), 4);
        primary(card, "OK", actions::goHome);
    }

    private static void changePlace(LinearLayout card, Actions actions) {
        Ui.below(card, Ui.control(card.getContext(), 0, "Change where the game goes", Ui.Kind.TONAL, actions::openStorage), 10);
    }

    private void primary(LinearLayout card, String label, Runnable onPress) {
        firstFocus = Ui.below(card, Ui.control(card.getContext(), 0, label, Ui.Kind.PRIMARY, onPress), 18);
    }

    /** Every step by name: those done with a tick, the one due marked. Nothing in it can be pressed. */
    private static View steps(Context c, Step now) {
        LinearLayout list = Ui.column(c);
        for (Step step : Step.values()) {
            boolean done = step.ordinal() < now.ordinal();
            boolean due = step == now;
            TextView t = Ui.text(c, (done ? "\u2713  " : "") + step.label, 15, due ? R.color.ice : done ? R.color.text : R.color.text_quiet, due ? 700 : 500);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setMinHeight(Ui.dp(c, 40));
            t.setPadding(Ui.dp(c, 18), 0, Ui.dp(c, 8), 0);
            if (due) t.setBackground(Ui.round(c.getColor(R.color.tint), Ui.dp(c, 14)));
            Ui.below(list, t, 2);
        }
        return list;
    }

    @Override
    public View view() {
        return view;
    }

    @Override
    public View firstFocus() {
        return firstFocus;
    }

    @Override
    public boolean back() {
        return steam != null && steam.back();
    }
}
