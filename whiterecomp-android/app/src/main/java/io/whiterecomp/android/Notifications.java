// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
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
