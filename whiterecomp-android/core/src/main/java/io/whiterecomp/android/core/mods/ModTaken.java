// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.mods;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.List;

/**
 * Whether the game took the set, from its own log (the lines: docs/upstream-touchpoints.md). At Play the App notes which
 * archives the set it names changes; after the game the log is read, and what it says is kept for the page "Mods" until the
 * next start. A Runtime that ignores the line of ff13.cfg, as an old one could, shows as not taken.
 */
public final class ModTaken {
    private static final String STARTED = "started";
    private static final String TAKEN = "taken";
    private static final String NOT_TAKEN = "not taken: ";
    private static final String LINE = "xrc: mods: ";
    /** A line that only a game that got going writes: without it a short log says nothing. */
    private static final String GOING = "xrc: gamepads: ";

    private final Path note;

    /** @param note a small file of the App's own */
    public ModTaken(Path note) {
        this.note = note;
    }

    /** A game starts with these archives changed; with none, nothing is waited for. */
    public void started(List<String> archives) throws IOException {
        if (archives.isEmpty()) forget();
        else write(STARTED + "\n" + String.join("\n", archives));
    }

    public void forget() throws IOException {
        Files.deleteIfExists(note);
    }

    /**
     * The game that was started is over: what its log says is kept. A log that shows no game, or one older than the start,
     * leaves the note to wait.
     */
    public void look(Path log) throws IOException {
        List<String> noted = read();
        if (noted.size() < 2 || !noted.get(0).equals(STARTED)) return;
        if (!Files.exists(log) || Files.getLastModifiedTime(log).compareTo(Files.getLastModifiedTime(note)) < 0) return;
        List<String> archives = noted.subList(1, noted.size());
        boolean going = false, took = false;
        String refused = null;
        try (BufferedReader lines = new BufferedReader(new InputStreamReader(Files.newInputStream(log), StandardCharsets.ISO_8859_1))) {
            for (String line; (line = lines.readLine()) != null; ) {
                if (line.contains(GOING)) going = true;
                int at = line.indexOf(LINE);
                if (at < 0) continue;
                String says = line.substring(at + LINE.length());
                if (says.contains("not used") || says.contains("is missing") || says.contains("is not for this archive")
                        || says.contains("no game-data mods")) {
                    refused = says;
                } else if (archives.stream().anyMatch(says::contains) && (says.contains("with its mods") || says.contains(" read with "))) {
                    took = true;
                }
            }
        }
        if (refused != null) write(NOT_TAKEN + refused);
        else if (took) write(TAKEN);
        else if (going) write(NOT_TAKEN + "the game's log doesn't name the Mods' files");
    }

    /** Why the last start's game didn't take the set; null when it did, or nothing is known. */
    public String problem() throws IOException {
        List<String> noted = read();
        return !noted.isEmpty() && noted.get(0).startsWith(NOT_TAKEN) ? noted.get(0).substring(NOT_TAKEN.length()) : null;
    }

    private List<String> read() throws IOException {
        try {
            return Files.readAllLines(note, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            return Collections.emptyList();
        }
    }

    private void write(String text) throws IOException {
        Files.createDirectories(note.getParent());
        Path whole = note.resolveSibling(note.getFileName() + ".new");
        Files.write(whole, (text + "\n").getBytes(StandardCharsets.UTF_8));
        Files.move(whole, note, StandardCopyOption.ATOMIC_MOVE);
    }
}
