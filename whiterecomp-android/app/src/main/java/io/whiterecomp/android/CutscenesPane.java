// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.util.Log;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CutsceneChoice;
import io.whiterecomp.android.core.CutsceneConversion;
import io.whiterecomp.android.core.Cutscenes;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.CutscenesPage.Change;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.PcCutscenes;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Settings' Cutscenes tab: which of the game's cutscenes are on this device, and another choice of them. What it says is the core's
 * CutscenesPage; the download's service carries a change out (DownloadService), and while it does, its progress stands here (DownloadPane).
 * After cutscenes were fetched for other voices, it asks whether those of the voices before can go. That the originals are made smaller begins here
 * too, and shows here how far it is and what came of it (ConversionService); another choice can be made meanwhile, which ends that first. For those that a PC sends, "Receive from a PC" opens in this tab.
 */
final class CutscenesPane implements TabbedPage.Content {
    private final Activity activity;
    private final DeviceStorage storage;
    private final DownloadPane download;
    private final Runnable changed;
    private final Consumer<LauncherPage> open;
    private Dialog asking; // (the question about the voices before)
    private LinearLayout pane;
    private boolean looks; // (a press waits for the look at what is there)
    private boolean receives; // ("Receive from a PC" is what the tab shows, until B)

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
    public boolean back() {
        if (!receives) return false;
        receives = false;
        if (ImportService.takesCutscenes()) return false; // (how far it is stands here until it is over: B leaves Settings then)
        ImportService.forgetSeen();
        pane.removeAllViews();
        show(pane);
        return true;
    }

    private void receive() {
        receives = true;
        pane.removeAllViews();
        show(pane);
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        looks = false; // (what was pressed on the page before is forgotten)
        if (receives || ImportService.takesCutscenes()) {
            receives = true;
            new ReceiveSection(activity, CutscenesPage.receives(GameDownload.last(DownloadService.records(activity)).map(GameDownload::cutscenes).orElse(CutsceneChoice.NONE))).show(pane);
            return;
        }
        // (one that runs is waited for, and one that isn't over can be given another choice)
        boolean underWay = download.showUnderWay(pane);
        if (DownloadService.status().running()) return;
        if (underWay) Ui.below(pane, Ui.section(activity, "Or another choice"), 18);
        else Ui.below(pane, Ui.heading(activity, "Cutscenes"), 0);
        GameFiles game = GameFiles.look(storage);
        if (game.state() != GameFiles.State.THERE) {
            Ui.below(pane, Ui.body(activity, "The game isn't on this device yet. Setup asks about its cutscenes."), 6);
            return;
        }
        Optional<Cutscenes> there = DeviceCutscenes.there(pane.getChildAt(0), game.folder(), changed);
        if (!there.isPresent()) return; // (it is drawn once they were looked at, in a moment)
        Optional<CutscenesPage> found = DeviceCutscenes.page(activity, game.folder(), there.get());
        if (!found.isPresent()) {
            Ui.below(pane, Ui.body(activity, "The options can't be read now: this device's storage can't be reached."), 6);
            return;
        }
        CutscenesPage page = found.get();
        ConversionService.Status making = ConversionService.status();
        if (!underWay && making.running()) {
            showMaking(pane);
            showVoices(pane, page, false);
            CutsceneRows.show(pane, page, false, change -> press(page, change));
            return;
        }
        if (!underWay) {
            Ui.below(pane, Ui.body(activity, "The game's films take more space than all the rest of it."), 6);
            String problem = DownloadService.status().problem();
            if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 8);
        }
        // (what a Player who picked them comes for stands before the choices, which fill the Nova's screen: "Go on", or the way to their PC)
        boolean smaller = page.chosen().makesSmaller();
        showVoices(pane, page, !underWay);
        if (!underWay && page.chosen().fromPc()) Ui.below(pane, Ui.control(activity, 0, ReceiveSection.NAME, Ui.Kind.PRIMARY, this::receive), 12);
        if (!underWay && smaller) showSmaller(pane, page, making.problem());
        CutsceneRows.show(pane, page, change -> press(page, change));
        if (!underWay && !smaller) showSmaller(pane, page, making.problem());
        if (!underWay) pane.post(() -> { // (once the page is on the screen)
            if (pane.isAttachedToWindow()) askAfterwards(page);
        });
    }

    /**
     * That the cutscenes of the voices aren't there, and the way to get them.
     *
     * @param first nothing is under way, so that a press here is what the page is for
     */
    private void showVoices(LinearLayout pane, CutscenesPage page, boolean first) {
        page.notInTheVoices().ifPresent(note -> {
            Ui.below(pane, Ui.warning(activity, note), 8);
            Ui.below(pane, Ui.control(activity, R.drawable.ic_download, page.getThem(), first ? Ui.Kind.PRIMARY : Ui.Kind.TONAL, () -> press(page, page.gettingThem())), 12);
        });
    }

    /** How far it is, above the choices. */
    private void showMaking(LinearLayout pane) {
        Ui.below(pane, Ui.body(activity, CutsceneConversion.downloads(ConversionService.records(activity))
                ? "The originals are downloaded and made smaller, one after the other. Each goes once its smaller one is checked."
                : "The originals are made smaller, one after the other. Each goes once its smaller one is checked."), 6);
        ProgressMeter meter = new ProgressMeter(pane, 14);
        Ui.keepUpToDate(meter.line, () -> {
            ConversionService.Status now = ConversionService.status();
            if (!now.running()) return null;
            CutsceneConversion.Progress p = now.progress();
            meter.show((p == null ? 0 : p.percent()) + " %", "", p == null ? 0 : p.frames(), p == null ? 0 : p.allFrames());
            return p == null ? "Getting ready\u2026" : p.downloading().isEmpty() ? p.line() : p.line() + "\n" + p.downloading();
        }, changed);
        Ui.below(pane, Ui.body(activity, "You can play at any time: it waits then, and goes on by itself. You can use other apps too, and the screen can go off."), 12);
        Ui.below(pane, Ui.control(activity, 0, "Pause", Ui.Kind.TONAL, () -> ConversionService.pause(activity)), 14);
        Ui.below(pane, Ui.section(activity, "Or another choice"), 18);
    }

    /** What can be made smaller, or what became of it. */
    private void showSmaller(LinearLayout pane, CutscenesPage page, String problem) {
        CutsceneConversion.Records records = ConversionService.records(activity);
        Optional<String> givenUp = !page.chosen().makesSmaller() ? Optional.empty() : CutscenesPage.givenUp(CutsceneConversion.givenUp(records));
        boolean paused = CutsceneConversion.paused(records);
        if (!problem.isEmpty()) Ui.below(pane, Ui.warning(activity, problem), 10);
        givenUp.ifPresent(names -> Ui.below(pane, Ui.warning(activity, names), 10));
        if (ConversionService.status().signedOut() && !Steam.account(activity).signedIn()) {
            Ui.below(pane, Ui.control(activity, 0, "Go to Steam", Ui.Kind.PRIMARY, () -> open.accept(LauncherPage.STEAM)), 10); // (it goes on by itself after the sign-in)
        } else if (!problem.isEmpty()) {
            goOn(pane, "Try again", () -> ConversionService.goOn(activity));
        } else if (CutsceneConversion.afterShaders(records)) {
            Ui.below(pane, Ui.body(activity, "They come by themselves once the shaders are prepared or skipped."), 10);
        } else if (page.leftToMake() && (paused || !givenUp.isPresent())) {
            Ui.below(pane, Ui.body(activity, paused ? "Making the rest smaller is paused." : "The rest can be made smaller too."), 10);
            // (without a pause it is a game with smaller ones that this App has no record of: it begins with what is there)
            if (paused) goOn(pane, "Go on", () -> ConversionService.goOn(activity));
            else Ui.below(pane, Ui.control(activity, 0, "Go on", Ui.Kind.PRIMARY, () -> press(page, page.theRest())), 10);
        } else if (givenUp.isPresent()) {
            goOn(pane, "Try again", () -> ConversionService.again(activity));
        }
        if (!page.makeSmaller().isEmpty()) Ui.below(pane, Ui.section(activity, "Smaller cutscenes"), 18);
        if (problem.isEmpty() && !CutsceneConversion.afterShaders(records) && DeviceCutscenes.needsBuild(activity)) page.needsBuild().ifPresent(note -> Ui.below(pane, Ui.warning(activity, note), 8));
        for (CutscenesPage.Row row : page.makeSmaller()) {
            Ui.below(pane, Ui.row(activity, row.label(), row.note(), "", () -> press(page, row.change())), 10);
        }
    }

    private void goOn(LinearLayout pane, String label, Runnable what) {
        Ui.below(pane, Ui.control(activity, 0, label, Ui.Kind.PRIMARY, () -> act(what)), 10);
    }

    private void act(Runnable what) {
        what.run();
        changed.run();
    }

    private void press(CutscenesPage drawn, Change change) {
        // (while they are being made the page stands for minutes: the question goes by what is there now)
        if (looks) return; // (pressed twice)
        looks = true;
        DeviceCutscenes.pageNow(pane.getChildAt(0), now -> {
            looks = false;
            ask(now.orElse(drawn), change);
        });
    }

    private void ask(CutscenesPage page, Change change) {
        DeviceCutscenes.ask(activity, page, change, () -> open.accept(LauncherPage.STEAM), () -> open.accept(LauncherPage.BUILD_NOW), () -> ConversionService.instead(activity, () -> {
            if (page.makesSmaller(change)) act(() -> ConversionService.begin(activity, change, page.fromSteam(change)));
            else if (page.awaits(change)) await(change);
            else begin(change);
        }));
    }

    private void begin(Change change) {
        DownloadService.change(activity, change);
        changed.run();
    }

    /** Nothing is to be done for those that a PC sends; a download that isn't over goes on with that choice. */
    private void await(Change change) {
        boolean kept = false;
        try {
            kept = PcCutscenes.await(DownloadService.records(activity), change.choice(), change.thenAsk());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the choice of cutscenes can't be kept", e); // (the download says so)
        }
        if (kept) changed.run();
        else begin(change);
    }

    private void askAfterwards(CutscenesPage page) {
        if (asking != null && asking.isShowing()) return;
        GameDownload.Records records = DownloadService.records(activity);
        Optional<Change> change = page.afterwards(GameDownload.asksAbout(records));
        Optional<CutscenesPage.Question> question = change.flatMap(page::question);
        if (!question.isPresent()) return;
        asking = ConfirmDialog.showUnasked(activity, question.get().title(), "The " + page.spoken().label + " ones are here now. " + question.get().text(), question.get().yes(), "Keep both",
                () -> ConversionService.instead(activity, () -> begin(change.get())));
        asking.setOnCancelListener(d -> {
            try {
                GameDownload.asked(records);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "that the cutscenes stay can't be kept", e); // (it is asked again)
            }
        });
    }
}
