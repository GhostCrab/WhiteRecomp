// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.BuildRecord;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.Home;
import io.whiterecomp.android.core.build.BuildHistory;
import io.whiterecomp.android.core.build.BuildHistory.Result;
import io.whiterecomp.android.core.build.BuildProgress;
import io.whiterecomp.android.core.build.GameBuild;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The Build as it is now, with the shaders that follow it: setup's Build step, and the Builds page's Now tab. A way to begin, how far it is with its log and a way
 * to cancel, or what went wrong with the compiler's own words and ways to try again and to share them.
 */
final class BuildPane {
    /** Under the progress of the shaders after a Build, here and in setup (SetupPage). */
    static final String SHADERS_HELP = "You can use other apps, but it's much quicker with WhiteRecomp open.";
    private static final int LOG_HEIGHT = 170;
    /** Enough for what the compiler says about one file. */
    private static final int LOG_BYTES = 12_000;

    private final Activity activity;
    private final Supplier<Home> home;
    private final PreparePane prepare;
    private final Runnable changed;
    private String problem = ""; // (why a Build couldn't even be begun)

    /** @param changed called when a Build, or the Prepare step before it, began or ended, for the page to be drawn anew */
    BuildPane(Activity activity, Supplier<Home> home, PreparePane prepare, Runnable changed) {
        this.activity = activity;
        this.home = home;
        this.prepare = prepare;
        this.changed = changed;
    }

    /** For the Builds page: with the two steps of a Build over what is shown while one of them runs. Setup lists them among its own. */
    void showWithSteps(LinearLayout pane) {
        boolean building = BuildService.running(activity);
        if (building || ShaderService.running()) Ui.below(pane, steps(building), 0);
        show(pane);
    }

    private View steps(boolean building) {
        LinearLayout steps = new LinearLayout(activity);
        steps.addView(Ui.text(activity, building ? "Build" : "\u2713 Build", 13, building ? R.color.ice : R.color.text, building ? 700 : 500));
        steps.addView(Ui.text(activity, "   \u203a   ", 13, R.color.text_quiet, 500));
        steps.addView(Ui.text(activity, "Shaders", 13, building ? R.color.text_quiet : R.color.ice, building ? 500 : 700));
        return steps;
    }

    /** Fills {@code pane}. Gives the control for the controller's focus; null while there is none. */
    View show(LinearLayout pane) {
        if (BuildService.running(activity)) return showRunning(pane);
        if (ShaderService.running()) return showShaders(pane);
        Path files = BuildService.files(activity);
        boolean wanted = GameBuild.wanted(files);
        if (PrepareService.status().running() || wanted && !PrepareService.step(activity).done()) return prepare.show(pane);
        Optional<BuildHistory.Entry> last = last();
        Result result = last.map(BuildHistory.Entry::result).orElse(Result.DONE);
        if (result == Result.FAILED) return showFailed(pane, last.get());
        if (wanted || result == Result.CANCELLED) return showCutShort(pane, result == Result.CANCELLED);
        return showIdle(pane);
    }

    /** The step after the Build: its progress, which can be skipped. No other Build is begun beside it. */
    private View showShaders(LinearLayout pane) {
        return ShaderStepPart.show(pane, "", SHADERS_HELP, "Skip", () -> {
            ShaderFiles.skip(activity);
            changed.run();
        }, null, changed);
    }

    private Optional<BuildHistory.Entry> last() {
        try {
            return BuildService.history(activity).last();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the Builds' history can't be read", e);
            return Optional.empty();
        }
    }

    private String newestLog() {
        try {
            return BuildService.history(activity).newestLog().map(log -> BuildLog.end(log, LOG_BYTES)).orElse("");
        } catch (IOException e) {
            return "";
        }
    }

    private View showRunning(LinearLayout pane) {
        Ui.below(pane, Ui.heading(activity, "Building the game"), 12);
        ProgressMeter meter = new ProgressMeter(pane, 12);
        Path files = BuildService.files(activity);
        Ui.keepUpToDate(meter.line, () -> {
            if (!BuildService.running(activity)) return null;
            BuildProgress now = GameBuild.progress(files);
            meter.show(now.percent() + " %", now.timeLeft(), now.percent(), 100);
            return now.work();
        }, changed);
        Ui.below(pane, Ui.body(activity, "You can use other apps meanwhile, and the screen can go off. The shaders follow once "
                + (gameThere() ? "" : "the game's files are here and ") + "WhiteRecomp is open."), 12);
        View cancel = Ui.below(pane, Ui.control(activity, 0, "Cancel", Ui.Kind.TONAL, () -> BuildService.cancel(activity)), 14);
        ScrollView box = Ui.log(activity, "", "The Build's log");
        TextView log = (TextView) box.getChildAt(0);
        Ui.keepUpToDate(log, this::newestLog, () -> {});
        log.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!box.isFocused()) box.post(() -> box.scrollTo(0, log.getHeight())); // (with the focus on it, the Player reads)
        });
        addLog(pane, box);
        return cancel;
    }

    private View showFailed(LinearLayout pane, BuildHistory.Entry build) {
        Path log = BuildService.history(activity).log(build.began());
        Ui.below(pane, Ui.heading(activity, "The Build failed"), 0);
        Ui.below(pane, Ui.warning(activity, build.problem()), 6);
        addLog(pane, Ui.log(activity, BuildLog.end(log, LOG_BYTES), "The Build's log"));
        View again = begin(pane, "Try again", true);
        BuildLog.shareButton(activity, pane, log, 10);
        return again;
    }

    private View showCutShort(LinearLayout pane, boolean cancelled) {
        Ui.below(pane, Ui.heading(activity, cancelled ? "The Build is cancelled" : "The Build was cut short"), 0);
        Ui.below(pane, Ui.body(activity, "What is compiled already is kept, and the Build goes on from there."), 6);
        return begin(pane, "Continue the Build", true);
    }

    private View showIdle(LinearLayout pane) {
        AppFolder folder = new AppFolder(activity.getFilesDir());
        boolean built = GameLibrary.find(folder).isPresent();
        Ui.below(pane, Ui.heading(activity, built ? "The game is Built" : "Build the game"), 0);
        String outOfDate = "";
        if (built) {
            Optional<BuildRecord> record = folder.lastBuild();
            BuildRecord now = BuildService.now(activity);
            outOfDate = record.map(r -> r.outOfDate(now)).orElse("");
            if (!outOfDate.isEmpty()) Ui.below(pane, Ui.warning(activity, outOfDate + " You can still play it."), 6);
            Ui.below(pane, Ui.body(activity, record.map(r -> "Release " + r.upstreamTag() + (r.options() == null ? "" : ", " + r.options().words()) + ".")
                    .orElse("It wasn't Built by this WhiteRecomp.")), 6);
        }
        boolean gameThere = gameThere();
        if (!gameThere) Ui.below(pane, Ui.body(activity, "The game's own files aren't here yet: Home has the next step for them. The Build doesn't have to wait for that."), 6);
        Ui.below(pane, Ui.body(activity, (built ? "A new Build" : "The Build") + " takes about 6 minutes on a Snapdragon 8 Gen 2. "
                + "You can use other apps meanwhile, and the screen can go off. Shaders that are missing are prepared after it."), 6);
        return begin(pane, built ? "Build again" : "Build", gameThere && (!built || !outOfDate.isEmpty()));
    }

    private boolean gameThere() {
        return home.get().next() == Home.Action.PLAY || home.get().next() == Home.Action.BUILD;
    }

    private View begin(LinearLayout pane, String label, boolean primary) {
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        return Ui.below(pane, Ui.control(activity, primary ? R.drawable.ic_build : 0, label, primary ? Ui.Kind.PRIMARY : Ui.Kind.TONAL, () -> {
            if (ImportService.toldToWait(activity, ModTurn.Work.BUILD)) return;
            problem = "";
            Notifications.ask(activity);
            try {
                BuildService.begin(activity);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "a Build can't be begun", e);
                problem = "The Build can't be begun: this device's own storage may be full.";
            }
            changed.run();
        }), 16);
    }

    static void addLog(LinearLayout pane, View box) {
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(pane.getContext(), LOG_HEIGHT));
        at.topMargin = Ui.dp(pane.getContext(), 12);
        pane.addView(box, at);
    }
}
