// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import io.whiterecomp.android.core.files.Sha1;
import io.whiterecomp.android.core.steam.DepotFile;
import io.whiterecomp.android.core.steam.DepotFile.Chunk;
import io.whiterecomp.android.core.steam.SteamException;
import io.whiterecomp.android.core.steam.SteamPort;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Steam's copy of a small game, in chunks of up to 1 MB as Steam makes them, which counts what is fetched of it. */
final class FakeDepot implements SteamPort.Depot {
    static final int CHUNK = 1 << 20;
    static final String PROGRAM = GameFiles.PROGRAM;
    static final String ZONE = "white_data/zone/white_z000u_img.win32.bin";
    static final String MOVIE = "white_data/movie/z000_us.win32.wmp";
    static final String JAPANESE_MOVIE = "white_data/movie/z000.win32.wmp";

    interface Fault {
        /** What comes in place of the chunk; the chunk itself for no fault. */
        byte[] of(Chunk chunk, byte[] whole) throws SteamException;
    }

    final Map<String, byte[]> contents = new LinkedHashMap<>();
    final List<String> fetched = Collections.synchronizedList(new ArrayList<>());
    volatile Fault fault = (chunk, whole) -> whole;
    /** Where each chunk is: a copy of its own would keep every file twice. */
    private final Map<String, Place> chunks = new HashMap<>();

    private record Place(byte[] file, int at, int length) {
        byte[] bytes() {
            return Arrays.copyOfRange(file, at, at + length);
        }
    }

    private final List<DepotFile> files = new ArrayList<>();

    /** The program comes first in Steam's list, as it may. */
    FakeDepot() {
        add(PROGRAM, 300_000, 1);
        add(ZONE, 3 * CHUNK + 1234, 2);
        add(MOVIE, MadeUpCutscenes.file(3, CHUNK, CHUNK + 83)); // (3 chunks)
        add("white_data/movie/z000_1_us.win32.wmp", 16, 4); // (the game's own placeholder)
        add("steam_appid.txt", 6, 5);
        add("empty.txt", 0, 6);
    }

    /** The same cutscene with the other voices: 2 chunks. */
    FakeDepot withJapanese() {
        add(JAPANESE_MOVIE, MadeUpCutscenes.file(8, CHUNK + 1000));
        return this;
    }

    private static final Map<Cutscenes.Language, FakeDepot> WITH_ALL = new HashMap<>(); // (making one takes longer than a test)

    /** The same one each time, with every original of that language, 1 chunk and a little more each, and one of the other: real ones have as few as 44. */
    static synchronized FakeDepot withAll(Cutscenes.Language language) {
        return WITH_ALL.computeIfAbsent(language, l -> {
            FakeDepot depot = new FakeDepot().withJapanese();
            for (Cutscenes.Original original : Cutscenes.ALL) {
                if (original.language() == l && !depot.contents.containsKey(original.name())) depot.with(original);
            }
            return depot;
        });
    }

    /** Those originals alone, beside z000's English one. */
    FakeDepot with(Cutscenes.Original... originals) {
        for (Cutscenes.Original original : originals) add(original.name(), MadeUpCutscenes.file(9 + files.size(), CHUNK + 1000));
        return this;
    }

    private void add(String name, int size, int seed) {
        byte[] bytes = new byte[size];
        new Random(seed).nextBytes(bytes);
        add(name, bytes);
    }

    private void add(String name, byte[] bytes) {
        int size = bytes.length;
        contents.put(name, bytes);
        List<Chunk> parts = new ArrayList<>();
        for (int at = 0; at < size; at += CHUNK) {
            byte[] part = Arrays.copyOfRange(bytes, at, Math.min(size, at + CHUNK));
            chunks.put(Sha1.of(part), new Place(bytes, at, part.length));
            parts.add(new Chunk(Sha1.of(part), at, part.length));
        }
        files.add(new DepotFile(name, size, size == 0 ? "" : Sha1.of(bytes), parts));
    }

    @Override
    public List<DepotFile> files() {
        return files;
    }

    /** Where a chunk of that file is, for a fault of its own. */
    boolean in(String name, Chunk chunk) {
        return files.stream().filter(f -> f.name().equals(name)).anyMatch(f -> f.chunks().contains(chunk));
    }

    @Override
    public byte[] chunk(Chunk chunk) throws SteamException {
        byte[] bytes = fault.of(chunk, chunks.get(chunk.sha1()).bytes());
        fetched.add(chunk.sha1());
        return bytes;
    }

    @Override
    public void close() {}
}
