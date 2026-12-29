// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.CutscenesPage.Change;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.LauncherPage;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Settings' Cutscenes tab: which of the game's cutscenes are on this device, and another choice of them. What it says is the core's
 * CutscenesPage; the download's service carries a change out (DownloadService), and while it does, its progress stands here (DownloadPane).
 * After cutscenes were fetched for other voices, it asks whether those of the voices before can go.
 */
final class CutscenesPane implements TabbedPage.Content {
    private final Activity activity;
    private final DeviceStorage storage;
    private final DownloadPane download;
    private final Runnable changed;
    private final Consumer<LauncherPage> open;
    private Dialog asking; // (the question about the voices before)

    /**
     * @param changed called when a change began or ended, for the page to be drawn anew
     * @param open opens another page
     */
    CutscenesPane(Activity activity, DeviceStorage storage, DownloadPane download, Runnable changed, Consumer<LauncherPage> open) {
        this.activity = activity;
        this.storage = storage;
        this.download = download;
        this.changed = changed;
        this.open = open;
    }

    @Override
    public void show(LinearLayout pane) {
        // (one that runs is waited for, and one that isn't over can be given another choice)
        boolean underWay = download.showUnderWay(pane);
        if (DownloadService.status().running()) return;
        if (underWay) Ui.below(pane, Ui.section(activity, "Or another choice"), 18);
        else Ui.below(pane, Ui.heading(activity, "Cutscenes"), 0);
        Optional<CutscenesPage> found = DeviceCutscenes.page(activity);
        if (!found.isPresent()) {
            Ui.below(pane, Ui.body(activity, GameFiles.look(storage).state() == GameFiles.State.THERE ? "The options can't be read now: this device's storage can't be reached."
                    : "The game isn't on this device yet. Setup asks about its cutscenes."), 6);
            return;
        }
        CutscenesPage page = found.get();
        if (!underWay) {
            Ui.below(pane, Ui.body(activity, "The game's films take more space than all the rest of it."), 6);
            String problem = DownloadService.status().problem();
            if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        }
        page.notInTheVoices().ifPresent(note -> {
            Ui.below(pane, Ui.warning(activity, note), 8);
            Ui.below(pane, Ui.control(activity, R.drawable.ic_download, page.getThem(), underWay ? Ui.Kind.TONAL : Ui.Kind.PRIMARY, () -> press(page, page.choices().get(0).change())), 12);
        });
        CutsceneRows.show(pane, page, change -> press(page, change));
        if (!underWay) pane.post(() -> { // (once the page is on the screen)
            if (pane.isAttachedToWindow()) askAfterwards(page);
        });
    }

    private void press(CutscenesPage page, Change change) {
        DeviceCutscenes.ask(activity, page, change, () -> open.accept(LauncherPage.STEAM), () -> begin(change));
    }

    private void begin(Change change) {
        DownloadService.change(activity, change);
        changed.run();
    }

    private void askAfterwards(CutscenesPage page) {
        if (asking != null && asking.isShowing()) return;
        GameDownload.Records records = DownloadService.records(activity);
        Optional<Change> change = page.afterwards(GameDownload.asksAbout(records));
        Optional<CutscenesPage.Question> question = change.flatMap(page::question);
        if (!question.isPresent()) return;
        asking = ConfirmDialog.showUnasked(activity, question.get().title(), "The " + page.spoken().label + " ones are here now. " + question.get().text(), question.get().yes(), "Keep both",
                () -> begin(change.get()));
        asking.setOnCancelListener(d -> {
            try {
                GameDownload.asked(records);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "that the cutscenes stay can't be kept", e); // (it is asked again)
            }
        });
    }
}
