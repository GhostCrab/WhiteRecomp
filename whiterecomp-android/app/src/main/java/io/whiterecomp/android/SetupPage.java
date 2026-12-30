// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.Readiness;
import io.whiterecomp.android.core.SetupFlow;
import io.whiterecomp.android.core.SetupFlow.Step;
import java.util.function.Consumer;

/**
 * The guided setup, at the step the core says is due (SetupFlow.java): the steps in a list at the left on a wide screen, or one
 * line above on a narrow one, and the step itself in a card. While the game downloads that is the Build, which runs beside it.
 * Above that one is the question about the Saves, once there is one (SavesInSetupPart).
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
    private final SavesInSetupPart saves;

    /**
     * @param results what the steps have brought about, from which the core tells which one is shown and which are marked
     * @param storage the Storage step's content; {@code steam}, {@code download}, {@code prepare} and {@code build} are those of their steps
     * @param readiness asked for at the Welcome step, which shows the rest once it is told
     */
    SetupPage(Activity a, SetupFlow.Results results, boolean wide, StoragePane storage, SteamPane steam, DownloadPane download, PreparePane prepare, BuildPane build,
            Consumer<Consumer<Readiness>> readiness, Actions actions, Runnable changed) {
        Step now = SetupFlow.card(results);
        boolean besideDownload = SetupFlow.marked(results).size() > 1;
        this.steam = now == Step.STEAM ? steam : null;
        LinearLayout column = Ui.column(a);
        LinearLayout header = Ui.below(column, Ui.headerWithBack(a, "Set up", actions::goHome), 0);
        firstFocus = header.getChildAt(0);
        saves = new SavesInSetupPart(a);
        LinearLayout card = Ui.card(a);
        if (wide) {
            LinearLayout row = new LinearLayout(a);
            row.addView(steps(a, results), new LinearLayout.LayoutParams(Ui.dp(a, 176), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            rest.leftMargin = Ui.dp(a, 16);
            LinearLayout cards = Ui.column(a);
            Ui.below(cards, saves.view(), 0);
            Ui.below(cards, card, 0);
            row.addView(cards, rest);
            Ui.below(column, row, 12);
        } else {
            Ui.below(column, Ui.section(a, "Step " + (now.ordinal() + 1) + " of " + Step.values().length + ": " + now.label + (besideDownload ? ", beside the download" : "")), 12);
            Ui.below(column, saves.view(), 8);
            Ui.below(column, card, 0);
        }
        switch (now) {
            case WELCOME: welcome(card, readiness, actions); break;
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
                if (results.library() && results.download() != SetupFlow.Download.NONE) {
                    TextView built = Ui.below(card, Ui.body(a, "The game is Built. Setup waits for its files now, and the shaders follow by themselves."), 0);
                    built.setPadding(0, 0, 0, Ui.dp(a, 14)); // (the step's own heading comes next)
                }
                View first = download.showInSetup(card);
                if (!DownloadService.status().running()) changePlace(card, actions);
                if (first != null) firstFocus = first;
                break;
            }
            case PREPARE: {
                View first = prepare.show(card);
                if (first != null) firstFocus = first;
                break;
            }
            case BUILD: {
                View first = build.show(card);
                if (first != null) firstFocus = first;
                break;
            }
            case SHADERS:
                firstFocus = ShaderStepPart.show(card, "The game is Built. This is the last step of setup.", BuildPane.SHADERS_HELP, "Skip", () -> {
                    ShaderFiles.skip(a);
                    changed.run();
                }, () -> {
                    Notifications.ask(a);
                    ShaderService.run(a);
                    changed.run();
                }, changed);
                break;
            case DONE:
                Ui.below(card, Ui.heading(a, "Ready to play"), 0);
                Ui.below(card, Ui.body(a, "The game is on this device, Built for it."), 6);
                DeviceCutscenes.line().ifPresent(line -> Ui.below(card, Ui.body(a, "Its cutscenes: " + line.text() + " Home says how far they are."), 6));
                primary(card, "Go to Home", actions::goHome);
                break;
        }
        view = Ui.page(a, column);
    }

    /** Twice a second while the Launcher is in front. */
    void lookAtSaves() {
        saves.look();
    }

    private void welcome(LinearLayout card, Consumer<Consumer<Readiness>> readiness, Actions actions) {
        Context c = card.getContext();
        Ui.below(card, Ui.heading(c, "Welcome to WhiteRecomp"), 0);
        Ui.below(card, Ui.body(c, "It downloads your own copy of FINAL FANTASY XIII from Steam and Builds it for this device. You can stop at any time and go on later."), 6);
        Ui.below(card, Ui.section(c, "This device"), 14);
        TextView looking = Ui.below(card, Ui.body(c, HelpPane.LOOKING), 2);
        readiness.accept(device -> {
            card.removeView(looking);
            View before = firstFocus;
            showWhatItNeeds(card, device, actions);
            before.setFocusedByDefault(false); // (what the Launcher does with a page's first control)
            firstFocus.setFocusedByDefault(true);
            if (before.isFocused()) firstFocus.requestFocus();
        });
    }

    private void showWhatItNeeds(LinearLayout card, Readiness device, Actions actions) {
        Context c = card.getContext();
        Ui.below(card, HelpPane.verdict(c, device), 2);
        for (Readiness.Check check : device.checks()) {
            if (!check.problem().isEmpty()) Ui.below(card, Ui.body(c, check.problem()), 2);
        }
        Ui.below(card, Ui.section(c, "Space"), 12);
        Ui.below(card, Ui.body(c, CutscenesPage.spaceAtFirst()), 2);
        Ui.below(card, Ui.section(c, "Time"), 12);
        Ui.below(card, Ui.body(c, CutscenesPage.timeAtFirst()), 2);
        if (Notifications.due(c)) Ui.below(card, Ui.body(c, "Android then asks about notifications: they show how far the download, the Build and the shaders are."), 12);
        primary(card, device.level() == Readiness.Level.UNABLE ? "Set up anyway" : "Start", actions::welcomed);
    }

    private static void changePlace(LinearLayout card, Actions actions) {
        Ui.below(card, Ui.control(card.getContext(), 0, "Change where the game goes", Ui.Kind.TONAL, actions::openStorage), 10);
    }

    private void primary(LinearLayout card, String label, Runnable onPress) {
        firstFocus = Ui.below(card, Ui.control(card.getContext(), 0, label, Ui.Kind.PRIMARY, onPress), 18);
    }

    /** Every step by name: those done with a tick, the one due marked, and the one beside it. Nothing in it can be pressed. */
    private static View steps(Context c, SetupFlow.Results results) {
        LinearLayout list = Ui.column(c);
        for (Step step : Step.values()) {
            boolean done = SetupFlow.done(results, step);
            boolean due = SetupFlow.marked(results).contains(step);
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
        // (the step's own control can be far below: the page would open there, with the question out of sight)
        return saves.first() != null ? saves.first() : firstFocus;
    }

    @Override
    public boolean back() {
        return steam != null && steam.back();
    }
}
