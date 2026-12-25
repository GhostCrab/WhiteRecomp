// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import io.whiterecomp.android.core.CharacterModels;
import io.whiterecomp.android.core.GameCombinations;
import io.whiterecomp.android.core.ModelsMod;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.HdFonts;
import io.whiterecomp.android.core.HdTextures;
import io.whiterecomp.android.core.ModFolders;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.mods.ModTurn;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** The device as the core's Mods need it: their folders on the storages, their record, and the Mods themselves. */
final class DeviceMods {
    private DeviceMods() {}

    static ModFolders folders(Context c) {
        List<String> apps = new ArrayList<>();
        for (File folder : c.getExternalFilesDirs(null)) { // (null: a card that is out)
            if (folder != null) apps.add(folder.getPath());
        }
        String game = GameFiles.look(new DeviceStorage(c)).folder();
        return new ModFolders(ModFolders.places(game, apps));
    }

    /** What the Player chose on the Mods page, in the App's private folder. */
    static Mods.Store store(Context c) {
        File file = new File(c.getFilesDir(), "mods.txt");
        return new Mods.Store() {
            @Override
            public String read() {
                return DeviceStorage.text(file);
            }

            @Override
            public void write(String text) throws IOException {
                DeviceStorage.write(file, text);
            }
        };
    }

    static HdTextures hdTextures(Context c) {
        ModFolders folders = folders(c);
        Mods.Store store = store(c);
        return new HdTextures(folders, store, new HdFonts(folders, store));
    }

    /** The game's folder; null while there is no game there. */
    static Path game(Context c) {
        GameFiles game = GameFiles.look(new DeviceStorage(c));
        return game.state() == GameFiles.State.THERE ? Paths.get(game.folder()) : null;
    }

    /** The models that Mods bring, as the shaders need them; none while they can't be read. */
    static GameCombinations.Models models(Context c) {
        ModFolders folders = folders(c);
        Mods.Store store = store(c);
        List<GameCombinations.Model> on = new ArrayList<>(), installed = new ArrayList<>();
        for (CharacterModels.Kind kind : CharacterModels.Kind.values()) {
            ModelsMod mod = new ModelsMod(kind, folders, store);
            try {
                List<GameCombinations.Model> models = mod.models();
                installed.addAll(models);
                if (mod.on()) on.addAll(models);
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "a Mod's models can't be read: " + mod.name(), e);
            }
        }
        return new GameCombinations.Models(on, installed);
    }

    /**
     * What an add or a removal that was cut off left (the core's ModImport.sweep), on a thread of its own: so that nothing of it
     * takes room without a button that frees it. As the App starts and as the Mods page opens.
     */
    static void sweep(Context context) {
        Context c = context.getApplicationContext();
        new Thread(() -> {
            try {
                new ModImport(folders(c), null).sweep();
            } catch (IOException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "mods: what a cut-off add or removal left can't be cleared", e);
            }
        }, "mod-sweep").start();
    }

    static Mods mods(Context c, RuntimeConfigFile config) {
        return Mods.of(config, folders(c), store(c), SaveSync.of(c));
    }

    /** The other work of the App's that runs now, and the import itself where {@code importing} (the core's ModTurn). */
    static Set<ModTurn.Work> running(Context c, boolean importing) {
        Set<ModTurn.Work> running = EnumSet.noneOf(ModTurn.Work.class);
        if (GameProcess.runsOrStarts(c)) running.add(ModTurn.Work.GAME);
        if (BuildService.running(c) || PrepareService.status().running()) running.add(ModTurn.Work.BUILD);
        if (ShaderService.running()) running.add(ModTurn.Work.SHADERS);
        if (Updates.status().stage() == Updates.Stage.INSTALLING) running.add(ModTurn.Work.UPDATE);
        if (MoveService.status().running() || DownloadService.status().running()) running.add(ModTurn.Work.GAME_FILES);
        if (ModService.status().running()) running.add(ModTurn.Work.MAKING_THE_SET);
        if (importing) running.add(ModTurn.Work.IMPORT);
        return running;
    }

    /** Why a Mod can't be added or removed now; null when it can. */
    static String busy(Context c, boolean importing) {
        return ModTurn.whyNotImport(running(c, importing));
    }
}
