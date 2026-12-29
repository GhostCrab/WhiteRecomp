// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Long work that goes on with the App out of sight and the screen off: a foreground service of the data sync type with a wake
 * lock, a notification of how far it is, and one thread that does one thing after the other. It runs in the Launcher's process,
 * whose pages read how far it is from a status that the subclass keeps; the Build alone has a process of its own (BuildService). What it does must be able to go on after being cut short
 * anywhere: Android may end it, and from Android 15 on it does after 6 hours.
 */
abstract class WorkService extends Service {
    private final String channel;
    private final int notification;
    private final String channelName;
    private final String title;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** The work has to end as soon as it can, and goes on another time. */
    volatile boolean stop;
    private PowerManager.WakeLock awake;
    private boolean over; // (nothing keeps the device awake for it any more)
    private String shownText;

    /**
     * @param channel the name of its kind of notification to Android; {@code channelName} is the one in Android's settings
     * @param notification its notification's number, no other's
     * @param title what is being done
     */
    WorkService(String channel, String channelName, int notification, String title) {
        this.channel = channel;
        this.channelName = channelName;
        this.notification = notification;
        this.title = title;
    }

    @Override
    public final IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (endedByAnUpdate()) UpdateInstaller.takeBack(this);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_LOW));
        awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WhiteRecomp:" + channel);
        awake.setReferenceCounted(false);
        keepAwake(true);
    }

    /** Whether Android putting a new App in place would cut this work short: an update that waits for the Player's answer is taken back. */
    boolean endedByAnUpdate() {
        return true;
    }

    /**
     * The processor stays on with the screen off, from the beginning until the service ends; the work may let it go while it only
     * waits. From any thread: the work's own can still ask for it when the service has ended.
     */
    final synchronized void keepAwake(boolean on) {
        if (on && !over && !awake.isHeld()) awake.acquire(6 * 60 * 60 * 1000L);
        if (!on && awake.isHeld()) awake.release();
    }

    /** Whether it waits for the Player to say something about a metered connection (Metered). */
    boolean asksAboutConnection() {
        return false;
    }

    private String line(int percent) {
        return asksAboutConnection() ? "Metered connection: open WhiteRecomp to answer." : text(percent);
    }

    /** Does {@code work} after what is being done already, and ends the service when nothing else was asked of it since. */
    final void perform(int startId, Runnable work) {
        worker.execute(() -> {
            work.run();
            stopSelf(startId);
        });
    }

    static int percent(long done, long total) {
        return total <= 0 ? 0 : (int) (done * 100 / total);
    }

    /** Brings the notification up to date when that changes what it says: this is called many times a second. */
    final void update(int percent) {
        String text = line(percent);
        if (text.equals(shownText)) return;
        shownText = text;
        show(percent);
    }

    /** What is being done, which may be another thing in another run. */
    String title() {
        return title;
    }

    /** What the notification says below its title. */
    String text(int percent) {
        return percent + " %";
    }

    /**
     * The notification of a foreground service, put up and brought up to date by the same call. From Android 13 on it stays out
     * of sight until the Player allows notifications, which the App asks for once, with the first download (DownloadPane).
     */
    final void show(int percent) {
        Notification.Builder n = plain();
        if (action() != null) n.addAction(action());
        startForeground(notification, n
                .setContentTitle(title())
                .setContentText(line(percent))
                .setProgress(100, percent, false)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
    }

    /** A notification of this kind, with nothing in it yet, that opens the App. */
    final Notification.Builder plain() {
        return new Notification.Builder(this, channel)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, LauncherActivity.class), PendingIntent.FLAG_IMMUTABLE));
    }

    /** A button on the notification; null for none. */
    Notification.Action action() {
        return null;
    }

    /** Android ended the work for its 6 hours, and it isn't over. */
    void timedOut() {}

    /** Android 15 and newer: the 6 hours such a service has are over. */
    @Override
    public final void onTimeout(int startId, int type) {
        stop = true;
        timedOut();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        stop = true;
        worker.shutdown();
        synchronized (this) {
            over = true;
            keepAwake(false);
        }
        super.onDestroy();
    }
}
