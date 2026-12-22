// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.content.Context;
import java.util.List;

/**
 * Whether the game runs, seen from the Launcher's process. The ":game" process lives exactly as long as the game's
 * Activity: the Runtime ends it when the game ends, and GameActivity does where no Runtime was loaded. Android shows
 * an app the processes of that app alone.
 */
final class GameProcess {
    private GameProcess() {}

    static String name(Context context) {
        return context.getPackageName() + ":game";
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
