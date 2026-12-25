// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.FileObserver;
import android.util.Log;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.Save;
import java.io.File;

/**
 * The syncs that nobody waits for (SaveSync), all of them automatic ones, which the core refuses with the switch off. They run in the
 * Launcher's process: after a game, and when the game writes a save, which its own
 * process tells this one ({@link #watch}). With no connection it leaves a job with Android, which starts this service again once
 * there is one, also with the App closed; a restart of the device forgets the job, and the App syncs the next time it is opened.
 *
 * <p>No notification: Android lets a service work without one while its App is in sight, and for about a minute after.
 */
public final class SaveSyncService extends JobService {
    private static final int ONCE_ONLINE = 1;
    private static final long TRY_AGAIN_MILLIS = 60_000;
    /** (a job left with Android while the same one runs would end it) */
    private static volatile boolean jobRuns;

    static void start(Context context) {
        try {
            context.startService(new Intent(context, SaveSyncService.class));
        } catch (IllegalStateException e) { // (the App was out of sight already)
            onceOnline(context);
        }
    }

    /** Asked for again by the job itself, Android waits longer each time. */
    static void onceOnline(Context context) {
        if (jobRuns) return;
        context.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(ONCE_ONLINE, new ComponentName(context, SaveSyncService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(TRY_AGAIN_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build());
    }

    /**
     * For the game's process: tells the service of every save that is written from now on. Null when the sync is off; else to be
     * kept as long as the game runs, since Android forgets a watcher that nobody holds.
     */
    static FileObserver watch(Context context) {
        File shared = context.getExternalFilesDir(null);
        if (shared == null || !SaveSync.of(context).on() || SaveSync.of(context).paused()) return null;
        File saves = new File(shared, CloudSync.SAVES);
        if (!saves.isDirectory() && !saves.mkdirs()) { // (before the first game: only a folder that is there can be watched)
            Log.w(LauncherActivity.TAG, "the game's save folder can't be made");
            return null;
        }
        // (the Runtime writes a save beside the old one and renames it over that; without that option, it writes it in place)
        FileObserver watcher = new FileObserver(saves, FileObserver.MOVED_TO | FileObserver.CLOSE_WRITE) {
            @Override
            public void onEvent(int event, String name) {
                if (name != null && Save.isName(name)) start(context);
            }
        };
        watcher.startWatching();
        return watcher;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SaveSync.run(this, result -> stopSelf(startId));
        return START_NOT_STICKY;
    }

    @Override
    public boolean onStartJob(JobParameters job) {
        if (!SaveSync.of(this).due()) return false; // (done meanwhile, or switched off)
        jobRuns = true;
        SaveSync.run(this, result -> {
            jobRuns = false;
            jobFinished(job, result.state() == CloudSync.State.OFFLINE);
        });
        return true;
    }

    /** The connection is gone again, or Android needs the device for something else: another time. */
    @Override
    public boolean onStopJob(JobParameters job) {
        jobRuns = false;
        return true;
    }
}
