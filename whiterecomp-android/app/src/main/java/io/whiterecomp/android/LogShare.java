// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import io.whiterecomp.android.core.BadGame;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.LogReport;
import io.whiterecomp.android.core.LogText;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.util.function.Consumer;

/**
 * The logs as one file for Android's share sheet, where the Player picks the app that gets it (the core's LogReport says what is in
 * it). The file is made anew each time in the App's cache, and SharedLog hands it to that app. Here too: the log of a game that
 * ended badly is kept before the next one starts (the core's BadGame).
 */
final class LogShare {
    private LogShare() {}

    /** @param problem told on Android's main thread what went wrong, in a sentence, when the share sheet can't open */
    static void share(Activity a, Consumer<String> problem) {
        Context app = a.getApplicationContext();
        new Thread(() -> {
            try {
                byte[] text = report(app).getBytes(StandardCharsets.UTF_8);
                File file = SharedLog.file(app);
                Files.createDirectories(file.getParentFile().toPath());
                Files.write(file.toPath(), text);
                a.runOnUiThread(() -> open(a));
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the logs can't be put together", e);
                a.runOnUiThread(() -> problem.accept("The file with the logs can't be written. Is the device's own storage full?"));
            }
        }, "share-logs").start();
    }

    private static void open(Activity a) {
        if (a.isFinishing() || a.isDestroyed()) return;
        Uri file = SharedLog.uri(a);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, file)
                .putExtra(Intent.EXTRA_SUBJECT, "WhiteRecomp's logs")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(null, file)); // (the permission to read it goes with this one)
        a.startActivity(Intent.createChooser(send, "Share the logs"));
    }

    private static String report(Context c) throws IOException {
        String version;
        try {
            version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException(e); // (the App itself: it can't be missing)
        }
        String device = Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
        return new LogReport(version, device, DeviceFacts.readiness(c, new DeviceStorage(c)), new LogFile(LogReport.lastBuildLog(c.getFilesDir().toPath()).toFile()),
                BadGame.kept(new BadGameFile(c)), gameLog(c)).text(Steam.account(c), Instant.now(), ZoneId.systemDefault());
    }

    /** Before the marks of the last game go, and before the next one writes its log over that one's. A failure never stops a game. */
    static void keepBadGame(Context c, LastGame.Traces traces, LastGame last) {
        try {
            BadGame.keep(traces, last, gameLog(c), new BadGameFile(c));
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the log of the game that ended badly can't be kept", e);
        }
    }

    private static LogText.File gameLog(Context c) {
        return new LogFile(new File(c.getExternalFilesDir(null), LogReport.GAME_LOG)); // (with shared storage away, a file that isn't there)
    }

    private record LogFile(File file) implements LogText.File {
        @Override
        public long writtenAt() {
            return file.isFile() ? file.lastModified() : -1;
        }

        @Override
        public long size() {
            return file.length();
        }

        @Override
        public byte[] read(long from, int most) throws IOException {
            if (!file.isFile()) return new byte[0];
            try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
                byte[] bytes = new byte[(int) Math.min(most, in.length() - from)];
                in.seek(from);
                in.readFully(bytes);
                return bytes;
            }
        }
    }

    private record BadGameFile(File file) implements BadGame.Store {
        BadGameFile(Context c) {
            this(new File(c.getFilesDir(), BadGame.PATH));
        }

        @Override
        public String read() {
            return DeviceStorage.text(file);
        }

        @Override
        public void write(String text) throws IOException {
            DeviceStorage.write(file, text);
        }
    }
}
