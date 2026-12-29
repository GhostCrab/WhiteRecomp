// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.GameDownload.Progress;
import io.whiterecomp.android.core.GameDownload.Stage;
import io.whiterecomp.android.core.steam.SteamException;
import java.io.IOException;

/**
 * What a download from Steam waits for, whatever it downloads (GameDownload, CutsceneDownload): it is done in rounds, each of which connects,
 * plans what is left and downloads that. A round that a running game, a metered connection or a lost one ends is followed by another
 * once that is over, and meanwhile no connection is open.
 */
final class DepotRounds {
    interface Round {
        void run(Progress progress) throws IOException;
    }

    static final long RETRY_MILLIS = 30_000;
    /** How often in a row it is tried again without a single new byte. */
    static final int ROUNDS = 40;

    private DepotRounds() {}

    static void run(DepotDownloader.Device device, Progress progress, Round one) throws IOException {
        long[] most = {-1};
        for (int round = 1; ; round++) {
            long before = most[0];
            try {
                one.run((stage, done, total) -> {
                    if (stage == Stage.DOWNLOADING) {
                        synchronized (most) {
                            most[0] = Math.max(most[0], done);
                        }
                    }
                    progress.at(stage, done, total);
                });
                return;
            } catch (DepotDownloader.GameRunsException e) {
                waitForTheGamesEnd(device, progress); // (with no connection open: a game can take hours)
                round = 0;
            } catch (DepotDownloader.MeteredException e) { // (it asks with no connection open, like the wait for a game's end)
                while (!device.mayDownload(e.left)) {
                    progress.at(Stage.METERED, 0, e.left);
                    DepotDownloader.waitFor(device, 1000);
                }
                round = 0;
            } catch (SteamException e) {
                if (e.kind() != SteamException.Kind.NO_CONNECTION) throw e;
                if (most[0] > before && before >= 0) round = 1;
                if (round == ROUNDS) throw e;
                progress.at(Stage.WAITING, 0, 0);
                DepotDownloader.waitFor(device, RETRY_MILLIS);
            }
        }
    }

    static void waitForTheGamesEnd(DepotDownloader.Device device, Progress progress) throws IOException {
        progress.at(Stage.GAME_RUNS, 0, 0);
        while (device.gameRuns()) DepotDownloader.waitFor(device, 1000);
    }
}
