// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;
import io.whiterecomp.android.core.fetch.ReleaseAsset;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.update.UpdateCheck;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Hands a downloaded App to Android's own installer (PackageInstaller), which asks the Player, refuses one signed with another
 * key, and ends the App to put the new one in its place. This receives what the installer answers. Follows peanuts-native's
 * Updater.java (GPL-3.0-or-later).
 *
 * <p>Nothing else may run then (Updates.whyNotInstall). That is asked before the file is handed over and again before the Player is
 * asked; a game or other work that begins while Android's question is still open takes the update back ({@link #takeBack}), as the
 * Player can. One that is still being read here then never gets to Android.
 */
public final class UpdateInstaller extends BroadcastReceiver {
    /** The install that nobody has taken back; null: none. */
    private static Object wanted;

    private static synchronized void stillWanted(Object install) throws StoppedException {
        if (wanted != install) throw new StoppedException();
    }

    /** Installs what UpdateService downloaded. Android lets an app do that only once the Player allowed it (UpdatesPane asks). */
    static void install(Context anyContext) {
        Context context = anyContext.getApplicationContext();
        Updates.Status began = Updates.status();
        if (began.stage() != Updates.Stage.DOWNLOADED) return;
        String whyNot = Updates.whyNotInstall(context);
        if (!whyNot.isEmpty()) {
            Updates.now(began.failed(Updates.Stage.DOWNLOADED, whyNot));
            return;
        }
        Object install = new Object();
        synchronized (UpdateInstaller.class) {
            wanted = install;
        }
        Updates.now(began.at(Updates.Stage.INSTALLING));
        new Thread(() -> {
            try {
                ReleaseAsset apk = began.found().apk();
                handOver(context, UpdateService.fetch(context, apk, (done, total) -> stillWanted(install)), apk.size(), install);
            } catch (IOException | RuntimeException e) {
                failed(context, began, install, e);
            }
        }, "update-install").start();
    }

    private static synchronized void failed(Context context, Updates.Status began, Object install, Exception e) {
        if (wanted != install) {
            Log.i(LauncherActivity.TAG, "updates: taken back before Android had it");
            return; // (the page says so already)
        }
        Log.w(LauncherActivity.TAG, "updates: the file can't be handed to Android", e);
        if (e instanceof StoppedException) { // (it had to be downloaded again, and the Player said no to a metered connection)
            Updates.now(began.at(Updates.Stage.IDLE));
            return;
        }
        Updates.now(began.failed(UpdateService.isHere(context, began.found().apk()) ? Updates.Stage.DOWNLOADED : Updates.Stage.IDLE,
                e instanceof IOException ? UpdateCheck.problem((IOException) e) : "Android didn't take the update. Try again."));
    }

    private static void handOver(Context context, Path apk, long size, Object install) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName()); // (Android refuses any other app's file then)
        params.setSize(size);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = Files.newInputStream(apk); OutputStream out = session.openWrite("base.apk", 0, size)) {
                byte[] buf = new byte[1 << 16];
                for (int n; (n = in.read(buf)) >= 0; ) out.write(buf, 0, n);
                session.fsync(out);
            }
            // (mutable: the installer writes its answer into it. It names this class, so nobody else gets it)
            PendingIntent answer = PendingIntent.getBroadcast(context, id, new Intent(context, UpdateInstaller.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0));
            synchronized (UpdateInstaller.class) { // (taken back up to here, it stays so; later, takeBack ends the session)
                stillWanted(install);
                session.commit(answer.getIntentSender());
            }
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e;
        }
    }

    /** A game or other work begins: an update that Android hasn't put in place yet isn't any more. */
    static synchronized void takeBack(Context context) {
        wanted = null;
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo session : installer.getMySessions()) {
            try {
                installer.abandonSession(session.getSessionId());
                Log.i(LauncherActivity.TAG, "updates: taken back, something else runs now");
            } catch (RuntimeException e) { // (it is over already)
                Log.i(LauncherActivity.TAG, "updates: nothing to take back", e);
            }
        }
        Updates.Status now = Updates.status(); // (only the Launcher's process has one that says anything)
        if (now.stage() == Updates.Stage.INSTALLING) Updates.now(now.at(Updates.Stage.DOWNLOADED));
    }

    @Override
    public void onReceive(Context context, Intent answer) {
        int code = answer.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Log.i(LauncherActivity.TAG, "updates: Android's installer answers " + code + ", " + answer.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        Updates.Status now = Updates.status();
        if (code == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            String whyNot = Updates.whyNotInstall(context);
            Intent question = question(answer);
            if (whyNot.isEmpty() && question != null) {
                context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); // (the App is in front, or Android doesn't let it)
            } else {
                takeBack(context);
                Updates.now(now.failed(Updates.Stage.DOWNLOADED, whyNot));
            }
            return;
        }
        // (after a success this process is gone: the new App starts with nothing to say)
        Updates.now(now.failed(now.found() == null ? Updates.Stage.IDLE : Updates.Stage.DOWNLOADED, problem(code)));
    }

    /** Android's own question to the Player, out of the installer's answer. */
    @SuppressWarnings("deprecation") // (the newer way to read it is Android 13's)
    private static Intent question(Intent answer) {
        return answer.getParcelableExtra(Intent.EXTRA_INTENT);
    }

    private static String problem(int code) {
        switch (code) {
            case PackageInstaller.STATUS_SUCCESS:
            case PackageInstaller.STATUS_FAILURE_ABORTED: // (the Player said no, or it was taken back)
                return "";
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                return "Android refused the update: this WhiteRecomp was signed with another key, so it isn't one of the released ones.";
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                return "This device's own storage has no room to install the update. Make some room and try again.";
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                return "Android says that this update doesn't fit this device.";
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                return "This device doesn't let the update be installed.";
            default:
                return "Android didn't install the update. Try again.";
        }
    }
}
