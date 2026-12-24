// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.ShaderPack;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Settings' Shaders tab: how many combinations are ready of those known so far, "Prepare now", how far a preparing is and a way to stop it,
 * and what was left out (the core's ShaderPack and ShaderPreparation, run by ShaderService).
 */
final class ShadersPane implements TabbedPage.Content {
    private static final int NAMED = 3; // (left-out shaders that are named)

    private final Activity activity;
    private final Runnable changed;
    private final Consumer<LauncherPage> open;

    /** @param changed called when a preparing began or ended, for the page to be drawn anew */
    ShadersPane(Activity activity, Runnable changed, Consumer<LauncherPage> open) {
        this.activity = activity;
        this.changed = changed;
        this.open = open;
    }

    @Override
    public void show(LinearLayout pane) {
        if (ShaderService.running()) ShaderProgressPart.show(pane, changed);
        else showStanding(pane);
    }

    private void showStanding(LinearLayout pane) {
        Ui.below(pane, Ui.heading(activity, "Shaders"), 0);
        String problem = ShaderService.status().problem();
        // (what went wrong stands in place of what they are for: one thing to read)
        Ui.below(pane, problem.isEmpty() ? Ui.body(activity, "They draw every surface and effect in the game. Those prepared before you play don't pop in late.")
                : Ui.warning(activity, problem), 6);
        File shared = ShaderFiles.shared(activity);
        DeviceStorage storage = new DeviceStorage(activity);
        if (shared == null || GameFiles.look(storage).state() != GameFiles.State.THERE || !GameLibrary.find(new AppFolder(activity.getFilesDir())).isPresent()) {
            Ui.below(pane, Ui.text(activity, "They can be prepared once the game is downloaded and Built.", 15, R.color.text, 600), 14);
            return;
        }
        if (!ShaderFiles.libraryPrepares(activity)) {
            Ui.below(pane, Ui.warning(activity, "This Build is from an older WhiteRecomp. Build again to prepare shaders."), 14);
            Ui.below(pane, Ui.control(activity, R.drawable.ic_build, "Go to Builds", Ui.Kind.PRIMARY, () -> open.accept(LauncherPage.BUILD_NOW)), 16);
            return;
        }
        try {
            showPack(pane, shared);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "shaders: the lists can't be read", e);
            Ui.below(pane, Ui.warning(activity, "The shader lists can't be read."), 14);
        }
    }

    private void showPack(LinearLayout pane, File shared) throws IOException {
        OptionsTable.ShaderSettings settings = new OptionsTable(1, 1).shaderSettings(new RuntimeConfigFile(shared, () -> false));
        ShaderPack pack = ShaderPack.open(ShaderFiles.folder(activity).toPath());
        File cache = new File(shared, ShaderFiles.CACHE);
        pack.look(ShaderFiles.driver(activity, settings.driver()), ShaderService.head(cache), cache.length());
        ShaderPack.Standing now = pack.standing(ShaderFiles.needed(activity, settings.antiAliasing()));
        ShaderProgressPart.Meter meter = new ShaderProgressPart.Meter(pane, 18);
        String driver = settings.driver().equals("turnip") ? "Turnip driver" : "The device's own driver";
        meter.show(standing(now), driver, now.ready(), now.known());
        meter.line.setText(String.format(Locale.US, "%,d of the %,d combinations known so far", now.ready(), now.known()));
        int notTaken = now.leftOut() + now.refused();
        if (notTaken > 0) {
            String rest = now.missing().size() == 0 ? " The rest is ready." : "";
            Ui.below(pane, Ui.fact(activity, String.format(Locale.US, "%,d left out", notTaken), "This driver can't take them." + rest + names(pack)), 14);
        }
        if (now.missing().size() == 0) return;
        Ui.below(pane, Ui.control(activity, R.drawable.ic_build, "Prepare now", Ui.Kind.PRIMARY, () -> {
            ShaderService.run(activity);
            changed.run();
        }), 16);
    }

    private static String standing(ShaderPack.Standing now) {
        if (now.ready() == 0) return "Not prepared yet";
        if (now.ready() == now.known()) return "Ready";
        return now.ready() * 100L / now.known() + " % ready";
    }

    /** The shaders that ended the process, by the hashes a log has them by: a few, since a Player needs none of them. */
    private static String names(ShaderPack pack) {
        int all = pack.leftOut().size();
        if (all == 0) return "";
        return (all == 1 ? " Shader " : " Shaders ") + pack.leftOut().stream().limit(NAMED).map(ShaderPack::hex).collect(Collectors.joining(", "))
                + (all > NAMED ? " and " + (all - NAMED) + " more" : "");
    }
}
