// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.SystemClock;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameMove;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/** The core's view of the device during a move of the game's files (GameMove.java). */
final class MoveDevice implements GameMove.Device {
    private final Context context;
    private final DeviceStorage storage;
    private final MoveRecord record;
    private final BooleanSupplier stopped;

    MoveDevice(Context context, BooleanSupplier stopped) {
        this.context = context;
        this.stopped = stopped;
        storage = new DeviceStorage(context);
        record = new MoveRecord(context);
    }

    @Override
    public String record() {
        return record.record();
    }

    @Override
    public void record(String text) throws IOException {
        record.record(text);
    }

    @Override
    public String chosen() {
        return GameFiles.look(storage).folder();
    }

    @Override
    public void choose(String folder) throws IOException {
        storage.choose(folder);
    }

    @Override
    public boolean rename(Path from, Path to) {
        // (java.io.File says no where java.nio would copy a folder's files or throw, depending on the volumes)
        return from.toFile().renameTo(to.toFile());
    }

    @Override
    public long freeBytes(Path folder) {
        return storage.freeBytes(folder.toString());
    }

    @Override
    public void flush() throws IOException {
        DeviceStorage.flush();
    }

    @Override
    public boolean gameRuns() {
        return GameProcess.running(context) || ShaderService.running() || CutsceneConverter.works(context); // (which both use the game's files too)
    }

    @Override
    public void pause() {
        SystemClock.sleep(1000);
    }

    @Override
    public boolean stopped() {
        return stopped.getAsBoolean();
    }
}
