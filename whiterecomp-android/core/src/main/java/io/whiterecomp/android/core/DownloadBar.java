// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.GameDownload.Far;
import io.whiterecomp.android.core.GameDownload.Stage;
import java.util.Optional;

/**
 * What the bar at the top of the Launcher says of the game's download, while one isn't over: the whole of it, whatever part is under way.
 *
 * @param what what is being fetched, or why nothing is
 * @param figures how much is there and how long the rest takes; empty before that is known
 * @param far null before that is known
 */
public record DownloadBar(String what, String figures, Far far) {
    /**
     * The download as it is now.
     *
     * @param stage null until there is something to say; {@code done} and {@code total} are what it says while DOWNLOADING
     * @param problem why the last run ended too early; empty when nothing is wrong
     */
    public record Run(boolean running, Stage stage, long done, long total, String problem) {}

    /** The pages that have it: Home, and setup after its Download step, which shows the same itself. */
    public static boolean isOn(LauncherPage.Kind page, SetupFlow.Step step) {
        return page == LauncherPage.Kind.HOME || page == LauncherPage.Kind.SETUP && step.compareTo(SetupFlow.Step.DOWNLOAD) > 0;
    }

    /** Empty when there is none, or it is over. */
    public static Optional<DownloadBar> of(GameDownload.Records records, Run run, DownloadSpeed speed) {
        if (!GameDownload.unfinished(records).isPresent()) return Optional.empty();
        boolean loads = run.running() && run.stage() == Stage.DOWNLOADING;
        Far far = loads ? new Far(run.done(), run.total()) : GameDownload.far(records).orElse(null);
        String what = what(run, GameDownload.onlyCutscenesLeft(records) ? "the cutscenes" : "the game");
        if (far == null || far.total() <= 0) return Optional.of(new DownloadBar(what, "", null));
        String left = loads && far.done() < far.total() ? speed.left(far.total() - far.done()) : "";
        String figures = StorageChoice.size(far.done()) + " of " + StorageChoice.size(far.total()) + ", " + far.done() * 100 / far.total() + " %" + (left.isEmpty() ? "" : ", " + left);
        return Optional.of(new DownloadBar(what, figures, far));
    }

    private static String what(Run run, String files) {
        String download = "The download of " + files;
        if (!run.running()) return download + (run.problem().isEmpty() ? " is paused" : " stopped: " + run.problem());
        String now = "Downloading " + files;
        if (run.stage() == null) return now + ": connecting to Steam";
        switch (run.stage()) {
            case DELETING: return "Deleting cutscenes";
            case CONNECTING: return now + ": connecting to Steam";
            case CHECKING: return now + ": checking what is here";
            case WAITING: return download + " waits: Steam can't be reached now";
            case GAME_RUNS: return download + " waits until the game has ended";
            case METERED: return download + " waits for your answer: this connection is metered";
            default: return run.done() < run.total() ? now : now + ": finishing";
        }
    }
}
