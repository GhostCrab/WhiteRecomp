// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import java.nio.file.Path;

/** A device whose clock, battery, memory and storage a test sets. */
final class FakeDevice implements GameBuild.Device {
    int cores = 8;
    long memory = 6L << 30;
    long free = 5_000_000_000L;
    volatile long now = 1_000_000;
    volatile boolean batteryLow;
    Runnable onPause = () -> {};
    boolean gameRuns;
    int flushes;

    @Override
    public int cores() {
        return cores;
    }

    @Override
    public long availableMemory() {
        return memory;
    }

    @Override
    public long freeBytes(Path folder) {
        return free;
    }

    @Override
    public boolean batteryLow() {
        return batteryLow;
    }

    @Override
    public long now() {
        return now;
    }

    @Override
    public void pause(long millis) throws InterruptedException {
        onPause.run();
        Thread.sleep(1);
    }

    @Override
    public void flush() {
        flushes++;
    }

    @Override
    public long wallClock() {
        return 1_766_500_000_000L + now;
    }

    @Override
    public boolean gameRuns() {
        return gameRuns;
    }

    @Override
    public String describe() {
        return "WhiteRecomp 1.2.3 on a Test Handheld, Android 13";
    }
}
