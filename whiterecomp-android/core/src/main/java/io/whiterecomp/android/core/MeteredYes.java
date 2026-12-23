// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The Player's yes to a metered connection (MeteredQuestion), in a small file: it names the download that it is for, so it holds
 * after a pause or a restart of the App, and for no other download. The game's own download keeps its yes in its record (GameDownload).
 */
public final class MeteredYes implements MeteredQuestion.Kept {
    private final Path file;
    private final String download;

    /** @param download what is downloaded, like its files' SHA-256 */
    public MeteredYes(Path file, String download) {
        this.file = file;
        this.download = download;
    }

    @Override
    public boolean yes() {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).equals(download);
        } catch (IOException e) {
            return false; // (there is none)
        }
    }

    /** One that is cut short names no download, and so is asked for again. */
    @Override
    public void keepYes() throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, download.getBytes(StandardCharsets.UTF_8));
    }

    /** The download is over. */
    public void forget() throws IOException {
        Files.deleteIfExists(file);
    }
}
