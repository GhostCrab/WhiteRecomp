// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.NotificationQuestion;
import java.io.File;
import java.io.IOException;

/** Android's question whether the App may send notifications, put once (the core's NotificationQuestion). Nothing waits for the answer. */
final class Notifications {
    private static final int REQUEST = 3; // (no onRequestPermissionsResult needs the answer)

    private Notifications() {}

    private static File askedMark(Context c) {
        return new File(c.getFilesDir(), "notifications-asked.txt");
    }

    /** Whether {@link #ask} would bring up the question now. */
    static boolean due(Context c) {
        return NotificationQuestion.asks(Build.VERSION.SDK_INT, askedMark(c).exists(),
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
    }

    /**
     * Tells of something that is over, in a kind of notification that makes itself heard, which a service's progress doesn't
     * (WorkService). Without a word where the Player doesn't allow notifications.
     *
     * @param notice its number, no other's
     * @param channel its kind's name to Android; {@code channelName} is the one in Android's settings
     * @param page what pressing it opens
     */
    static void tell(Context c, int notice, String channel, String channelName, String title, String text, LauncherPage page) {
        Log.i(LauncherActivity.TAG, "notification: " + title + ": " + text);
        NotificationManager notifications = c.getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT));
        notifications.notify(notice, new Notification.Builder(c, channel)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(PendingIntent.getActivity(c, notice, LauncherActivity.at(c, page), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build());
    }

    /** At a press of the Player's alone (NotificationQuestion). */
    static void ask(Activity a) {
        if (!due(a)) return;
        try {
            DeviceStorage.write(askedMark(a), "The Player was asked whether WhiteRecomp may send notifications.\n");
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "that notifications were asked for can't be kept", e);
        }
        a.requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQUEST);
    }
}
