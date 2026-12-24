// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.fetch.HttpPort;
import io.whiterecomp.android.core.fetch.ReleaseSource;
import io.whiterecomp.android.core.files.Folders;
import io.whiterecomp.android.core.update.AppRelease;
import io.whiterecomp.android.core.update.AppVersion;
import io.whiterecomp.android.core.update.UpdateCheck;
import io.whiterecomp.android.core.update.UpdateSettings;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * What the Launcher's process knows of a newer App: whether the fork's releases have one (the core's UpdateCheck), and how far it
 * is on its way here (UpdateService downloads it, UpdateInstaller hands it to Android). Settings' Updates tab shows it (UpdatesPane),
 * and Home leads there while there is one.
 */
final class Updates {
    enum Stage {
        /** Nothing is going on. */
        IDLE,
        CHECKING,
        DOWNLOADING,
        /** The file is here, checked, and waits for the Player. */
        DOWNLOADED,
        /** Android has it, and asks the Player or puts it in place. */
        INSTALLING
    }

    /**
     * @param checked GitHub has answered since the App was started
     * @param found the newer App; null when none is known of
     * @param done the bytes that are here, while it is downloaded
     * @param problem what went wrong last; empty when nothing did
     */
    record Status(Stage stage, boolean checked, UpdateCheck.Update found, long done, String problem) {
        Status at(Stage now) {
            return new Status(now, checked, found, 0, "");
        }

        Status failed(Stage now, String why) {
            return new Status(now, checked, found, 0, why);
        }

        Status downloaded(long bytes) {
            return new Status(Stage.DOWNLOADING, checked, found, bytes, "");
        }
    }

    private static final long ANEW_AFTER = 6 * 60 * 60 * 1000L;

    private static volatile Status status = new Status(Stage.IDLE, false, null, 0, "");
    private static long checkedAt = -ANEW_AFTER;
    private static UpdateSettings settings;

    private Updates() {}

    static Status status() {
        return status;
    }

    static void now(Status next) {
        status = next;
    }

    static synchronized UpdateSettings settings(Context context) {
        if (settings == null) {
            File file = new File(context.getFilesDir(), "updates.txt"); // (no other app can read it, and Android doesn't back it up)
            settings = new UpdateSettings(new UpdateSettings.Store() {
                @Override
                public String read() {
                    return DeviceStorage.text(file);
                }

                @Override
                public void write(String text) throws IOException {
                    DeviceStorage.write(file, text);
                }
            });
        }
        return settings;
    }

    /** Where the fork's releases come from, with the Player's token if there is one: the App's and the Toolchain kit's. */
    static HttpPort source(Context context) {
        UpdateSettings kept = settings(context);
        return new ReleaseSource(GitHub.connection(context), AppRelease.REPO, kept::token);
    }

    /** What this App calls itself, e.g. {@code 0.1.0}. */
    static String installedName(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException("the App isn't installed", e);
        }
    }

    /** Empty for a build of somebody's own: it is signed with another key, so Android puts no release over it. */
    static Optional<AppVersion> installed(Context context) {
        return AppVersion.ofName(installedName(context));
    }

    static Path folder(Context context) {
        return new File(context.getFilesDir(), "update").toPath();
    }

    /** Checks unless that was done in the last hours. Nobody asked for it, so what goes wrong is only logged. */
    static void checkNowAndThen(Context context, Runnable found) {
        if (SystemClock.elapsedRealtime() - checkedAt < ANEW_AFTER) return;
        check(context, true, found);
    }

    /** Asks GitHub, as the Player wants it now. */
    static void check(Context context) {
        check(context, false, () -> {});
    }

    /** @param found called on the main thread when there is a newer App */
    private static void check(Context anyContext, boolean quietly, Runnable found) {
        Context context = anyContext.getApplicationContext();
        Optional<AppVersion> installed = installed(context);
        Status before = status;
        if (!installed.isPresent() || before.stage() != Stage.IDLE && before.stage() != Stage.DOWNLOADED) return;
        checkedAt = SystemClock.elapsedRealtime();
        status = before.at(Stage.CHECKING);
        new Thread(() -> {
            try {
                Optional<UpdateCheck.Update> newest = new UpdateCheck(source(context), AppRelease.REPO).newest(installed.get(), settings(context).beta());
                boolean here = newest.isPresent() && UpdateService.isHere(context, newest.get().apk());
                if (!newest.isPresent()) Folders.delete(folder(context)); // (the file of the version that runs now)
                Log.i(LauncherActivity.TAG, "updates: " + newest.map(u -> u.version().tag() + " is there").orElse("none"));
                status = new Status(here ? Stage.DOWNLOADED : Stage.IDLE, true, newest.orElse(null), 0, "");
                if (newest.isPresent()) new Handler(Looper.getMainLooper()).post(found);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "updates: no answer", e);
                status = quietly ? before : before.failed(before.stage(), UpdateCheck.problem(e));
            } catch (RuntimeException e) { // (a defect must not leave the page saying that it looks)
                Log.e(LauncherActivity.TAG, "updates: the check failed", e);
                status = before.failed(before.stage(), "Something went wrong. Try again.");
            }
        }, "update-check").start();
    }

    /** The Player wants something else than before: another channel, or another token. What was known counts no more. */
    static void checkAnew(Context context) {
        Status now = status;
        if (now.stage() == Stage.IDLE || now.stage() == Stage.DOWNLOADED) status = new Status(Stage.IDLE, false, null, 0, "");
        check(context);
    }

    /** Why an update can't be installed now; empty when it can. */
    static String whyNotInstall(Context context) {
        return UpdateCheck.whyNotInstall(GameProcess.running(context), ShaderService.running(), works(context));
    }

    /** Whether any work of the App's runs that goes on without a page: a service, in whichever process, or a sync of the saves. */
    @SuppressWarnings("deprecation") // (it is for other apps' services that Android took the answer away: an app's own it still gives)
    private static boolean works(Context context) {
        if (SaveSync.running()) return true;
        for (ActivityManager.RunningServiceInfo service : context.getSystemService(ActivityManager.class).getRunningServices(100)) {
            if (service.service.getPackageName().equals(context.getPackageName())
                    && !service.service.getClassName().equals(UpdateService.class.getName())) return true;
        }
        return false;
    }
}
