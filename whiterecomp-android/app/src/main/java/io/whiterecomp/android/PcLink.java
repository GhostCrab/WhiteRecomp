// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.CutsceneChoice;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.OptionsTable;
import io.whiterecomp.android.core.PcCutscenes;
import io.whiterecomp.android.core.PcReceiver;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * The App around the core's PcReceiver, "Receive from a PC", for Mods and for cutscenes: the page (ReceiveSection) opens and leaves it on the screen's thread; a
 * transfer is one of ImportService's runs, so that it goes on with the screen off, shows how far it is, pauses for the battery, can be
 * cancelled, and nothing else starts beside it.
 */
final class PcLink {
    private static PcReceiver receiver; // (the screen's thread alone; null before the page was ever opened)
    private static volatile PcReceiver current; // (for the other threads)

    private PcLink() {}

    /** The one that waits or receives now; it is opened, with a new code, when there is none. Null when no port is free. */
    static PcReceiver listen(Context c) {
        if (receiver != null && (receiver.listening() || receiver.transferring())) {
            receiver.pageBack();
            return receiver;
        }
        if (receiver != null && receiver.locked()) return receiver; // (the Player presses for a new code)
        return again(c);
    }

    /** A new one with a new code, also after wrong codes. */
    static PcReceiver again(Context c) {
        if (receiver != null) receiver.close();
        try {
            // (every interface: Wi-Fi and a shared USB connection alike; the core serves home networks alone)
            receiver = PcReceiver.open(new Host(c.getApplicationContext()), InetAddress.getByAddress(new byte[4]), PcReceiver.PORT);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "mods: no port to receive on", e);
            receiver = null;
        }
        current = receiver;
        return receiver;
    }

    static void left() {
        if (receiver != null) receiver.pageLeft();
    }

    /** The Player cancelled, or the service ends. */
    static void cancel() {
        PcReceiver open = current;
        if (open != null) open.cancel();
    }

    /** What the PC is to be given: each of this device's addresses in a home network, with the port where it isn't the usual one. */
    static List<String> addresses(int port) {
        List<String> found = new ArrayList<>();
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                        found.add(address.getHostAddress() + (port == PcReceiver.PORT ? "" : ":" + port));
                    }
                }
            }
        } catch (SocketException e) {
            Log.w(LauncherActivity.TAG, "mods: this device's addresses can't be read", e);
        }
        return found;
    }

    private static final class Host implements PcReceiver.Host, ModImport.Device {
        private final Context c;
        private long batteryLookedAt;
        private volatile CountDownLatch over = new CountDownLatch(0);

        Host(Context c) {
            this.c = c;
        }

        @Override
        public ModImport.Device device() {
            return this;
        }

        @Override
        public ModFolders folders() {
            return DeviceMods.folders(c);
        }

        @Override
        public String begin(List<String> mods) {
            return onTheScreensThread(run -> ImportService.receive(c, mods.get(0), run));
        }

        @Override
        public PcCutscenes.Device cutscenes() {
            return new CutscenesOf(c);
        }

        @Override
        public String beginCutscenes() {
            try {
                // (one that isn't over has counted the files)
                if (GameMove.unfinished(new MoveRecord(c)).isPresent()) return "The game\u2019s files are being moved. The cutscenes can come after that.";
            } catch (IOException e) {
                return "This device\u2019s own storage can\u2019t be read now. Try again.";
            }
            return onTheScreensThread(run -> ImportService.receiveCutscenes(c, run));
        }

        private String onTheScreensThread(Function<CountDownLatch, String> begins) {
            // (on the screen's thread, where all other work starts too: ImportService.begin)
            CountDownLatch done = new CountDownLatch(1);
            String[] why = {"WhiteRecomp didn't answer. Try again."};
            CountDownLatch run = new CountDownLatch(1);
            over = run;
            Handler screen = new Handler(Looper.getMainLooper());
            Runnable ask = () -> {
                why[0] = begins.apply(run);
                done.countDown();
            };
            screen.post(ask);
            try {
                if (!done.await(10, TimeUnit.SECONDS)) {
                    screen.removeCallbacks(ask); // (it must not begin after the PC was told that it didn't)
                    // (it may be running just now: then it is waited for)
                    CountDownLatch after = new CountDownLatch(1);
                    screen.post(after::countDown);
                    after.await();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return why[0];
        }

        @Override
        public void receiving(String mod, long done, long total) {
            ImportService.receiving(mod, done, total);
        }

        @Override
        public String added(ModImport.Found found) throws IOException {
            return ImportService.took(c, found, true);
        }

        @Override
        public void ended(String said, boolean wrong) {
            ImportService.received(said, wrong);
            over.countDown();
        }

        @Override
        public String busy() {
            return DeviceMods.busy(c, false);
        }

        @Override
        public long freeBytes(Path folder) {
            return new DeviceStorage(c).freeBytes(folder.toString());
        }

        @Override
        public boolean moves() {
            return true;
        }

        @Override
        public Path game() {
            return DeviceMods.game(c);
        }

        @Override
        public boolean stopped() {
            return ImportService.cancelled();
        }

        @Override
        public boolean batteryLow() { // (asked between every two pieces, and Android's answer costs more than that)
            if (SystemClock.elapsedRealtime() - batteryLookedAt >= 2000) {
                batteryLookedAt = SystemClock.elapsedRealtime();
                ImportService.batteryLow(BuildService.batteryLow(c));
            }
            return ImportService.waitsForBattery();
        }

        @Override
        public void pause() {
            batteryLookedAt = 0;
            SystemClock.sleep(1000);
        }
    }

    /** The game's folder for the cutscenes that a PC sends, and what is asked about it. */
    static final class CutscenesOf implements PcCutscenes.Device {
        private final Context c;

        CutscenesOf(Context c) {
            this.c = c;
        }

        @Override
        public Path game() {
            return DeviceMods.game(c);
        }

        @Override
        public CutsceneChoice choice() {
            return DeviceCutscenes.wanted(c, new DeviceStorage(c));
        }

        @Override
        public boolean gameRuns() {
            boolean runs = GameProcess.runsOrStarts(c);
            ImportService.gameRuns(runs);
            return runs;
        }

        @Override
        public boolean unlessGameRuns(GameDownload.Change change) throws IOException {
            return GameProcess.unlessRuns(c, change);
        }

        @Override
        public long freeBytes(Path folder) {
            return new DeviceStorage(c).freeBytes(folder.toString());
        }

        @Override
        public void flush() throws IOException {
            DeviceStorage.flush();
        }

        @Override
        public void smallerAreThere() throws IOException {
            OptionsTable.playCutscenes(new RuntimeConfigFile(c.getExternalFilesDir(null), () -> false), true);
        }
    }
}
