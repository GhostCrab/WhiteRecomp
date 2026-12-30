// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import static org.junit.jupiter.api.Assertions.assertFalse;

import io.whiterecomp.android.core.Cutscenes.Language;
import io.whiterecomp.android.core.Cutscenes.Original;
import io.whiterecomp.android.core.Cutscenes.State;
import io.whiterecomp.android.core.SmallerCutscenes.Cutscene;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A handheld that waits for cutscenes from a PC: real files in a temporary folder, and what a test has it do meanwhile. */
final class CutsceneHandheld implements PcReceiver.Host, ModImport.Device, PcCutscenes.Device {
    static final CutsceneChoice FROM_PC = CutsceneChoice.NONE.sent(Language.ENGLISH);

    volatile Path game;
    final DownloadDevice records;
    volatile boolean plays, stopped;
    volatile long free = -1;
    volatile String refuses;
    volatile int told, paused;
    volatile Runnable onReceiving = () -> {}, onPause = () -> {}, onBegin = () -> {}, onEnded = () -> {};
    volatile long done, total;
    final List<String> ended = Collections.synchronizedList(new ArrayList<>());
    final List<Boolean> wrong = Collections.synchronizedList(new ArrayList<>());

    /** @param top a folder for it, which isn't there yet; the game in it has these originals, and stand-ins for the others */
    CutsceneHandheld(Path top, Language language, Original... originals) throws IOException {
        Files.createDirectories(top);
        game = Files.createDirectory(top.resolve("FINAL FANTASY XIII"));
        records = new DownloadDevice(top);
        MadeUpCutscenes.standIns(game, Language.values());
        for (Original original : originals) MadeUpCutscenes.original(original.in(game));
        Files.createDirectories(game.resolve(GameFiles.PROGRAM).getParent());
        Files.write(game.resolve(GameFiles.PROGRAM), new byte[9]);
        MadeUpCutscenes.indexes(game);
        wants(CutsceneChoice.NONE.sent(language));
    }

    void wants(CutsceneChoice choice) {
        records.record = "cutscenes=" + choice.text() + "\nstate=DONE\n";
    }

    State state(Original file) {
        return Cutscenes.look(game).there().get(file);
    }

    boolean has(Cutscene cutscene) {
        return Cutscenes.look(game).smaller().has(cutscene);
    }

    @Override
    public ModImport.Device device() {
        return this;
    }

    @Override
    public ModFolders folders() {
        throw new AssertionError("nothing goes to the Mods");
    }

    @Override
    public String begin(List<String> mods) {
        throw new AssertionError("no Mod comes");
    }

    @Override
    public PcCutscenes.Device cutscenes() {
        return this;
    }

    @Override
    public String beginCutscenes() {
        onBegin.run();
        return refuses;
    }

    @Override
    public void receiving(String what, long done, long total) {
        this.done = done;
        this.total = total;
        onReceiving.run();
    }

    @Override
    public String added(ModImport.Found found) {
        throw new AssertionError("no Mod comes");
    }

    @Override
    public void ended(String said, boolean isWrong) {
        wrong.add(isWrong);
        ended.add(said);
        onEnded.run();
    }

    @Override
    public String busy() {
        return null;
    }

    @Override
    public long freeBytes(Path folder) {
        return free;
    }

    @Override
    public boolean stopped() {
        return stopped;
    }

    @Override
    public boolean batteryLow() {
        return false;
    }

    @Override
    public void pause() {
        paused++;
        onPause.run();
        try {
            Thread.sleep(5);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public Path game() {
        return Files.exists(game) ? game : null;
    }

    @Override
    public boolean moves() {
        return true;
    }

    @Override
    public CutsceneChoice choice() {
        return CutscenesPage.wantedBy(GameDownload.last(records), Cutscenes.look(game));
    }

    @Override
    public boolean gameRuns() {
        return plays;
    }

    @Override
    public synchronized boolean unlessGameRuns(GameDownload.Change change) throws IOException {
        if (plays) return false;
        change.make();
        return true;
    }

    @Override
    public void flush() {}

    @Override
    public void smallerAreThere() {
        assertFalse(plays, "the game's own process writes its options now");
        told++;
    }
}
