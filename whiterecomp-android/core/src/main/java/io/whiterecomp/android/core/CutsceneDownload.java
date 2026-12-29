// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.CutsceneConversion.Download;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Path;

/**
 * One original from Steam into the place of its stand-in, on a thread of its own, while CutsceneConversion makes another one smaller. It downloads,
 * checks and waits as the game's download does (DepotRounds, DepotPlan, DepotDownloader), and what is there of it already is used.
 *
 * <p>While anything is in the way ({@link CutsceneConversion.Device#busy}) nothing of it is written: each piece goes to the storage under the
 * same lock as every other change of the conversion's, since a move of the game's files counts them.
 */
final class CutsceneDownload {
    private final CutsceneConversion.Device device;
    private final SteamPort steam;
    private final SteamAccount account;
    private final Path game;
    private final Original file;
    private final long rest;
    private final Thread thread;
    private volatile Download far;
    private volatile boolean ended;
    private volatile Throwable wrong;

    /** @param rest how much is to be downloaded after this one, which the question about a metered connection counts too */
    CutsceneDownload(CutsceneConversion.Device device, SteamPort steam, SteamAccount account, Path game, Original file, long rest) {
        this.device = device;
        this.steam = steam;
        this.account = account;
        this.game = game;
        this.file = file;
        this.rest = rest;
        far = new Download(file, Stage.CONNECTING, 0, file.bytes());
        thread = new Thread(this::run, "cutscene-download");
        thread.start();
    }

    boolean alive() {
        return thread.isAlive();
    }

    Download far() {
        return far;
    }

    /** Once it is over: why the original isn't there; null when it is, or when it was only ended. A defect is thrown here. */
    IOException problem() {
        if (wrong instanceof Error) throw (Error) wrong;
        if (wrong instanceof RuntimeException) throw (RuntimeException) wrong;
        return wrong instanceof StoppedException ? null : (IOException) wrong;
    }

    /** Ends it, and returns once nothing of it is written any more. What it has stays. */
    void end() {
        ended = true;
        boolean interrupted = false;
        while (thread.isAlive()) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    private void run() {
        try {
            DepotDownloader.Device files = files();
            DepotRounds.run(files, (stage, done, total) -> far = new Download(file, stage, done, total), progress -> {
                if (files.stopped()) throw new StoppedException();
                if (files.gameRuns()) throw new DepotDownloader.GameRunsException();
                progress.at(Stage.CONNECTING, 0, 0);
                try (SteamPort.Connection connection = account.open(steam);
                        SteamPort.Depot depot = connection.depot(SteamAccount.APP, SteamAccount.DEPOT)) {
                    progress.at(Stage.CHECKING, 0, 0);
                    DepotPlan plan = DepotPlan.original(depot.files(), game, file, n -> {
                        if (files.stopped()) throw new StoppedException();
                    });
                    new DepotDownloader(depot, game, files, NOTHING, (done, total) -> progress.at(Stage.DOWNLOADING, done, total)).run(plan);
                }
            });
        } catch (Throwable e) { // (whoever waits for it says what went wrong)
            wrong = e;
        }
    }

    /** Nothing has to be remembered of it: one that has its place is whole. */
    private static final DepotPlan.Checked NOTHING = new DepotPlan.Checked() {
        @Override
        public boolean has(DepotFile file, Path there) {
            return false;
        }

        @Override
        public void add(DepotFile file, Path there) {}
    };

    /** The conversion's device, on which not only a game is in the way. */
    private DepotDownloader.Device files() {
        return new DepotDownloader.Device() {
            @Override
            public long freeBytes(Path folder) {
                return device.freeBytes(folder);
            }

            @Override
            public boolean gameRuns() {
                return device.busy() != null;
            }

            @Override
            public boolean unlessGameRuns(GameDownload.Change change) throws IOException {
                boolean[] made = {false};
                device.unlessBusy(() -> {
                    if (!game.equals(device.game())) throw new StoppedException(); // (moved meanwhile: it is begun anew in the new place)
                    change.make();
                    made[0] = true;
                });
                return made[0];
            }

            @Override
            public void write(GameDownload.Change change) throws IOException {
                if (!unlessGameRuns(change)) throw new DepotDownloader.GameRunsException();
            }

            @Override
            public boolean stopped() {
                return ended || device.stopped();
            }

            @Override
            public boolean mayDownload(long left) {
                return device.mayDownload(left + rest);
            }

            @Override
            public void changesBegin() throws IOException {
                CutsceneConversion.changesBegin(device);
            }

            @Override
            public void pause(long millis) {
                device.pause(millis);
            }

            @Override
            public void flush() throws IOException {
                device.flush();
            }
        };
    }
}
