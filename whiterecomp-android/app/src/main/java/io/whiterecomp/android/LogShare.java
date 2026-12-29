// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import io.whiterecomp.android.core.BadGame;
import io.whiterecomp.android.core.KeptLog;
import io.whiterecomp.android.core.LastGame;
import io.whiterecomp.android.core.LogReport;
import io.whiterecomp.android.core.LogText;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.function.Consumer;

/**
 * The logs, or one Build's, or the Randomizer's list, as one file for Android's share sheet, where the Player picks the app that gets it (the core's LogReport
 * says what is in it, and takes out what is private). Nothing else of the App shares a log. The file is made anew each time in the
 * App's cache, and SharedLog hands it to that app. Here too: the log of a game that ended badly is kept before the next one starts
 * (the core's BadGame).
 */
final class LogShare {
    private LogShare() {}

    private interface Text {
        String of(Context app) throws IOException;
    }

    /** @param problem told on Android's main thread what went wrong, in a sentence, when the share sheet can't open */
    static void share(Activity a, Consumer<String> problem) {
        share(a, SharedLog.LOGS, "WhiteRecomp's logs", "Share the logs", LogShare::report, problem);
    }

    /** One Build's alone; {@code problem} as above. */
    static void shareBuild(Activity a, Path log, Consumer<String> problem) {
        share(a, SharedLog.LOGS, "WhiteRecomp Build log", "Share the Build's log",
                app -> LogReport.ofBuild(new LogFile(log.toFile()), Steam.account(app), Updates.settings(app)), problem);
    }

    /** The Randomizer's list of what moved where, as it is; {@code problem} as above. */
    static void shareList(Activity a, String list, Consumer<String> problem) {
        share(a, SharedLog.RANDOMIZER, "WhiteRecomp randomizer list", "Share the list", app -> list, problem);
    }

    private static void share(Activity a, String name, String subject, String title, Text what, Consumer<String> problem) {
        Context app = a.getApplicationContext();
        new Thread(() -> {
            try {
                byte[] text = what.of(app).getBytes(StandardCharsets.UTF_8);
                File file = SharedLog.file(app, name);
                Files.createDirectories(file.getParentFile().toPath());
                Files.write(file.toPath(), text);
                a.runOnUiThread(() -> open(a, name, subject, title));
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "the logs can't be put together", e);
                a.runOnUiThread(() -> problem.accept("The file to share can't be written. Is the device's own storage full?"));
            }
        }, "share-logs").start();
    }

    private static void open(Activity a, String name, String subject, String title) {
        if (a.isFinishing() || a.isDestroyed()) return;
        Uri file = SharedLog.uri(a, name);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, file)
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(null, file)); // (the permission to read it goes with this one)
        a.startActivity(Intent.createChooser(send, title));
    }

    private static String report(Context c) throws IOException {
        String device = Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
        File lastBuild = BuildService.history(c).newestLog().map(Path::toFile).orElse(new File(c.getFilesDir(), "no Build yet"));
        return new LogReport(Updates.installedName(c), device, DeviceFacts.readiness(c, new DeviceStorage(c)), new LogFile(lastBuild),
                BadGame.kept(new BadGameFile(c)), Shaders.sentence(c) + ShaderFiles.packs(c), DeviceCutscenes.sentence(c), gameLog(c)).text(Steam.account(c), Updates.settings(c), Instant.now(), ZoneId.systemDefault());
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
        File shared = c.getExternalFilesDir(null);
        // (with shared storage away, a file that isn't there)
        return new LogFile(shared == null ? new File(LogReport.GAME_LOG) : KeptLog.gameLog(shared.toPath()).toFile());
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
        public String firstLine() {
            return DeviceStorage.firstLine(file);
        }

        @Override
        public void write(String text) throws IOException {
            DeviceStorage.write(file, text);
        }
    }
}
