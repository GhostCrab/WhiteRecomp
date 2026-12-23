// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.LogReport;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Optional;

/** The core's view of what the last game left: its marks, Android's record of its process, and the Runtime's ff13.log. */
final class GameTraces implements LastGame.Traces {
    private final Context context;
    private final File log;

    /** @param shared the App's folder on shared storage; null when Android can't give it now */
    GameTraces(Context context, File shared) {
        this.context = context;
        log = shared == null ? null : new File(shared, LogReport.GAME_LOG);
    }

    @Override
    public String marks() {
        return new GameRunFile(context.getFilesDir()).read();
    }

    @Override
    public boolean gameRuns() {
        return GameProcess.running(context);
    }

    @Override
    public boolean androidKeepsRecords() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    }

    @Override
    public Optional<LastGame.AndroidsRecord> androidsRecord(int pid) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Optional.empty();
        }
        // (newest first; the number may have belonged to another of the App's processes since)
        String game = GameProcess.name(context);
        for (ApplicationExitInfo ended : context.getSystemService(ActivityManager.class)
                .getHistoricalProcessExitReasons(context.getPackageName(), pid, 0)) {
            if (game.equals(ended.getProcessName())) {
                return Optional.of(new LastGame.AndroidsRecord(ended.getReason(), ended.getStatus(), ended.getTimestamp()));
            }
        }
        return Optional.empty();
    }

    @Override
    public long logWrittenAt() {
        return log != null && log.isFile() ? log.lastModified() : -1;
    }

    @Override
    public byte[] logEnd(int most) {
        try (RandomAccessFile in = new RandomAccessFile(log, "r")) {
            byte[] end = new byte[(int) Math.min(most, in.length())];
            in.seek(in.length() - end.length);
            in.readFully(end);
            return end;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's log can't be read", e);
            return new byte[0];
        }
    }
}
