// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameLibrary;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.ShaderPack;
import java.io.File;
import java.io.IOException;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Settings' Shaders tab: how many combinations are ready of those known so far, "Prepare now", how far a preparing is and a way to stop it,
 * and what was left out (the core's ShaderPack and ShaderPreparation, run by ShaderService).
 */
final class ShadersPane implements TabbedPage.Content {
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
        Ui.below(pane, Ui.heading(activity, "Shaders"), 0);
        Ui.below(pane, Ui.body(activity, "Compiled before you play, so that nothing pops into the picture."), 6);
        if (ShaderService.running()) showRunning(pane);
        else showStanding(pane);
    }

    private void showRunning(LinearLayout pane) {
        TextView progress = Ui.below(pane, Ui.text(activity, "", 15, R.color.text, 600), 14);
        progress.setKeepScreenOn(true);
        Ui.keepUpToDate(progress, () -> ShaderService.running() ? ShaderService.line(ShaderService.status().progress()) : null, changed);
        Ui.below(pane, Ui.body(activity, "What is done is kept. You can use other apps meanwhile."), 6);
        Ui.below(pane, Ui.control(activity, 0, "Stop", Ui.Kind.TONAL, () -> ShaderService.stop(activity)), 14);
    }

    private void showStanding(LinearLayout pane) {
        ShaderService.Status last = ShaderService.status();
        if (!last.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, last.problem()), 12);
        File shared = ShaderFiles.shared(activity);
        DeviceStorage storage = new DeviceStorage(activity);
        if (shared == null || GameFiles.look(storage).state() != GameFiles.State.THERE || !GameLibrary.find(new AppFolder(activity.getFilesDir())).isPresent()) {
            Ui.below(pane, Ui.body(activity, "Shaders are prepared once the game is downloaded and Built."), 12);
            return;
        }
        if (!ShaderFiles.libraryPrepares(activity)) {
            Ui.below(pane, Ui.warning(activity, "This game was Built by an older WhiteRecomp. A new Build is needed to prepare shaders."), 12);
            Ui.below(pane, Ui.control(activity, 0, "Go to Builds", Ui.Kind.TONAL, () -> open.accept(LauncherPage.BUILD_NOW)), 12);
            return;
        }
        try {
            showPack(pane, shared);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "shaders: the lists can't be read", e);
            Ui.below(pane, Ui.warning(activity, "The shader lists can't be read."), 12);
        }
    }

    private void showPack(LinearLayout pane, File shared) throws IOException {
        OptionsTable.ShaderSettings settings = new OptionsTable(1, 1).shaderSettings(new RuntimeConfigFile(shared, () -> false));
        ShaderPack pack = ShaderPack.open(ShaderFiles.folder(activity).toPath());
        File cache = new File(shared, ShaderFiles.CACHE);
        pack.look(ShaderFiles.driver(activity, settings.driver()), ShaderService.head(cache), cache.length());
        ShaderPack.Standing now = pack.standing(ShaderFiles.needed(activity, settings.antiAliasing()));
        String driver = settings.driver().equals("turnip") ? "Turnip" : "the device's own driver";
        Ui.below(pane, Ui.text(activity, String.format(java.util.Locale.US, "%,d of %,d combinations ready (known so far), for %s.", now.ready(), now.known(), driver),
                15, R.color.text, 600), 14);
        if (now.leftOut() > 0) {
            Ui.below(pane, Ui.body(activity, "Left out, as this driver version can't take their shader: " + count(now.leftOut()) + " ("
                    + pack.leftOut().stream().map(ShaderPack::hex).collect(Collectors.joining(", ")) + ")."), 8);
        }
        if (now.refused() > 0) Ui.below(pane, Ui.body(activity, "This driver refuses " + count(now.refused()) + "."), 8);
        if (now.missing().size() == 0) {
            Ui.below(pane, Ui.body(activity, "Everything known so far is ready."), 8);
            return;
        }
        Ui.below(pane, Ui.control(activity, 0, "Prepare now", Ui.Kind.PRIMARY, () -> {
            ShaderService.run(activity);
            changed.run();
        }), 16);
    }

    private static String count(int n) {
        return n + (n == 1 ? " combination" : " combinations");
    }
}
