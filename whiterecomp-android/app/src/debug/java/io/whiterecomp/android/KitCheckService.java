// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import io.whiterecomp.android.core.upstream.UpstreamFetch;
import io.whiterecomp.android.core.upstream.UpstreamRelease;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The proof that the App itself can run the **Toolchain kit** (ticket 06), in the debug APK only, driven by
 * device-checks/in-app-build.sh. It runs in the ":build" process as a foreground service, as the App's own Build will.
 *
 * <p>An app may not start a program file from its own storage (docs/android-constraints.md), but it may start Android's
 * loader, /system/bin/linker64, and have it load and run one from there. {@code direct} tries the first, for the script
 * to see Android refuse it; everything else goes through the loader.
 *
 * <p>The check script puts what the App will one day download (the Upstream asset, the kit) and the Build script into
 * INBOX, the kit-check folder in the App's folder on shared storage, then starts this service with one of these as the
 * "do" extra. Each writes INBOX/&lt;do&gt;.log, then its exit status into INBOX/&lt;do&gt;.exit:
 *
 * <pre>
 *   facts     what Android gives this process: its SELinux domain, CPU set and cores
 *   unpack    unpacks the asset's Bundle and the kit into ROOT, kit-check in the App's private folder
 *   build     deletes the objects an earlier build left, then runs game_build.sh on ROOT, the kit's programs through the
 *             loader; the "env" extra holds its settings (NAME=VALUE, by spaces)
 *   direct    starts the kit's Clang directly
 *   clean     deletes ROOT
 * </pre>
 */
public final class KitCheckService extends Service {
    private static final String LOADER = "/system/bin/linker64";
    private static final String CHANNEL = "kit-check";

    /** One step of the check, writing what it finds; its exit status. */
    private interface Step {
        int run(PrintStream log) throws IOException, InterruptedException;
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private PowerManager.WakeLock awake;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Toolchain kit check", NotificationManager.IMPORTANCE_LOW));
        awake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WhiteRecomp:kit-check");
        awake.setReferenceCounted(false);
        awake.acquire(2 * 60 * 60 * 1000L); // (longer than any Build; released when the service ends)
    }

    @Override
    public void onDestroy() {
        worker.shutdownNow();
        awake.release();
        super.onDestroy();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("Checking the Toolchain kit")
                .build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        String name = String.valueOf(intent.getStringExtra("do"));
        String env = intent.getStringExtra("env");
        worker.execute(() -> {
            perform(name, env == null ? "" : env);
            stopSelf(startId);
        });
        return START_NOT_STICKY;
    }

    private void perform(String name, String env) {
        File inbox = getExternalFilesDir("kit-check");
        File root = new File(getFilesDir(), "kit-check");
        Step step = switch (name) {
            case "facts" -> this::facts;
            case "unpack" -> log -> unpack(inbox, root, log);
            case "build" -> log -> build(root, env, log);
            case "direct" -> log -> direct(root, log);
            case "clean" -> log -> clean(root);
            default -> null;
        };
        if (inbox == null || step == null) {
            Log.e(LauncherActivity.TAG, "kit check: can't do \"" + name + "\" (shared storage: " + inbox + ")");
            return;
        }
        int status = 1;
        try (PrintStream log = new PrintStream(Files.newOutputStream(new File(inbox, name + ".log").toPath()), true)) {
            try {
                status = step.run(log);
            } catch (IOException | InterruptedException | RuntimeException e) {
                e.printStackTrace(log);
            }
        } catch (IOException e) {
            Log.e(LauncherActivity.TAG, "kit check: no log for " + name, e);
        }
        try {
            Files.write(new File(inbox, name + ".exit").toPath(), (status + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.e(LauncherActivity.TAG, "kit check: " + name + " ended with " + status + ", which can't be written", e);
        }
    }

    private int facts(PrintStream log) throws IOException {
        log.println("@process " + getApplicationInfo().targetSdkVersion + " " + android.app.Application.getProcessName());
        log.println("@domain " + firstLine("/proc/self/attr/current"));
        log.println("@cpuset " + firstLine("/proc/self/cpuset"));
        try (Stream<String> lines = Files.lines(new File("/proc/self/status").toPath())) {
            lines.filter(l -> l.startsWith("Cpus_allowed_list:")).forEach(l -> log.println("@cpus " + l.split("\\s+")[1]));
        }
        log.println("@cores " + Runtime.getRuntime().availableProcessors());
        return 0;
    }

    private static String firstLine(String file) throws IOException {
        return new String(Files.readAllBytes(new File(file).toPath()), StandardCharsets.UTF_8).split("[\n\0]", 2)[0];
    }

    private int unpack(File inbox, File root, PrintStream log) throws IOException, InterruptedException {
        Files.createDirectories(root.toPath());
        long t = System.nanoTime();
        int files = UpstreamFetch.unpackBuildParts(new File(inbox, UpstreamRelease.PINNED.assetName()).toPath(),
                new File(getCacheDir(), "kit-check").toPath(), root.toPath().resolve("bundle"));
        log.println("@bundle " + files + " files in " + seconds(t));
        t = System.nanoTime();
        unzip(new File(inbox, "kit.zip").toPath(), root.toPath().resolve("kit"));
        log.println("@kit unpacked in " + seconds(t));
        copyInto(new File(inbox, "game_build.sh"), root.toPath());
        deleteTree(root.toPath().resolve("hooks"));
        File hooks = Files.createDirectories(root.toPath().resolve("hooks")).toFile();
        for (File hook : inbox.listFiles((dir, file) -> file.endsWith(".c"))) {
            copyInto(hook, hooks.toPath());
        }
        return 0;
    }

    private int direct(File root, PrintStream log) throws InterruptedException {
        try {
            log.println("@direct started, exit " + start(root, "", root + "/kit/bin/clang", "--version").waitFor());
        } catch (IOException e) {
            log.println("@direct refused: " + e.getMessage());
        }
        return 0;
    }

    private int build(File root, String env, PrintStream log) throws IOException, InterruptedException {
        deleteTree(root.toPath().resolve("obj"));
        Process build = start(root, env, "/system/bin/sh", root + "/game_build.sh", root.getPath());
        copy(build.getInputStream(), log);
        return build.waitFor();
    }

    private int clean(File root) throws IOException {
        deleteTree(root.toPath());
        deleteTree(new File(getCacheDir(), "kit-check").toPath());
        return 0;
    }

    /** A program started in {@code dir}, with its messages in its output. */
    private Process start(File dir, String env, String... command) throws IOException {
        ProcessBuilder b = new ProcessBuilder(command).directory(dir).redirectErrorStream(true);
        b.environment().put("KIT_LOADER", LOADER);
        b.environment().put("TMPDIR", getCacheDir().getPath());
        List<String> settings = new ArrayList<>(Arrays.asList(env.split(" ")));
        settings.removeIf(String::isEmpty);
        for (String s : settings) {
            String[] nameValue = s.split("=", 2);
            b.environment().put(nameValue[0], nameValue[1]);
        }
        return b.start();
    }

    /** The kit's zip into {@code dir}. A zip read this way carries no file modes, so its programs are marked here. */
    private static void unzip(Path zip, Path dir) throws IOException {
        deleteTree(dir);
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                Path file = dir.resolve(e.getName()).normalize();
                if (!file.startsWith(dir)) {
                    throw new IOException("the kit's zip names a file outside it: " + e.getName());
                }
                if (e.isDirectory()) {
                    continue;
                }
                Files.createDirectories(file.getParent());
                try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(file))) {
                    copy(in, out);
                }
                if (file.getParent().equals(dir.resolve("bin")) && !file.toFile().setExecutable(true)) {
                    throw new IOException("can't mark " + file + " as a program");
                }
            }
        }
    }

    private static void copyInto(File file, Path dir) throws IOException {
        Files.copy(file.toPath(), dir.resolve(file.getName()), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) >= 0; ) {
            out.write(buf, 0, n);
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) files.sorted((a, b) -> b.compareTo(a))::iterator) {
                Files.delete(p);
            }
        }
    }

    private static String seconds(long since) {
        return String.format(Locale.ROOT, "%.1f s", (System.nanoTime() - since) / 1e9);
    }
}
