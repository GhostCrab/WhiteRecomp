// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.CutsceneChoice;
import io.whiterecomp.android.core.Cutscenes;
import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.StorageChoice;
import java.io.IOException;
import java.util.Optional;

/**
 * The game's download: setup's Download step, its repair on Settings' Steam tab, and what the Cutscenes tab shows while one is under way.
 * It shows a way to begin, in setup with the choice of cutscenes, how far a download is and a way to pause it, or what went wrong and a way to go on.
 */
final class DownloadPane {
    private final Activity activity;
    private final DeviceStorage storage;
    private final Runnable changed;
    private CutscenesPage.Pick picked; // (in setup; null until the Player picked)
    private View first;
    private long speedFrom;
    private long speedFromBytes = -1;
    private long shownRate;

    /** @param changed called when a download began or ended, for the page to be drawn anew */
    DownloadPane(Activity activity, DeviceStorage storage, Runnable changed) {
        this.activity = activity;
        this.storage = storage;
        this.changed = changed;
    }

    /** For Settings' Steam tab: fills {@code pane}. Gives the control for the controller's focus. */
    View show(LinearLayout pane) {
        first = null;
        if (!showUnderWay(pane)) showBeginning(pane, GameFiles.look(storage));
        return first;
    }

    /** For setup, which asks about the cutscenes as the Cutscenes tab does. */
    View showInSetup(LinearLayout pane) {
        first = null;
        GameFiles game = GameFiles.look(storage);
        DownloadService.Status now = DownloadService.status();
        Optional<GameDownload> unfinished = GameDownload.unfinished(DownloadService.records(activity));
        if (now.running() || !game.state().placed()) {
            show(pane);
            return first;
        }
        Optional<Cutscenes> there = unfinished.isPresent() ? DeviceCutscenes.there(unfinishedWords(pane, now, false), game.folder(), changed) : beginningWords(pane, now, game, false);
        if (!there.isPresent()) return null; // (it is drawn once they were looked at, in a moment)
        CutscenesPage page;
        try {
            page = pageInSetup(game, there.get());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the voices' language can't be read", e);
            Ui.below(pane, Ui.body(activity, "This device's storage can't be reached now."), 6);
            return null;
        }
        Ui.below(pane, Ui.section(activity, "Cutscenes"), 14);
        CutsceneRows.show(pane, page, change -> {
            picked = new CutscenesPage.Pick(change.choice(), page.spoken());
            changed.run();
        });
        page.englishOnly().ifPresent(note -> Ui.below(pane, Ui.body(activity, note), 8));
        Ui.below(pane, Ui.body(activity, page.withTheGame()), 8);
        add(pane, Ui.control(activity, R.drawable.ic_download, unfinished.isPresent() ? "Continue" : "Download", Ui.Kind.PRIMARY,
                () -> goOnInSetup(page, unfinished, game)), 14);
        return first;
    }

    /** What the Player has picked so far, or what is picked for them. */
    private CutscenesPage pageInSetup(GameFiles game, Cutscenes there) throws IOException {
        Language spoken = DeviceCutscenes.spoken(activity, null);
        // (until the Player picks it goes by the place, which they can change)
        CutsceneChoice pick = CutscenesPage.pickedInSetup(picked, GameDownload.last(DownloadService.records(activity)), storage, game.folder(), GameMove.bytesIn(game.folder()), there, spoken);
        return CutscenesPage.inSetup(there, pick, spoken);
    }

    private void goOnInSetup(CutscenesPage page, Optional<GameDownload> unfinished, GameFiles game) {
        CutscenesPage.Change change = page.goingOn();
        // (one that isn't over looks at the space itself, by what is still missing, before it downloads anything)
        Optional<String> tooLittle = unfinished.isPresent() ? Optional.empty() : tooLittle(game, change, page.there());
        if (tooLittle.isPresent()) {
            ConfirmDialog.tell(activity, "Not enough space", tooLittle.get());
            return;
        }
        Runnable go = () -> {
            DownloadService.beginInSetup(activity, change);
            picked = null;
            changed.run();
        };
        if (change.delete().isEmpty()) go.run();
        else DeviceCutscenes.askQuestion(activity, page, change, go);
    }

    private Optional<String> tooLittle(GameFiles game, CutscenesPage.Change change, Cutscenes there) {
        try {
            return StorageChoice.tooLittle(storage, game.folder(), change.choice(), GameMove.bytesIn(game.folder()), there);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's folder can't be read", e);
            return Optional.empty(); // (the download says what is wrong with it)
        }
    }

    /** A download that runs, or isn't over: how it stands, and a way to pause it or to go on. False when there is none. */
    boolean showUnderWay(LinearLayout pane) {
        DownloadService.Status now = DownloadService.status();
        boolean there = GameFiles.look(storage).state() == GameFiles.State.THERE;
        if (now.running()) {
            showRunning(pane, there);
            return true;
        }
        if (!GameDownload.unfinished(DownloadService.records(activity)).isPresent()) return false;
        unfinishedWords(pane, now, there);
        add(pane, Ui.control(activity, R.drawable.ic_download, "Continue", Ui.Kind.PRIMARY, () -> {
            DownloadService.goOn(activity);
            changed.run();
        }), 14);
        return true;
    }

    private void showBeginning(LinearLayout pane, GameFiles game) {
        boolean there = game.state() == GameFiles.State.THERE;
        Optional<Cutscenes> cutscenes = beginningWords(pane, DownloadService.status(), game, there);
        if (!cutscenes.isPresent()) return;
        CutscenesPage page = null; // (of a game that isn't there: setup's Download step under another roof)
        CutsceneChoice wanted;
        try {
            if (!there) page = pageInSetup(game, cutscenes.get());
            wanted = there ? DeviceCutscenes.wanted(activity, cutscenes.get()) : page.chosen();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the choice of cutscenes can't be read", e);
            return;
        }
        CutscenesPage setup = page;
        Ui.below(pane, Ui.body(activity, CutscenesPage.line(wanted) + " The Cutscenes page changes that."), 6);
        add(pane, Ui.control(activity, there ? 0 : R.drawable.ic_download, there ? "Check and repair" : "Download", there ? Ui.Kind.TONAL : Ui.Kind.PRIMARY, () -> {
            if (setup != null) {
                goOnInSetup(setup, Optional.empty(), game);
                return;
            }
            DownloadService.begin(activity, wanted);
            changed.run();
        }), 14);
    }

    /** Gives the cutscenes that are there; empty without a place for the game, or while they are looked at for the first time. */
    private Optional<Cutscenes> beginningWords(LinearLayout pane, DownloadService.Status now, GameFiles game, boolean there) {
        View heading = Ui.below(pane, Ui.heading(activity, there ? "Repair the game" : "Download the game"), 0);
        Optional<Cutscenes> cutscenes = game.state().placed() ? DeviceCutscenes.there(heading, game.folder(), changed) : Optional.empty();
        boolean smaller = there && cutscenes.isPresent() && DeviceCutscenes.wanted(activity, cutscenes.get()).smaller() != null;
        Ui.below(pane, Ui.body(activity, there ? "Checks every file against Steam's and downloads only what is damaged or missing." + (smaller ? " A damaged smaller cutscene is made again." : "")
                : "It goes on while you use other apps and with the screen off. You can pause it at any time. The game goes here: " + game.folder()), 6);
        if (!now.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, now.problem()), 8);
        return cutscenes;
    }

    /** Gives its heading. */
    private View unfinishedWords(LinearLayout pane, DownloadService.Status now, boolean there) {
        String what = cutscenesAlone() ? "The change of the cutscenes " : there ? "The repair " : "The download ";
        View heading = Ui.below(pane, Ui.heading(activity, what + (now.problem().isEmpty() ? "is paused" : "stopped")), 0);
        if (!now.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, now.problem()), 6);
        Ui.below(pane, Ui.body(activity, there ? "It goes on where it was." : "What is downloaded already stays."), 6);
        return heading;
    }

    private boolean cutscenesAlone() {
        return GameDownload.ofCutscenesAlone(DownloadService.records(activity));
    }

    private void showRunning(LinearLayout pane, boolean there) {
        Ui.below(pane, Ui.heading(activity, cutscenesAlone() ? "Changing the cutscenes" : there ? "Checking and repairing the game" : "Downloading the game"), 0);
        TextView progress = Ui.below(pane, Ui.text(activity, "", 15, R.color.text, 600), 10);
        speedFromBytes = -1;
        Ui.keepUpToDate(progress, this::line, changed);
        Ui.below(pane, Ui.body(activity, "You can use other apps meanwhile, and the screen can go off."), 6);
        add(pane, Ui.control(activity, 0, "Pause", Ui.Kind.TONAL, () -> DownloadService.pause(activity)), 14);
    }

    /** How far it is; null once it has ended. */
    private String line() {
        DownloadService.Status now = DownloadService.status();
        if (!now.running()) return null;
        if (now.stage() == Stage.DELETING) return "Deleting cutscenes\u2026";
        if (now.stage() == null || now.stage() == Stage.CONNECTING) return "Connecting to Steam\u2026";
        if (now.stage() == Stage.WAITING) return "Steam can't be reached now. The download goes on by itself when it can.";
        if (now.stage() == Stage.METERED) return Metered.WAITS;
        if (now.stage() == Stage.GAME_RUNS) return "The game is running. The rest goes on by itself once it has ended.";
        String far = StorageChoice.size(now.done()) + " of " + StorageChoice.size(now.total());
        if (now.stage() == Stage.CHECKING) return now.total() == 0 ? "Reading Steam's list of files\u2026" : "Checking the files that are here: " + far;
        if (now.done() >= now.total()) return "Finishing\u2026";
        return "Downloading: " + far + rate(now);
    }

    /** Over the last 5 s or more, in the megabytes that arrive on the storage; and how long the rest takes at that. */
    private String rate(DownloadService.Status now) {
        long time = SystemClock.elapsedRealtime();
        if (speedFromBytes < 0 || now.done() < speedFromBytes) {
            speedFromBytes = now.done();
            speedFrom = time;
            shownRate = 0;
        } else if (time - speedFrom >= 5000) {
            shownRate = (now.done() - speedFromBytes) * 1000 / (time - speedFrom);
            speedFromBytes = now.done();
            speedFrom = time;
        }
        if (shownRate < 100_000) return "";
        long minutes = (now.total() - now.done()) / shownRate / 60 + 1;
        return "\n" + shownRate / 1_000_000 + " MB/s, about " + (minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min") + " left";
    }

    private void add(LinearLayout pane, View control, int gap) {
        Ui.below(pane, control, gap);
        // (the button that begins it, below the row, is what most press)
        first = control;
    }
}
