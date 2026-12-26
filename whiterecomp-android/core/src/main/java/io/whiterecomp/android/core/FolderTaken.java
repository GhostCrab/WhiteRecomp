// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether the game took the Mods that are a folder of their own named in ff13.cfg (HD Textures, HD Fonts and GUI, Better Button
 * Icons), from its own log, as {@code mods/ModTaken} does for the changed set (the lines: docs/upstream-touchpoints.md). At Play the
 * App notes what it expects; after the game the log is read, and what it shows as not taken is kept for the page "Mods" until the
 * next start. A log that only doesn't name a Mod says so only if the game got as far as drawing.
 */
public final class FolderTaken {
    private static final String STARTED = "started";
    /** A movie's sound, which the game has once it draws: its pictures are textures. A game that ended before says nothing. */
    private static final String DRAWING = "xrc: xaudio2: Bink2 made a source voice";

    private final Path note;

    /** @param note a small file of the App's own */
    public FolderTaken(Path note) {
        this.note = note;
    }

    /**
     * A game starts. What is on and named in ff13.cfg is expected to be read.
     *
     * @param on the names of the Mods that are on, as the page has them
     * @param config ff13.cfg's text as the game gets it
     */
    public void started(List<String> on, String config) throws IOException {
        RuntimeConfig lines = new RuntimeConfig(config);
        String hd = lines.get("XRC_HD_DIR"), icons = lines.get("XRC_BUTTON_ICONS");
        List<String> expected = new ArrayList<>();
        for (String mod : on) {
            if (mod.equals("HD Textures") && hd != null) expected.add(mod + "\txrc: hd: " + hd.trim() + "/");
            if (mod.equals("HD Fonts and GUI") && hd != null) expected.add(mod + "\t hashes (" + hd.trim() + "/");
            if (mod.equals("Better Button Icons") && icons != null) {
                // (v0.0.43's words, then those since v0.0.44: a Build from the one plays on in an App for the other)
                expected.add(mod + "\txrc: button icons: on (" + icons.trim() + ")\txrc: button icons: imported ones found");
            }
        }
        if (expected.isEmpty()) {
            Files.deleteIfExists(note);
            return;
        }
        write(STARTED + "\n" + String.join("\n", expected));
    }

    /** The game that was started is over: what its log says is kept. A log older than the start leaves the note to wait. */
    public void look(Path log) throws IOException {
        List<String> noted = read();
        if (noted.isEmpty() || !noted.get(0).equals(STARTED)) return;
        if (!Files.exists(log) || Files.getLastModifiedTime(log).compareTo(Files.getLastModifiedTime(note)) < 0) return;
        Set<String> unseen = new LinkedHashSet<>(noted.subList(1, noted.size())), failed = new LinkedHashSet<>();
        boolean drawing = false;
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(Files.newInputStream(log), StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPLACE)))) {
            for (String line; (line = lines.readLine()) != null; ) {
                if (line.contains(DRAWING)) drawing = true;
                String read = line;
                unseen.removeIf(mod -> Arrays.stream(mod.split("\t")).skip(1).anyMatch(read::contains));
                if (line.contains("xrc: button icons: ") && line.endsWith(" not loaded")) failed.add("Better Button Icons");
            }
        }
        if (drawing) for (String mod : unseen) failed.add(mod.substring(0, mod.indexOf('\t')));
        if (failed.isEmpty()) Files.deleteIfExists(note);
        else write("missed\n" + String.join("\n", failed));
    }

    /** The Mods that the last start's game didn't take; empty when it did, or nothing is known. */
    public Set<String> missed() throws IOException {
        List<String> noted = read();
        return noted.isEmpty() || !noted.get(0).equals("missed") ? Collections.emptySet() : new LinkedHashSet<>(noted.subList(1, noted.size()));
    }

    /** Of those, the ones that are still on: a Mod switched off or removed since isn't complained of. */
    public Set<String> missed(List<String> on) throws IOException {
        Set<String> still = new LinkedHashSet<>(missed());
        still.retainAll(on);
        return still;
    }

    private List<String> read() throws IOException {
        try {
            return Files.readAllLines(note, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return Collections.emptyList();
        }
    }

    private void write(String text) throws IOException {
        Path whole = note.resolveSibling(note.getFileName() + ".new");
        Files.write(whole, (text + "\n").getBytes(StandardCharsets.UTF_8));
        Files.move(whole, note, StandardCopyOption.ATOMIC_MOVE);
    }
}
