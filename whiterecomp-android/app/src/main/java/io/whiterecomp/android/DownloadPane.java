// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.StorageChoice;
import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Optional;

/**
 * The game's download: setup's Download step and, with the game there, its repair on Settings' Steam tab. It shows the choice of
 * cutscenes and a way to begin, how far a download is and a way to pause it, or what went wrong and a way to go on.
 */
final class DownloadPane {
    /** The Launcher's onRequestPermissionsResult needs nothing of the answer: the download runs either way. */
    private static final int NOTIFICATIONS = 3;

    private final Activity activity;
    private final DeviceStorage storage;
    private final Runnable changed;
    private Boolean cutscenes; // (null until the Player chose)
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

    /** Fills {@code pane}. Gives the control for the controller's focus. */
    View show(LinearLayout pane) {
        first = null;
        DownloadService.Status now = DownloadService.status();
        Optional<GameDownload> unfinished = GameDownload.unfinished(DownloadService.records(activity));
        GameFiles game = GameFiles.look(storage);
        boolean there = game.state() == GameFiles.State.THERE;
        if (now.running()) showRunning(pane, there);
        else if (unfinished.isPresent()) showUnfinished(pane, now, unfinished.get(), there);
        else showBeginning(pane, now, game, there);
        return first;
    }

    private void showBeginning(LinearLayout pane, DownloadService.Status now, GameFiles game, boolean there) {
        Ui.below(pane, Ui.heading(activity, there ? "Repair the game" : "Download the game"), 0);
        Ui.below(pane, Ui.body(activity, there ? "Checks every file against Steam's and downloads only what is damaged or missing."
                : "It goes on while you use other apps and with the screen off. You can pause it at any time. The game goes here: " + game.folder()), 6);
        if (!now.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, now.problem()), 8);
        if (!game.state().placed()) return;
        boolean with = cutscenes(game, there);
        if (!there || GameDownload.cutscenesLeftOut(Paths.get(game.folder()))) cutscenesRow(pane, with);
        if (asksForNotifications()) Ui.below(pane, Ui.body(activity, "Android asks next whether WhiteRecomp may send notifications. They show how far a download or a Build is, and when a Build is over."), 10);
        add(pane, Ui.control(activity, there ? 0 : R.drawable.ic_download, there ? "Check and repair" : "Download", there ? Ui.Kind.TONAL : Ui.Kind.PRIMARY, () -> {
            askForNotifications();
            DownloadService.begin(activity, with);
            changed.run();
        }), 14);
    }

    private void showUnfinished(LinearLayout pane, DownloadService.Status now, GameDownload download, boolean there) {
        Ui.below(pane, Ui.heading(activity, (there ? "The repair " : "The download ") + (now.problem().isEmpty() ? "is paused" : "stopped")), 0);
        if (!now.problem().isEmpty()) Ui.below(pane, Ui.warning(activity, now.problem()), 6);
        Ui.below(pane, Ui.body(activity, there ? "It goes on where it was." : "What is downloaded already stays."), 6);
        if (cutscenes == null) cutscenes = download.cutscenes();
        boolean with = cutscenes;
        cutscenesRow(pane, with);
        View goOn = Ui.control(activity, R.drawable.ic_download, "Continue", Ui.Kind.PRIMARY, () -> {
            if (with != download.cutscenes()) DownloadService.begin(activity, with);
            else DownloadService.goOn(activity);
            changed.run();
        });
        Ui.below(pane, goOn, 14);
        first = goOn;
    }

    private void showRunning(LinearLayout pane, boolean there) {
        Ui.below(pane, Ui.heading(activity, there ? "Checking and repairing the game" : "Downloading the game"), 0);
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

    // ---- cutscenes

    /** Unless the Player chose: as the last download had it; for a game put there by other means, whether any was left out; else whether there is room. */
    private boolean cutscenes(GameFiles game, boolean there) {
        if (cutscenes != null) return cutscenes;
        Optional<GameDownload> last = GameDownload.last(DownloadService.records(activity));
        if (there && last.isPresent()) return last.get().cutscenes();
        if (there) return !GameDownload.cutscenesLeftOut(Paths.get(game.folder()));
        StorageChoice.Room room = StorageChoice.room(storage, game.folder());
        return room == StorageChoice.Room.WITH_CUTSCENES || room == StorageChoice.Room.UNKNOWN;
    }

    private void cutscenesRow(LinearLayout pane, boolean with) {
        add(pane, Ui.row(activity, "Include cutscenes", "43 GB more to download. Without them the game goes on where a cutscene would be.", with ? "On" : "Off", () -> {
            cutscenes = !with;
            changed.run();
        }), 12);
    }

    private void add(LinearLayout pane, View control, int gap) {
        Ui.below(pane, control, gap);
        // (the button that begins it, below the row, is what most press)
        first = control;
    }

    // ---- notifications: asked for once, with the first download (the owner's decision, ticket 07)

    private File askedMark() {
        return new File(activity.getFilesDir(), "notifications-asked.txt");
    }

    private boolean asksForNotifications() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedMark().exists()
                && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
    }

    private void askForNotifications() {
        if (!asksForNotifications()) return;
        try {
            DeviceStorage.write(askedMark(), "The Player was asked whether WhiteRecomp may send notifications.\n");
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "that notifications were asked for can't be kept", e);
        }
        activity.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATIONS);
    }
}
