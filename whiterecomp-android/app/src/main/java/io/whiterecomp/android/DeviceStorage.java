// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.util.Log;
import io.whiterecomp.android.core.GameFilesException;
import io.whiterecomp.android.core.StorageChoice;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * The core's view of the device's storage: the App's folder on shared storage ({@code Context.getExternalFilesDir(null)}),
 * the SD cards beside it, and the place chosen for the game, which is kept in the App's folder as {@code game_dir.txt} for the
 * Runtime to read (docs/upstream-touchpoints.md, "Game folder search").
 */
final class DeviceStorage implements StorageChoice.Device {
    private final Context context;

    DeviceStorage(Context context) {
        this.context = context;
    }

    @Override
    public String appFolder() {
        File folder = context.getExternalFilesDir(null); // (makes the folder on the first ask)
        return folder == null ? null : folder.getPath();
    }

    @Override
    public String chosenFolder() {
        String app = appFolder();
        return app == null ? "" : text(gameDirFile(app));
    }

    /** The game is in {@code folder} from now on. */
    void choose(String folder) throws IOException {
        String app = appFolder();
        if (app == null) throw new GameFilesException("This device's storage can't be reached now.");
        write(gameDirFile(app), StorageChoice.gameDirText(this, folder));
    }

    private static File gameDirFile(String appFolder) {
        return new File(appFolder, "game_dir.txt");
    }

    @Override
    public boolean allFilesAccess() {
        return canGiveAccess() && Environment.isExternalStorageManager();
    }

    @Override
    public boolean canGiveAccess() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
    }

    @Override
    public boolean hasFolder(String path) {
        return new File(path).isDirectory();
    }

    @Override
    public long fileSize(String path) {
        File f = new File(path);
        return f.isFile() ? f.length() : -1;
    }

    @Override
    public String sharedStorage() {
        return Environment.getExternalStorageDirectory().getPath();
    }

    @Override
    public List<StorageChoice.Card> cards() {
        List<StorageChoice.Card> cards = new ArrayList<>();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return cards; // (no way to write to one there)
        for (StorageVolume v : context.getSystemService(StorageManager.class).getStorageVolumes()) {
            File top = v.getDirectory();
            if (v.isPrimary() || v.getUuid() == null || top == null || !Environment.MEDIA_MOUNTED.equals(v.getState())) continue;
            cards.add(new StorageChoice.Card(v.getUuid(), v.getDescription(context), top.getPath()));
        }
        return cards;
    }

    @Override
    public long preparedBytes() {
        return PrepareService.step(context).bytesThere();
    }

    @Override
    public long freeBytes(String path) {
        File there = new File(path);
        while (there != null && !there.exists()) there = there.getParentFile();
        try {
            return there == null ? -1 : new StatFs(there.getPath()).getAvailableBytes();
        } catch (IllegalArgumentException e) { // (the card went out meanwhile)
            return -1;
        }
    }

    /** Android's own sync, over every storage: Java can only do it for one open file at a time, and not for a rename. */
    static void flush() throws IOException {
        try {
            if (new ProcessBuilder("/system/bin/sync").start().waitFor() != 0) throw new IOException("sync failed");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("sync was interrupted", e);
        }
    }

    // ---- small files of the App's, whole or not at all

    /** The file's text; empty when there is none, or none that can be read. */
    static String text(File file) {
        if (!file.isFile()) return "";
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, file.getName() + " can't be read", e);
            return "";
        }
    }

    /** The file's first line alone; empty when there is none, or none that can be read. */
    static String firstLine(File file) {
        if (!file.isFile()) return "";
        try (BufferedReader in = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line = in.readLine();
            return line == null ? "" : line;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, file.getName() + " can't be read", e);
            return "";
        }
    }

    /** Through a file beside it, renamed over it in one step; no text deletes the file. */
    static void write(File file, String text) throws IOException {
        if (text.isEmpty()) {
            Files.deleteIfExists(file.toPath());
            return;
        }
        write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    static void write(File file, byte[] bytes) throws IOException {
        File whole = new File(file.getPath() + ".new");
        Files.write(whole.toPath(), bytes);
        Files.move(whole.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE);
    }
}
