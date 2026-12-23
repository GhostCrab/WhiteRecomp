// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import io.whiterecomp.android.core.GameMove;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Moves the game's files (the core's GameMove) as a foreground service, so that it goes on with the App out of sight and the
 * screen off: 62 GB onto an SD card take an hour or more. It runs in the Launcher's process, which reads how far it is from
 * {@link #status}. Whatever ends it, the move's record stays. The Launcher continues it the next time it is in front; after a
 * problem that it showed (a card that is out, no room left) the Player does, or an App started afresh.
 */
public final class MoveService extends Service {
    private static final String CHANNEL = "move";
    private static final String CANCEL = "cancel";
    private static final int NOTIFICATION = 2;

    /**
     * @param running the files are being moved, or a move is being taken back
     * @param problem why the last run ended without having moved everything; empty when nothing is wrong
     */
    record Status(boolean running, long done, long total, String problem) {
        int percent() {
            return total <= 0 ? 0 : (int) (done * 100 / total);
        }
    }

    private static final Status IDLE = new Status(false, 0, 0, "");
    private static volatile Status status = IDLE;

    static Status status() {
        return status;
    }

    /** Starts the move whose record GameMove.begin left, or goes on with it. */
    static void run(Context context) {
        status = new Status(true, 0, 0, "");
        context.startForegroundService(new Intent(context, MoveService.class));
    }

    /** Ends the move and takes it back (GameMove.cancel says what that means after the switch). */
    static void cancel(Context context) {
        status = new Status(true, 0, 0, "");
        context.startForegroundService(new Intent(context, MoveService.class).setAction(CANCEL));
    }

    /** Whether the game's folder may be getting its new name right now: a game started then would lose it. */
    static boolean renames(Context context) {
        if (!status.running()) return false;
        try {
            return GameMove.unfinished(new MoveRecord(context)).map(GameMove::renames).orElse(false);
        } catch (IOException e) {
            return false;
        }
    }

    /** Goes on with a move that was cut short, unless something is wrong with it that the Player was told about. True when it did. */
    static boolean continueUnfinished(Context context) {
        if (status.running() || !status.problem().isEmpty()) return false;
        try {
            if (!GameMove.unfinished(new MoveRecord(context)).isPresent()) return false;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the move's record can't be read", e);
            return false;
        }
        run(context);
        return true;
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean stop;
    private volatile boolean cancelling;
    private PowerManager.WakeLock awake;
    private int shownPercent = -1;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Moving the game", NotificationManager.IMPORTANCE_LOW));
        awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WhiteRecomp:move");
        awake.setReferenceCounted(false);
        awake.acquire(6 * 60 * 60 * 1000L); // (released when the service ends)
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        boolean cancel = intent != null && CANCEL.equals(intent.getAction());
        cancelling = cancel;
        stop = cancel; // (ends the run before it in the queue; a new one starts only when none runs)
        worker.execute(() -> {
            Status ended = perform(cancel);
            if (cancel || !cancelling) status = ended; // (else it still runs, for the Player: the way back comes next)
            Log.i(LauncherActivity.TAG, "the game's move: " + ended);
            stopSelf(startId);
        });
        return START_NOT_STICKY;
    }

    private Status perform(boolean cancel) {
        MoveDevice device = new MoveDevice(this, () -> stop);
        try {
            if (cancel) {
                GameMove.cancel(device);
                return IDLE;
            }
            GameMove.Outcome outcome = GameMove.run(device, this::copied);
            Log.i(LauncherActivity.TAG, "the game's move ended: " + outcome);
            return IDLE;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's move ended", e);
            return new Status(false, status.done(), status.total(), problem(e));
        }
    }

    /** The core's own sentences as they are; what Android says about a file only makes sense with a word about it. */
    private static String problem(IOException e) {
        String text = String.valueOf(e.getMessage());
        return e.getClass() == IOException.class && text.endsWith(".") ? text : "A file couldn't be copied: " + text;
    }

    private void copied(long done, long total) {
        Status now = new Status(true, done, total, "");
        status = now;
        if (now.percent() != shownPercent && !stop) {
            shownPercent = now.percent();
            show(shownPercent);
        }
    }

    /**
     * The notification of a foreground service, put up and brought up to date by the same call. From Android 13 on it stays out
     * of sight until the Player allows notifications, which the App first asks for with the download (ticket 17).
     */
    private void show(int percent) {
        startForeground(NOTIFICATION, notification(percent), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
    }

    private Notification notification(int percent) {
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("Moving FINAL FANTASY XIII")
                .setContentText(percent + " %")
                .setProgress(100, percent, false)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, LauncherActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
    }

    /** Android 15 and newer: the 6 hours such a service has are over. The record stays, and opening the App goes on. */
    @Override
    public void onTimeout(int startId, int type) {
        stop = true;
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stop = true;
        worker.shutdown();
        awake.release();
        super.onDestroy();
    }
}
