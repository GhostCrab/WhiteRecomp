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
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.SaveBackups;
import io.whiterecomp.android.core.SaveState;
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
 * game (LauncherActivity), once it has ended, when it writes a save and when the device is online again (SaveSyncService). The core
 * refuses all of those until the Player has switched the automatic sync on; a yes to setup's question does, and has one run at once (SavesInSetupPart). The others are the Player's own, from the Saves tab alone, whatever
 * the switch says: opening it ({@link #look}), its buttons ({@link #now}, {@link #send}, {@link #get}), and what they decide about a Conflict
 * ({@link #settle}, also asked before a game and in setup).
 */
final class SaveSync {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> new Thread(work, "save-sync"));
    private static CloudSync sync;
    /** How many syncs are under way or wait for their turn, a look among them. */
    private static int asked;
    /** How many of these are more than a look. */
    private static int moving;
    /** The last one's that wasn't a look; null when there was none since the App was opened. */
    private static Result last;
    /** That of a look after it; null when there was none. */
    private static Result look;
    private static Runnable onEnd;

    private SaveSync() {}

    /** Also in the game's process, but only to ask whether it is on. */
    static synchronized CloudSync of(Context context) {
        if (sync == null) sync = new CloudSync(new Device(context.getApplicationContext()), new RecordFile(context), Steam.port(context), Steam.account(context));
        return sync;
    }

    static synchronized boolean running() {
        return asked > 0;
    }

    /** Whether one is under way or waits for its turn that is more than a look. */
    static synchronized boolean moves() {
        return moving > 0;
    }

    /** How the last one went that wasn't a look; null when there was none since the App was opened. */
    static synchronized Result last() {
        return last;
    }

    /** What the Player reads while one runs. */
    static synchronized String doing() {
        return moving > 0 ? "Syncing\u2026" : "Asking Steam for its list\u2026";
    }

    /** What came of the last ones, for the Player; empty when there is nothing to say. */
    static synchronized String said() {
        String said = look == null || look.state() == CloudSync.State.DONE ? "" : look.text();
        // (that Steam couldn't be reached then says nothing once it was asked again)
        return last == null || look != null && last.state() == CloudSync.State.OFFLINE ? said : (said + " " + last.text()).trim();
    }

    /** @param then called on the thread of the syncs whenever one is over; null for nobody */
    static synchronized void onEnd(Runnable then) {
        onEnd = then;
    }

    /**
     * The automatic one.
     *
     * @param done told how it ended, on the thread of the syncs. One that found no connection is done again by itself once there is one
     */
    static void run(Context context, Consumer<Result> done) {
        work(context, false, CloudSync::sync, result -> {
            if (result.state() == CloudSync.State.OFFLINE) SaveSyncService.onceOnline(context);
            done.accept(result);
        });
    }

    /** The Player pressed "Sync now". Only with the automatic one on is it made up for once there is a connection. */
    static void now(Context context, Consumer<Result> done) {
        work(context, false, CloudSync::syncNow, result -> {
            if (result.state() == CloudSync.State.OFFLINE && of(context).on()) SaveSyncService.onceOnline(context);
            done.accept(result);
        });
    }

    /** The Player opened the Saves tab. Not when something is under way, which asks Steam too. */
    static void look(Context context) {
        if (Steam.account(context).signedIn() && !running()) work(context, true, CloudSync::look, result -> {});
    }

    static void send(Context context, SaveState shown) {
        work(context, false, sync -> sync.send(shown), result -> {});
    }

    static void get(Context context, SaveState shown) {
        work(context, false, sync -> sync.get(shown), result -> {});
    }

    /** @param done told how it ended, on the thread of the syncs */
    static void settle(Context context, List<Answer> answers, Consumer<Result> done) {
        work(context, false, sync -> sync.settle(answers), done);
    }

    private static void work(Context context, boolean looks, Function<CloudSync, Result> work, Consumer<Result> done) {
        CloudSync sync = of(context);
        synchronized (SaveSync.class) {
            asked++;
            if (!looks) moving++;
        }
        WORKER.execute(() -> {
            Result result = new Result(CloudSync.State.FAILED, 0, 0, Collections.emptyList(), 0, 0, "Something went wrong in the sync. Try again.");
            try {
                result = work.apply(sync);
                Log.i(LauncherActivity.TAG, looks ? "look at Steam's saves: " + result.state() : "save sync: " + result.state() + ": " + result.text());
            } catch (RuntimeException e) { // (a defect must not leave Play waiting, or the page saying that it runs)
                Log.e(LauncherActivity.TAG, "save sync", e);
            } finally {
                Runnable then;
                synchronized (SaveSync.class) {
                    asked--;
                    if (!looks) moving--;
                    if (looks) {
                        look = result;
                    } else if (result.state() != CloudSync.State.OFF) {
                        last = result;
                        look = null;
                    }
                    then = onEnd;
                }
                done.accept(result);
                if (then != null) then.run();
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
        public boolean randomized() {
            return RandomizerMod.isOn(DeviceMods.store(context));
        }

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
