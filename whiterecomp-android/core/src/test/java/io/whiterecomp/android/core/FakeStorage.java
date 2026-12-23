// SPDX-License-Identifier: GPL-3.0-or-later
// A device's storage in memory, for the tests of what the core decides from it.
package io.whiterecomp.android.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class FakeStorage implements StorageChoice.Device {
    static final String APP = "/storage/emulated/0/Android/data/io.whiterecomp.android/files";
    static final String CARD = "/storage/721F-BB8D";
    static final String PROGRAM = "/white_data/prog/win/bin/ffxiiiimg.exe";

    String appFolder = APP;
    String chosenFolder = "";
    boolean allFilesAccess;
    boolean canGiveAccess = true;
    final Set<String> folders = new HashSet<>();
    final Map<String, Long> files = new HashMap<>();
    final List<StorageChoice.Card> cards = new ArrayList<>();
    final Map<String, Long> free = new HashMap<>(); // (by the start of a path)

    long preparedBytes;

    /** A folder that holds the game. */
    void gameIn(String folder) {
        folders.add(folder);
        files.put(folder + PROGRAM, 37_270_016L);
    }

    @Override
    public String appFolder() {
        return appFolder;
    }

    @Override
    public String chosenFolder() {
        return chosenFolder;
    }

    @Override
    public boolean allFilesAccess() {
        return allFilesAccess;
    }

    @Override
    public boolean hasFolder(String path) {
        return folders.contains(path);
    }

    @Override
    public long fileSize(String path) {
        // (as Android does it: without the access other folders are seen, the files in them aren't)
        return allFilesAccess || path.startsWith(APP) ? files.getOrDefault(path, -1L) : -1;
    }

    @Override
    public boolean canGiveAccess() {
        return canGiveAccess;
    }

    @Override
    public String sharedStorage() {
        return "/storage/emulated/0";
    }

    @Override
    public List<StorageChoice.Card> cards() {
        return cards;
    }

    @Override
    public long preparedBytes() {
        return preparedBytes;
    }

    @Override
    public long freeBytes(String path) {
        return free.entrySet().stream().filter(e -> path.startsWith(e.getKey())).mapToLong(Map.Entry::getValue).findFirst().orElse(-1);
    }
}
