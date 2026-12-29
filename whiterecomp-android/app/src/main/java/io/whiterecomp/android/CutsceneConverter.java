// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.CutsceneConversion;
import io.whiterecomp.android.core.CutscenesPage;
import io.whiterecomp.android.core.SmallerLevel;
import io.whiterecomp.android.core.SmallerStatus;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The process ":cutscenes", in which the game's library makes one cutscene smaller (SmallerService), seen from the Launcher's: started with a
 * request (game-hooks/smaller.c), watched by its status file, and ended.
 */
final class CutsceneConverter implements CutsceneConversion.Converter {
    /** How long a process may take to show. */
    private static final long START_MILLIS = 30_000;
    /** How long one that is ended may take to be gone. */
    private static final long END_MILLIS = 3000;

    private final Context context;

    CutsceneConverter(Context context) {
        this.context = context;
    }

    /** Whether there is such a process now: it reads the game's files and writes beside them. */
    static boolean works(Context c) {
        return SmallerService.pidOf(c) != 0;
    }

    /** Ends the process where it is; one that is only starting finds no request, and ends by itself. */
    static void end(Context c) {
        try {
            Files.deleteIfExists(SmallerService.request(c).toPath()); // (first: whoever has taken it is there to be ended)
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "cutscenes: the request can't be taken back", e);
        }
        SmallerService.end(c);
    }

    static void endAndWait(Context c) {
        end(c);
        for (long from = SystemClock.elapsedRealtime(); works(c) && SystemClock.elapsedRealtime() - from < END_MILLIS; ) SystemClock.sleep(20);
    }

    @Override
    public String whyNot() {
        return DeviceCutscenes.libraryMakesSmaller(context) ? null : CutscenesPage.NEEDS_BUILD;
    }

    @Override
    public CutsceneConversion.Session start(Path game, Path original, long place, Path to, SmallerLevel level) throws IOException {
        endAndWait(context); // (also one that an App before this one left running)
        File request = SmallerService.request(context);
        File status = SmallerService.status(context);
        Files.createDirectories(request.getParentFile().toPath());
        Files.deleteIfExists(status.toPath());
        DeviceStorage.write(request, "game=" + game + "\nfrom=" + original + "\nmake=" + place + " " + to + "\nstatus=" + status + "\nlog="
                + new File(request.getParentFile(), "log.txt") + "\n" + level.request);
        try {
            SmallerService.run(context, ConversionService.line(), ConversionService.percent());
        } catch (IllegalStateException e) { // (Android starts such a service only for an App in front, or beside another one of its own)
            Log.w(LauncherActivity.TAG, "cutscenes: the converter can't be started now", e);
            end(context);
            return null;
        }
        return new Session(status);
    }

    private final class Session implements CutsceneConversion.Session {
        private final File status;
        private final long started = SystemClock.elapsedRealtime();
        private boolean seen;

        Session(File status) {
            this.status = status;
        }

        @Override
        public SmallerStatus status() {
            return SmallerStatus.parse(DeviceStorage.text(status));
        }

        @Override
        public boolean alive() {
            boolean there = works(context);
            seen |= there;
            // (one that was there and gone between two looks has left its status)
            return there || !seen && !status.isFile() && SystemClock.elapsedRealtime() - started < START_MILLIS;
        }

        @Override
        public void kill() {
            endAndWait(context);
        }
    }
}
