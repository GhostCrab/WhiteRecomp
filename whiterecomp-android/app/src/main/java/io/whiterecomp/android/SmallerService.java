// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.GameLibrary;
import java.io.File;
import java.util.List;

/**
 * The game's library in the mode that makes cutscenes smaller (game-hooks/smaller.c), in a process of its own, ":cutscenes": a service with a
 * notification and no Activity, so that nothing is seen, and it goes on with the App out of sight and the screen off. It does what the
 * request {@link #request} says and ends with its process; how far it is stands in the request's status file. Never a game: a library
 * without the hook starts nothing.
 */
public final class SmallerService extends WorkService {
    private static final long LOOK_MILLIS = 1000;

    public SmallerService() {
        super("cutscenes", "Making cutscenes smaller", 15, "Making cutscenes smaller");
    }

    private static File folder(Context c) {
        return new File(c.getFilesDir(), "cutscenes");
    }

    /** What has to be made: written by who starts this, and taken by the hook. */
    static File request(Context c) {
        return new File(folder(c), "request.txt");
    }

    /** Where the request says that the status goes: the notification reads it there. */
    static File status(Context c) {
        return new File(folder(c), "status.txt");
    }

    static int pidOf(Context c) {
        String name = c.getPackageName() + ":cutscenes";
        List<ActivityManager.RunningAppProcessInfo> processes = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (processes == null) return 0;
        for (ActivityManager.RunningAppProcessInfo p : processes) {
            if (p.processName.equals(name)) return p.pid;
        }
        return 0;
    }

    /** Begins with the request that waits. Android allows it only while the App is in front, or runs another such service. */
    static void run(Context c) {
        c.startForegroundService(new Intent(c, SmallerService.class));
    }

    /** Ends it where it is: that costs the cutscene in work, and nothing half made has a whole one's name. */
    static void end(Context c) {
        int pid = pidOf(c);
        if (pid != 0) Process.killProcess(pid);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        perform(startId, this::make);
        return START_NOT_STICKY; // (the library ends the process, and Android isn't to begin again by itself)
    }

    private void make() {
        String library = GameLibrary.find(new AppFolder(getFilesDir())).orElse(null);
        String why = library == null ? "no Build" : start(library, request(this).getPath());
        if (why != null) {
            Log.w(LauncherActivity.TAG, "cutscenes: nothing is made: " + why);
            return;
        }
        while (!stop) { // (until the library ends the process)
            SystemClock.sleep(LOOK_MILLIS);
            update(percentOf(DeviceStorage.text(status(this))));
        }
        Process.killProcess(Process.myPid()); // (Android's 6 hours are over)
    }

    /** Of the cutscene in work. */
    private static int percentOf(String status) {
        long frame = 0;
        long frames = 0;
        for (String line : status.split("\n")) {
            if (line.startsWith("frame=")) frame = Long.parseLong(line.substring(6));
            if (line.startsWith("frames=")) frames = Long.parseLong(line.substring(7));
        }
        return percent(frame, frames);
    }

    static {
        System.loadLibrary("gameloader");
    }

    /** The stub loader's (game_loader.c): loads the game library and hands it the request. Null when it has begun, else why not. */
    private static native String start(String library, String request);
}
