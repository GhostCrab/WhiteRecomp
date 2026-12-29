// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.util.Log;
import io.whiterecomp.android.core.FolderTaken;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.HdTextures;
import io.whiterecomp.android.core.KeptLog;
import io.whiterecomp.android.core.Mods;
import io.whiterecomp.android.core.Translations;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.ModTaken;
import io.whiterecomp.android.core.mods.ModTurn;
import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The App's side of the changed set of the game's data (the core's ModFiles): where it is, what it must not be made beside,
 * and the look that is taken after a change, after a game and as the Launcher comes forward, on a thread of its own. What that
 * look finds to do, ModService does. The same look reads in the game's log whether it took the set (the core's ModTaken).
 */
final class ModWork {
    private static final ExecutorService LOOKS = Executors.newSingleThreadExecutor(run -> new Thread(run, "mod-files"));

    private ModWork() {}

    /** Null while there is no game to make anything from, or the App's folder on shared storage can't be reached. */
    static ModFiles files(Context c) {
        DeviceStorage storage = new DeviceStorage(c);
        GameFiles game = GameFiles.look(storage);
        File folder = c.getExternalFilesDir(null);
        if (game.state() != GameFiles.State.THERE || folder == null) return null;
        RuntimeConfigFile config = new RuntimeConfigFile(folder, () -> GameProcess.running(c));
        Mods.Store record = DeviceMods.store(c);
        HdTextures hd = DeviceMods.hdTextures(c);
        return new ModFiles(folder.toPath(), ModFiles.in(Paths.get(game.folder()), hd::copy), ModFiles.sources(config, record, new Translations(DeviceMods.folders(c), record), DeviceMods.folders(c)),
                path -> storage.freeBytes(path.toString()));
    }

    static ModTaken taken(Context c) {
        return new ModTaken(new File(c.getFilesDir(), "mods-taken.txt").toPath());
    }

    static FolderTaken folderTaken(Context c) {
        return new FolderTaken(new File(c.getFilesDir(), "mods-folders-taken.txt").toPath());
    }

    /** Why the files can't be made now (the core's ModTurn); null when they can, also while a PC sends cutscenes (ModTurn.whyNotReceive). */
    static String whyNot(Context c) {
        return ModTurn.whyNot(new ModTurn.Busy(GameProcess.runsOrStarts(c), BuildService.running(c) || PrepareService.status().running(),
                ShaderService.running(), Updates.status().stage() == Updates.Stage.INSTALLING,
                MoveService.status().running() || DownloadService.status().running(), ImportService.changesMods()));
    }

    /**
     * Something may have changed: a set that is out of date is made anew, or goes. With a game running, a Build or other work,
     * that waits for another look.
     */
    static void look(Context context) {
        Context c = context.getApplicationContext();
        LOOKS.execute(() -> {
            try {
                File folder = c.getExternalFilesDir(null);
                if (folder != null && !GameProcess.running(c)) {
                    folderTaken(c).look(KeptLog.gameLog(folder.toPath()));
                    if (!folderTaken(c).missed().isEmpty()) Log.w(LauncherActivity.TAG, "mods: the last game didn't take " + folderTaken(c).missed());
                    taken(c).look(KeptLog.gameLog(folder.toPath()));
                    String refused = taken(c).problem(); // (the page says only that)
                    if (refused != null) Log.w(LauncherActivity.TAG, "mods: the last game didn't take them: " + refused);
                }
                ModFiles files = files(c);
                if (files == null) return;
                ModFiles.State state = files.state(Collections.emptySet());
                // (what was said of a making and of a start goes with what it was said about)
                if (state == ModFiles.State.NOTHING || state == ModFiles.State.CURRENT) ModService.forgetProblem();
                if (state == ModFiles.State.NOTHING || state == ModFiles.State.TO_REMOVE) taken(c).forget();
                if (state == ModFiles.State.NOTHING || state == ModFiles.State.CURRENT || whyNot(c) != null) return;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    try {
                        ModService.run(c, Collections.emptySet());
                    } catch (IllegalStateException e) { // (Android 12 and newer: a service may not start from the background)
                        Log.i(LauncherActivity.TAG, "mods: the files are made when the App is opened", e);
                    }
                });
            } catch (IOException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "mods: the files can't be looked at", e);
            }
        });
    }
}
