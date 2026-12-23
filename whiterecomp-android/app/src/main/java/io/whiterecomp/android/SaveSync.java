// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.system.ErrnoException;
import android.system.Os;
import android.system.StructStat;
import android.util.Log;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.CloudSync.Result;
import io.whiterecomp.android.core.Conflict.Answer;
import io.whiterecomp.android.core.SaveBackups;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The App's one CloudSync, in the Launcher's process, and the thread it works on. Every sync goes through {@link #run}: before a
 * game (LauncherActivity), once it has ended, when it writes a save and when the device is online again (SaveSyncService), and
 * "Sync now" (SaveSyncSection). What the Player decides about a Conflict goes through {@link #settle}. Whether there is any is the core's
 * decision, which refuses all of them until the Player has switched the sync on.
 */
final class SaveSync {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> new Thread(work, "save-sync"));
    private static CloudSync sync;
    /** How many syncs are under way or wait for their turn. */
    private static int asked;
    /** The last one's; null when there was none since the App was opened. */
    private static Result last;

    private SaveSync() {}

    /** Also in the game's process, but only to ask whether it is on. */
    static synchronized CloudSync of(Context context) {
        if (sync == null) sync = new CloudSync(new Device(context.getApplicationContext()), new RecordFile(context), Steam.port(context), Steam.account(context));
        return sync;
    }

    static synchronized boolean running() {
        return asked > 0;
    }

    static synchronized Result last() {
        return last;
    }

    /** @param done told how it ended, on the thread of the syncs. One that found no connection is done again by itself once there is one */
    static void run(Context context, Consumer<Result> done) {
        work(context, CloudSync::sync, result -> {
            if (result.state() == CloudSync.State.OFFLINE) SaveSyncService.onceOnline(context);
            done.accept(result);
        });
    }

    /** @param done told how it ended, on the thread of the syncs */
    static void settle(Context context, List<Answer> answers, Consumer<Result> done) {
        work(context, sync -> sync.settle(answers), done);
    }

    private static void work(Context context, Function<CloudSync, Result> work, Consumer<Result> done) {
        CloudSync sync = of(context);
        synchronized (SaveSync.class) {
            asked++;
        }
        WORKER.execute(() -> {
            Result result = new Result(CloudSync.State.FAILED, 0, 0, Collections.emptyList(), 0, 0, "Something went wrong in the sync. Try again.");
            try {
                result = work.apply(sync);
                Log.i(LauncherActivity.TAG, "save sync: " + result.state() + ": " + result.text());
            } catch (RuntimeException e) { // (a defect must not leave Play waiting, or the page saying that it runs)
                Log.e(LauncherActivity.TAG, "save sync", e);
            } finally {
                synchronized (SaveSync.class) {
                    asked--;
                    if (result.state() != CloudSync.State.OFF) last = result;
                }
                done.accept(result);
            }
        });
    }

    static boolean online(Context context) {
        ConnectivityManager network = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities now = network.getNetworkCapabilities(network.getActiveNetwork());
        // (validated: Android has reached the internet over it, so not a Wi-Fi that leads nowhere)
        return now != null && now.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && now.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private record Device(Context context) implements CloudSync.Device {
        @Override
        public Path appFolder() {
            File folder = context.getExternalFilesDir(null);
            return folder == null ? null : folder.toPath();
        }

        @Override
        public boolean gameRuns() {
            return GameProcess.running(context);
        }

        @Override
        public boolean online() {
            return SaveSync.online(context);
        }

        @Override
        public long now() {
            return System.currentTimeMillis();
        }

        /** Where the Runtime has it, whichever user of the device this is (docs/upstream-touchpoints.md, "Shared save folder"). */
        @Override
        public Path sharedSaves() {
            return Paths.get("/storage/emulated/0/WhiteRecomp Saves");
        }

        @Override
        public SaveBackups.Lasting lastingBackups() {
            return BackupsFolder.of(context);
        }

        @Override
        public long arrivedAt(Path file) throws IOException {
            try {
                StructStat s = Os.stat(file.toString());
                return Math.max(s.st_mtime, s.st_ctime) * 1000;
            } catch (ErrnoException e) {
                throw new IOException(e);
            }
        }
    }

    /** {@code files/save-sync.txt}, in the App's private folder: it has the Steam account's name in it. */
    private static final class RecordFile implements CloudSync.Records {
        private final File file;

        RecordFile(Context context) {
            file = new File(context.getFilesDir(), "save-sync.txt");
        }

        @Override
        public String read() {
            return DeviceStorage.text(file);
        }

        @Override
        public void write(String text) throws IOException {
            DeviceStorage.write(file, text);
        }
    }
}
