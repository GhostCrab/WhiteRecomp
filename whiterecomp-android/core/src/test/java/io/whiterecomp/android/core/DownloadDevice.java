// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertFalse;

import io.whiterecomp.android.core.steam.SteamAccount;
import io.whiterecomp.android.core.steam.SteamPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/** A device with real files in a temporary folder, for the game's download and all that changes the game's cutscenes. */
final class DownloadDevice implements GameDownload.Device {
    /** The App's folder on shared storage: the game is in "FINAL FANTASY XIII" in it. */
    final Path appFolder;
    /** What happens before the device is asked anything or told anything about its files or records. */
    Runnable before = () -> {};

    /** Whether a line about a file found whole counts as something that {@link #before} is run before: a repair has over a hundred alike. */
    boolean checkedCounts = true;

    String record = "";
    String checked = "";
    long free = Long.MAX_VALUE;
    long forTheBuild;
    volatile boolean gameRuns;
    volatile boolean stopped;
    volatile boolean metered;
    /** Of the run that is under way. */
    volatile MeteredQuestion question;
    /** What happens meanwhile, whenever the download waits. */
    volatile Runnable whileWaiting = () -> {};
    /** What happens whenever it is looked whether a game runs. */
    volatile Runnable whenAsked = () -> {};
    /** The smaller cutscenes that come after it, as DownloadService knows them; null for none. */
    CutsceneConversion.Records conversion;
    private long after;
    int cutscenesTold;
    boolean toldOfSmaller;
    final AtomicInteger pauses = new AtomicInteger();

    DownloadDevice(Path appFolder) {
        this.appFolder = appFolder;
    }

    /** One run of the download that was begun, as DownloadService does it. */
    void run(SteamPort steam, SteamAccount account, GameDownload.Progress progress) throws IOException {
        after = conversion == null ? 0 : CutsceneConversion.toCome(conversion, this, appFolder.resolve(GameFiles.FOLDER));
        question = new MeteredQuestion(() -> metered, conversion == null ? GameDownload.meteredYes(this) : CutsceneConversion.meteredYes(conversion, this));
        GameDownload.run(this, steam, account, progress);
    }

    @Override
    public GameFiles.Storage storage() {
        return new GameFiles.Storage() {
            @Override
            public String appFolder() {
                return appFolder.toString().replace('\\', '/');
            }

            @Override
            public String chosenFolder() {
                return "";
            }

            @Override
            public boolean allFilesAccess() {
                return true;
            }

            @Override
            public boolean hasFolder(String path) {
                return Files.isDirectory(Path.of(path));
            }

            @Override
            public long fileSize(String path) {
                return Path.of(path).toFile().isFile() ? Path.of(path).toFile().length() : -1;
            }
        };
    }

    @Override
    public long freeBytes(Path folder) {
        return free;
    }

    @Override
    public long bytesForTheBuild() {
        return forTheBuild;
    }

    @Override
    public boolean gameRuns() {
        whenAsked.run();
        return gameRuns;
    }

    @Override
    public boolean unlessGameRuns(GameDownload.Change change) throws IOException {
        if (gameRuns) return false;
        change.make();
        return true;
    }

    @Override
    public boolean stopped() {
        return stopped || question.declined();
    }

    @Override
    public boolean mayDownload(long left) {
        return question.mayDownload(left + after);
    }

    @Override
    public void pause(long millis) {
        pauses.incrementAndGet();
        whileWaiting.run();
    }

    @Override
    public void flush() {}

    @Override
    public void cutscenesAreThere(boolean smaller) {
        assertFalse(gameRuns, "the game's own process writes its options now");
        before.run();
        cutscenesTold++;
        toldOfSmaller = smaller;
    }

    @Override
    public void smallerIsDamaged(Cutscenes.Language language) throws IOException {
        before.run();
        if (conversion != null) CutsceneConversion.repair(conversion, this, language);
    }

    @Override
    public String download() {
        return record;
    }

    @Override
    public void download(String text) {
        before.run();
        record = text;
    }

    @Override
    public String checked() {
        return checked;
    }

    @Override
    public void addChecked(String line) {
        if (checkedCounts) before.run();
        checked += line + "\n";
    }

    @Override
    public void clearChecked() {
        before.run();
        checked = "";
    }
}
