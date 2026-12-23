// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.content.Context;
import android.os.SystemClock;
import io.whiterecomp.android.core.GameDownload;
import java.io.IOException;
import java.util.List;

/**
 * Whether the game runs, seen from the Launcher's process, and whether the App is in front. The ":game" process lives exactly as long as the game's
 * Activity: the Runtime ends it when the game ends, and GameActivity does where no Runtime was loaded. Android shows
 * an app the processes of that app alone, and a new one only after a moment. In between only {@link #starts} tells the download
 * of the game's files, in the same process as the Launcher, that a game is on its way ({@link #unlessRuns}).
 */
final class GameProcess {
    private static final long STARTING_MILLIS = 10_000;
    private static long startedAt = -STARTING_MILLIS; // (by the time since the device started)

    private GameProcess() {}

    /** Play starts a game: from when this returns, nothing that asks {@link #unlessRuns} is done. */
    static synchronized void starts() {
        startedAt = SystemClock.elapsedRealtime();
    }

    /** It doesn't after all. */
    static synchronized void startsNot() {
        startedAt = -STARTING_MILLIS;
    }

    static synchronized boolean runsOrStarts(Context context) {
        return SystemClock.elapsedRealtime() - startedAt < STARTING_MILLIS || running(context);
    }

    /** Makes a change that a game must not see, and gives true; false when one runs or is about to. Play waits for it, so it has to be over in a moment. */
    static synchronized boolean unlessRuns(Context context, GameDownload.Change change) throws IOException {
        if (runsOrStarts(context)) return false;
        change.make();
        return true;
    }

    static String name(Context context) {
        return context.getPackageName() + ":game";
    }

    /** Whether the Launcher or the game is what the Player sees now, from any process of the App's. Not with the screen off. */
    static boolean appInFront(Context context) {
        List<ActivityManager.RunningAppProcessInfo> processes = context.getSystemService(ActivityManager.class).getRunningAppProcesses();
        // (one that only has a service with a notification is less important than one with a page in front)
        return processes != null && processes.stream().anyMatch(p -> p.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND);
    }

    static boolean running(Context context) {
        List<ActivityManager.RunningAppProcessInfo> processes =
                context.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (processes == null) {
            return false;
        }
        String name = name(context);
        return processes.stream().anyMatch(p -> p.processName.equals(name));
    }
}
