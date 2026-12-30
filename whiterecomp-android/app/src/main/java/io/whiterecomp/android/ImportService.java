// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.ModRefused;
import io.whiterecomp.android.core.ModSource;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.mods.ModTurn;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Adds a Mod that the Player picked, or removes one (the core's ModImport), going on with the App out of sight and the screen off
 * (WorkService). A transfer from a PC (PcLink) is one of its runs too: the PC's thread does the work, and the service stands by it. While it runs, no game, Build, preparing of shaders, update, download (but one of cutscenes alone, beside a Mod) or move starts: each of them asks {@link #running}
 * or {@link #toldToWait}. The Mods page reads how far it is from {@link #status}; with the App out of sight a notification says how an
 * import ended. Cut off, it leaves nothing that looks like the Mod, and the Player adds it again.
 *
 * <p>The smaller cutscenes that a PC sends are such a transfer too, with one difference: a game can be started at any time, and the transfer
 * stands while it runs (PcReceiver).
 */
public final class ImportService extends WorkService {
    private static final String CANCEL = "cancel";
    private static final String FOLDER = "folder"; // (in the intent: the picked address is a folder's)
    private static final String RECEIVE = "receive"; // (in the intent: a PC sends; the run lasts until it is over)
    private static volatile CountDownLatch receiving = new CountDownLatch(0);
    private static final String REMOVE = "remove"; // (in the intent: the folder of the Mod to remove)
    private static final int NOTICE = 14;

    /**
     * @param done of {@code total} bytes; both 0 before that is known
     * @param said how the last run ended, in a sentence for the Player; empty before there is one
     */
    record Status(boolean running, long done, long total, String said, boolean wrong) {
        int percent() {
            return WorkService.percent(done, total);
        }
    }

    private static volatile Status status = new Status(false, 0, 0, "", false);
    private static volatile boolean cancelled;
    private static volatile String name = ""; // (of the Mod being added; empty while one is removed)
    private static volatile boolean removes; // (this run takes a Mod away, and adds none)
    private static volatile boolean low; // (it waits: the battery is low, with no charger)
    private static volatile boolean cutscenes; // (this run takes cutscenes from a PC, or the last one did)
    private static volatile boolean gameRuns; // (it waits: the game is played)
    private static volatile boolean seen; // (the Player was shown how the last run ended)
    private long mostHeap; // (of this run, for the log: the RAR reader keeps its window on the Java heap)
    private long batteryLookedAt;

    public ImportService() {
        super("import", "Adding mods", 13, "Adding a mod"); // (11 and 12 are ModService's)
    }

    static Status status() {
        return status;
    }

    static boolean running() {
        return status.running();
    }

    /** The Mod being added, as the Mods page has it, or a translation pack's own name; empty when none is. */
    static String adding() {
        return running() ? name : "";
    }

    /** Whether a PC sends the smaller cutscenes, and no Mod. */
    static boolean takesCutscenes() {
        return running() && cutscenes;
    }

    /** Whether a Mod is being added or removed. */
    static boolean changesMods() {
        return running() && !cutscenes;
    }

    /** Whether a Mod is being removed. */
    static boolean removing() {
        return running() && removes;
    }

    /** For a page that asked for a removal: {@code over} gets what went wrong, empty for nothing, once it has ended. */
    static void whenRemoved(View on, Consumer<String> over) {
        on.postDelayed(() -> {
            if (running()) {
                whenRemoved(on, over);
                return;
            }
            Status ended = status();
            seen(); // (that page shows it)
            forgetSeen();
            over.accept(ended.wrong() ? ended.said() : "");
        }, 200);
    }

    static boolean waitsForBattery() {
        return running() && low;
    }

    /** The page shows how the last run ended. */
    static void seen() {
        if (!running()) seen = true;
    }

    /** What the Player has seen of the last run isn't said again. */
    static synchronized void forgetSeen() {
        if (seen && !running()) status = new Status(false, 0, 0, "", false);
    }

    /** Whether {@code work} has to wait for the Mod that is being added or removed (the core's ModTurn). */
    static boolean holds(ModTurn.Work work) {
        if (work == ModTurn.Work.GAME && takesCutscenes()) return false;
        return ModTurn.waits(work, running() ? Collections.singleton(ModTurn.Work.IMPORT) : Collections.emptySet());
    }

    /** For a press that would start other work: says why it doesn't now, and gives true. */
    static boolean toldToWait(Activity activity, ModTurn.Work work) {
        if (!holds(work)) return false;
        if (takesCutscenes()) ConfirmDialog.tell(activity, "Cutscenes are coming from your PC", "Wait until they are here, or cancel that on the Cutscenes page. Then try again.");
        else ConfirmDialog.tell(activity, "A mod is being added", "Wait for it to finish, then try again.");
        return true;
    }

    /**
     * @param mod what the look at the file said it is
     * @return why it didn't begin; null when it did. The status says it runs from here on, on the thread that asked: the screen's,
     *         which is where the other work is started too.
     */
    static String add(Context c, Uri picked, boolean folder, String mod) {
        String why = begin(c, mod);
        if (why == null) {
            c.startForegroundService(new Intent(c, ImportService.class).setData(picked).putExtra(FOLDER, folder)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); // (the grant goes to the service with it)
        }
        return why;
    }

    static String remove(Context c, String mod) {
        String why = begin(c, "");
        if (why == null) {
            removes = true;
            c.startForegroundService(new Intent(c, ImportService.class).putExtra(REMOVE, mod));
        }
        return why;
    }

    private static synchronized String begin(Context c, String mod) {
        String why = DeviceMods.busy(c, running());
        if (why != null) return why;
        start(mod, false);
        return null;
    }

    private static void start(String mod, boolean ofCutscenes) {
        cancelled = false;
        name = mod;
        removes = false;
        cutscenes = ofCutscenes;
        low = false;
        gameRuns = false;
        seen = false;
        status = new Status(true, 0, 0, "", false);
    }

    static void cancel() {
        cancelled = true;
        PcLink.cancel();
    }

    static boolean cancelled() {
        return cancelled;
    }

    /**
     * A PC with the code asks to send, on the screen's thread.
     *
     * @param mod the first Mod of what it sends
     * @param over counted down by the sender when the transfer is over
     * @return why it can't now; null when it runs from here on
     */
    static String receive(Context c, String mod, CountDownLatch over) {
        String why = begin(c, mod);
        return why != null ? why : follow(c, over);
    }

    /** The same for the smaller cutscenes. */
    static synchronized String receiveCutscenes(Context c, CountDownLatch over) {
        java.util.Set<ModTurn.Work> now = DeviceMods.running(c, running());
        if (DownloadService.status().running()) now.add(ModTurn.Work.GAME_FILES); // (also one of cutscenes alone)
        String why = ModTurn.whyNotReceive(now);
        if (why != null) return why;
        start("cutscenes", true);
        return follow(c, over);
    }

    private static String follow(Context c, CountDownLatch over) {
        receiving = over;
        try {
            c.startForegroundService(new Intent(c, ImportService.class).putExtra(RECEIVE, true));
        } catch (IllegalStateException e) { // (Android 12 and newer: not from out of sight, such as with the screen just gone off)
            status = new Status(false, 0, 0, "", false);
            return "Open \"Receive from a PC\" on the handheld again, then send.";
        }
        return null;
    }

    /** How far the transfer is. */
    static void receiving(String mod, long done, long total) {
        if (!running()) return;
        name = mod;
        status = new Status(true, done, total, "", false);
    }

    /** The transfer is over. */
    static void received(String said, boolean wrong) {
        status = new Status(false, 0, 0, said, wrong);
    }

    static void batteryLow(boolean is) {
        low = is;
    }

    static void gameRuns(boolean is) {
        gameRuns = is;
    }

    /** The Player is in the App again, and sees how it went. */
    static void takeNoticeAway(Context c) {
        c.getSystemService(NotificationManager.class).cancel(NOTICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        if (intent == null) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        if (CANCEL.equals(intent.getAction())) {
            cancel();
            perform(startId, () -> {}); // (the service ends after the run before it in the queue)
            return START_NOT_STICKY;
        }
        stop = false;
        if (intent.getBooleanExtra(RECEIVE, false)) {
            CountDownLatch over = receiving;
            perform(startId, () -> standBy(over));
            return START_NOT_STICKY;
        }
        perform(startId, () -> {
            String mod = intent.getStringExtra(REMOVE);
            Status ended = mod != null ? removed(mod) : added(intent.getData(), intent.getBooleanExtra(FOLDER, false));
            status = ended;
            // (not what was said of a success: a translation pack's name is in it)
            Log.i(LauncherActivity.TAG, "mods: " + (ended.wrong() ? ended.said() : "a Mod was added or removed"));
            ModWork.look(this); // (what was added or removed may belong in the changed set)
            if (mod == null && !cancelled) tellOver(ended);
        });
        return START_NOT_STICKY;
    }

    /** With the App out of sight, a notification says how an adding ended. */
    private void tellOver(Status ended) {
        if (GameProcess.appInFront(this)) return;
        if (cutscenes) {
            Notifications.tell(this, NOTICE, "mods-over", "A mod was added", ended.wrong() ? "Not all cutscenes came from your PC" : "Cutscenes came from your PC", ended.said(), LauncherPage.CUTSCENES);
        } else {
            Notifications.tell(this, NOTICE, "mods-over", "A mod was added", ended.wrong() ? "The mod wasn't added" : "The mod was added",
                    ended.said(), LauncherPage.MODS);
        }
    }

    /** The service of a transfer: its notification is kept up to date until the sender says it is over. */
    private void standBy(CountDownLatch over) {
        try {
            while (!over.await(500, TimeUnit.MILLISECONDS)) {
                if (stop) PcLink.cancel(); // (Android ends the service: what arrived stays, and the PC is told)
                else {
                    update(status.percent());
                    keepAwake(!gameRuns); // (a game can be left lying for hours)
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        Status ended = status;
        Log.i(LauncherActivity.TAG, "mods: a transfer from a PC is over" + (ended.wrong() ? ": " + ended.said() : ""));
        ModWork.look(this);
        if (!cancelled) tellOver(ended);
    }

    private ModImport.Device device() {
        return new ModImport.Device() {
            @Override
            public String busy() {
                return DeviceMods.busy(ImportService.this, false);
            }

            @Override
            public long freeBytes(Path folder) {
                return new DeviceStorage(ImportService.this).freeBytes(folder.toString());
            }

            @Override
            public boolean moves() { // (without it Android refuses to rename another's folder: seen on the Nova)
                return new DeviceStorage(ImportService.this).allFilesAccess();
            }

            @Override
            public java.nio.file.Path game() {
                return DeviceMods.game(ImportService.this);
            }

            @Override
            public boolean stopped() {
                return stop || cancelled;
            }

            @Override
            public boolean batteryLow() { // (asked between every two pieces of a file, and Android's answer costs more than that)
                if (SystemClock.elapsedRealtime() - batteryLookedAt >= 2000) {
                    batteryLookedAt = SystemClock.elapsedRealtime();
                    low = BuildService.batteryLow(ImportService.this);
                }
                return low;
            }

            @Override
            public void pause() {
                batteryLookedAt = 0;
                update(status.percent()); // (which says that it waits)
                SystemClock.sleep(1000);
            }
        };
    }

    private Status added(Uri picked, boolean folder) {
        long began = SystemClock.elapsedRealtime();
        mostHeap = 0;
        boolean keeps = false; // (a part of this one stays for the next time)
        try (ModSource source = PickedMod.open(this, picked, folder)) {
            ModImport imports = new ModImport(DeviceMods.folders(this), device());
            ModImport.Found found = imports.look(source);
            keeps = found.version() != null;
            found = imports.add(source, found, this::at);
            String more = took(this, found, false);
            // (a translation pack's name is the pack's own, and stays out of the log)
            String what = found.folder().startsWith("translations/") ? "a translation pack" : found.mod();
            Log.i(LauncherActivity.TAG, "mods: " + what + ", " + found.bytes() + " bytes (" + found.there() + " of them there before), in "
                    + (SystemClock.elapsedRealtime() - began) / 1000 + " s, the Java heap at most " + mostHeap / 1_000_000 + " MB");
            return new Status(false, 0, 0, found.mod() + " is added and on." + (more.isEmpty() ? "" : " " + more), false);
        } catch (ModImport.Stopped e) {
            return new Status(false, 0, 0, keeps ? "Cancelled. What is unpacked already is kept: add the same file again, and it goes on from there."
                    : "Cancelled. Nothing of it was kept.", false);
        } catch (ModRefused e) {
            return new Status(false, 0, 0, e.getMessage(), true);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a Mod can't be added", e);
            return new Status(false, 0, 0, "The mod couldn't be added: its file can't be read, or this device's storage is full.", true);
        }
    }

    /**
     * An added Mod is switched on and the game's file written. What more there is to say of it; empty for nothing.
     *
     * @param received a PC sent it
     */
    static String took(Context c, ModImport.Found found, boolean received) throws IOException {
        RuntimeConfigFile config = new RuntimeConfigFile(c.getExternalFilesDir(null), () -> GameProcess.running(c));
        Mods mods = DeviceMods.mods(c, config);
        String more = mods.added(found, received);
        mods.writeLines(config);
        return more;
    }

    private Status removed(String mod) {
        try {
            new ModImport(DeviceMods.folders(this), device()).remove(mod);
            RuntimeConfigFile config = new RuntimeConfigFile(getExternalFilesDir(null), () -> GameProcess.running(this));
            Mods mods = DeviceMods.mods(this, config);
            mods.removed(mod);
            mods.writeLines(config);
            return new Status(false, 0, 0, "The mod is removed.", false);
        } catch (ModRefused e) {
            return new Status(false, 0, 0, e.getMessage(), true);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "a Mod can't be removed", e);
            return new Status(false, 0, 0, "The mod couldn't be removed. Try it again.", true);
        }
    }

    private void at(long done, long total) {
        Runtime java = Runtime.getRuntime();
        mostHeap = Math.max(mostHeap, java.totalMemory() - java.freeMemory());
        Status now = new Status(true, done, total, "", false);
        status = now;
        if (!stop && !cancelled) update(now.percent());
    }

    @Override
    String title() {
        return cutscenes ? "Receiving cutscenes" : super.title();
    }

    @Override
    String text(int percent) {
        return gameRuns ? "Waits: the game is running" : low ? "Paused: the battery is low" : super.text(percent);
    }

    @Override
    Notification.Action action() {
        PendingIntent cancel = PendingIntent.getService(this, 0, new Intent(this, ImportService.class).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "Cancel", cancel).build();
    }
}
