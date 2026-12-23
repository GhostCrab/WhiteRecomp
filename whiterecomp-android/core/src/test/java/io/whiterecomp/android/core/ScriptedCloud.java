// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.CloudFile;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamException.Kind;
import io.whiterecomp.android.core.steam.SteamPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A Steam Cloud in memory, which can lose the connection at the call a test names. */
final class ScriptedCloud implements SteamPort.Cloud {
    record File(byte[] bytes, long changedAt) {}

    final Map<String, File> files = new TreeMap<>();
    /** The connection goes at this call of a kind ("files", "download", "upload"), counted from 1. */
    String breaksAt = "";
    /** What happens elsewhere while a save is on its way here. */
    Runnable whileDownloading = () -> {};
    /** What happens there once a save was downloaded, and before anything else is asked. */
    Runnable onceDownloaded = () -> {};
    /** What a download gives instead of what is there. */
    byte[] garbled;
    /** Its list goes on naming what an upload replaces, until {@link #listCatchesUp}. */
    boolean listsLate;
    private final Map<String, File> stillListed = new TreeMap<>();
    private final Map<String, Integer> calls = new TreeMap<>();

    void put(String name, byte[] bytes, long changedAt) {
        files.put(name, new File(bytes, changedAt));
    }

    byte[] bytes(String name) {
        return files.get(name).bytes();
    }

    void listCatchesUp() {
        listsLate = false;
        stillListed.clear();
    }

    int calls(String kind) {
        return calls.getOrDefault(kind, 0);
    }

    void forgetCalls() {
        calls.clear();
    }

    /** As new. */
    void reset() {
        files.clear();
        listCatchesUp();
        forgetCalls();
        breaksAt = "";
    }

    private void called(String kind) throws SteamException {
        int n = calls.merge(kind, 1, Integer::sum);
        if (!breaksAt.equals(kind + " " + n)) return;
        breaksAt = "";
        throw new SteamException(Kind.NO_CONNECTION, "scripted");
    }

    @Override
    public List<CloudFile> files() throws SteamException {
        called("files");
        List<CloudFile> list = new ArrayList<>();
        files.forEach((name, now) -> {
            File f = stillListed.getOrDefault(name, now);
            list.add(new CloudFile(name, f.bytes().length, Sha1.of(f.bytes()), f.changedAt()));
        });
        return list;
    }

    @Override
    public byte[] download(CloudFile file) throws SteamException {
        called("download");
        whileDownloading.run();
        byte[] bytes = garbled != null ? garbled : bytes(file.name()).clone();
        onceDownloaded.run();
        return bytes;
    }

    @Override
    public void upload(String name, byte[] bytes, long changedAt) throws SteamException {
        called("upload");
        if (listsLate && files.containsKey(name)) stillListed.putIfAbsent(name, files.get(name));
        put(name, bytes.clone(), changedAt);
    }
}
