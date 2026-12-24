// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.IBinder;
import android.os.Process;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;
import io.whiterecomp.android.core.KeptLog;
import io.whiterecomp.android.core.PrepareStatus;
import io.whiterecomp.android.core.ShaderList;
import io.whiterecomp.android.core.ShaderPack;
import io.whiterecomp.android.core.ShaderPreparation;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

/**
 * The process ":shaders", in which the game's library compiles (ShaderGameActivity), seen from the Launcher's: started with a request
 * (game-hooks/prepare.c), fed through a named pipe, watched by its status file and by Android's record of its end.
 */
final class ShaderProcess implements ShaderPreparation.Compiler {
    /** How long a process may take to show, and to open the pipe. */
    private static final long START_MILLIS = 60_000;

    private final Context context;
    private final String driver; // ("turnip" or "system")
    private final ShaderPack pack; // (its, which is compiled into)

    ShaderProcess(Context context, String driver, ShaderPack pack) {
        this.context = context;
        this.driver = driver;
        this.pack = pack;
    }

    private static String name(Context c) {
        return c.getPackageName() + ":shaders";
    }

    private static int pidOf(Context c) {
        List<ActivityManager.RunningAppProcessInfo> processes = c.getSystemService(ActivityManager.class).getRunningAppProcesses();
        if (processes == null) return 0;
        String name = name(c);
        for (ActivityManager.RunningAppProcessInfo p : processes) {
            if (p.processName.equals(name)) return p.pid;
        }
        return 0;
    }

    static boolean running(Context c) {
        return pidOf(c) != 0;
    }

    /** Ends the process, if it is there, and takes its task away, so that Android doesn't bring its screen back. */
    static void end(Context c) {
        // (the process first: a NativeActivity that is closed waits for its library to answer, which one that compiles doesn't)
        int pid = pidOf(c);
        if (pid != 0) Process.killProcess(pid);
        for (long from = SystemClock.elapsedRealtime(); pidOf(c) != 0 && SystemClock.elapsedRealtime() - from < 3000;) SystemClock.sleep(100);
        for (ActivityManager.AppTask task : c.getSystemService(ActivityManager.class).getAppTasks()) {
            ComponentName base = task.getTaskInfo().baseIntent.getComponent();
            if (base != null && base.getClassName().equals(ShaderGameActivity.class.getName())) task.finishAndRemoveTask();
        }
    }

    @Override
    public ShaderPreparation.Session start(ShaderList todo) throws IOException {
        // (Android starts an Activity only for an App that is in front: WorkService's own notification isn't that)
        // And only while the Player is in the Launcher: the process's screen comes over it for a moment, and who has left for another App
        // is not pulled back
        if (!LauncherActivity.playerIsHere()) return null;
        end(context);
        File folder = ShaderFiles.folder(context);
        File shared = ShaderFiles.shared(context);
        if (shared == null) throw new IOException("This device's storage can't be reached now.");
        Files.createDirectories(folder.toPath());
        File list = new File(folder, "todo.bin");
        File status = new File(folder, "status.txt");
        File pipe = new File(folder, "stream");
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(list), 1 << 16)) {
            todo.write(out);
        }
        Files.deleteIfExists(status.toPath());
        Files.deleteIfExists(pipe.toPath());
        Map<String, String> lines = pack.preparing(); // (where this pack is compiled into)
        if (!lines.containsKey("disk")) Files.deleteIfExists(new File(lines.get("cache") + ".prepare.tmp").toPath());
        try {
            Os.mkfifo(pipe.getPath(), 0600);
        } catch (ErrnoException e) {
            throw new IOException("the stream of shaders can't be made", e);
        }
        KeptLog.keep(shared.toPath());
        StringBuilder request = new StringBuilder("shaders=" + pipe.getPath() + "\nlist=" + list.getPath() + "\nstatus=" + status.getPath()
                + "\nenv.XRC_VK_DRIVER=" + driver + "\n");
        lines.forEach((key, value) -> request.append(key).append('=').append(value).append('\n'));
        DeviceStorage.write(ShaderFiles.request(context), request.toString());
        Session session = new Session(pipe, status);
        // (bound while it runs: Android takes a process whose screen is covered for one it may freeze or end first)
        context.bindService(new Intent(context, ShaderKeepService.class), session.keep, Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT);
        context.startActivity(new Intent(context, ShaderGameActivity.class)
                // (no user's action: the Launcher takes a Home press for leaving, and this is none)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_NO_USER_ACTION));
        return session;
    }

    private final class Session implements ShaderPreparation.Session {
        private final File pipe;
        private final File status;
        private final long started = SystemClock.elapsedRealtime();
        private FileDescriptor writing;
        private int pid;
        private boolean bound = true;
        private boolean over;
        final ServiceConnection keep = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder service) {}

            @Override
            public void onServiceDisconnected(ComponentName name) {}
        };

        Session(File pipe, File status) {
            this.pipe = pipe;
            this.status = status;
        }

        @Override
        public void send(byte[] bytes) throws IOException {
            open();
            long moved = SystemClock.elapsedRealtime();
            for (int at = 0; at < bytes.length;) {
                try {
                    int n = Os.write(writing, bytes, at, bytes.length - at);
                    at += n;
                    moved = SystemClock.elapsedRealtime();
                } catch (ErrnoException e) {
                    if (e.errno != OsConstants.EAGAIN || !alive() || SystemClock.elapsedRealtime() - moved > 120_000) {
                        throw new IOException("the compiling process takes nothing", e);
                    }
                    SystemClock.sleep(5);
                }
            }
        }

        /** The pipe can be opened for writing only once the process reads it, which is when its graphics are there. */
        private void open() throws IOException {
            while (writing == null) {
                try {
                    writing = Os.open(pipe.getPath(), OsConstants.O_WRONLY | OsConstants.O_NONBLOCK, 0);
                } catch (ErrnoException e) {
                    if (e.errno != OsConstants.ENXIO || !alive() || ShaderService.stopAsked() || SystemClock.elapsedRealtime() - started > START_MILLIS) {
                        throw new IOException("the compiling process doesn't read", e);
                    }
                    SystemClock.sleep(50);
                }
            }
        }

        @Override
        public PrepareStatus status() {
            String text = DeviceStorage.text(status);
            return text.isEmpty() ? null : PrepareStatus.parse(text);
        }

        @Override
        public boolean alive() {
            if (over) return false;
            int now = pidOf(context);
            if (pid == 0) {
                pid = now;
                // (the service that is bound makes the process before the Activity: both are this one)
                return now != 0 || SystemClock.elapsedRealtime() - started < START_MILLIS;
            }
            if (now == pid) return true;
            over = true;
            unbind(); // (or Android would start the process again for the bound service)
            return false;
        }

        @Override
        public ShaderPreparation.End end() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || pid == 0) return ShaderPreparation.End.UNKNOWN;
            ActivityManager manager = context.getSystemService(ActivityManager.class);
            for (int i = 0; i < 25; i++) { // (Android writes its record a moment after the process is gone)
                for (ApplicationExitInfo ended : manager.getHistoricalProcessExitReasons(context.getPackageName(), pid, 0)) {
                    if (name(context).equals(ended.getProcessName())) {
                        Log.i(LauncherActivity.TAG, "shaders: the compiling process ended: reason " + ended.getReason() + ", status " + ended.getStatus());
                        return ShaderPreparation.end(ended.getReason(), ended.getStatus());
                    }
                }
                SystemClock.sleep(200);
            }
            return ShaderPreparation.End.UNKNOWN;
        }

        private void unbind() {
            if (!bound) return;
            bound = false;
            context.unbindService(keep);
        }

        @Override
        public void kill() {
            over = true;
            unbind();
            ShaderProcess.end(context);
            try {
                if (writing != null) Os.close(writing);
                writing = null;
                Files.deleteIfExists(pipe.toPath());
                Files.deleteIfExists(ShaderFiles.request(context).toPath());
            } catch (ErrnoException | IOException e) {
                Log.w(LauncherActivity.TAG, "shaders: what the process leaves can't be taken away", e);
            }
            ShaderFiles.restoreLog(context);
        }
    }
}
