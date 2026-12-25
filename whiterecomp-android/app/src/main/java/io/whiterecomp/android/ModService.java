// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.LauncherPage;
import io.whiterecomp.android.core.fetch.StoppedException;
import io.whiterecomp.android.core.mods.ModFiles;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/**
 * Makes the changed set of the game's data (the core's ModFiles), or removes it, with the App out of sight and the screen off
 * (WorkService). It ends between two entries, leaving nothing, when a game, a Build, a preparing of shaders or a move of the
 * game's files begins; it is made another time then. While the battery is low with no charger, it waits.
 */
public final class ModService extends WorkService {
    private static final String WITHOUT = "without";
    private static final int NOTICE = 12;

    /**
     * @param problem why the last making left nothing; empty when nothing is wrong
     * @param mod the Mod it was about; null when it was about the game's files or this device's storage
     */
    record Status(boolean running, int done, int total, boolean paused, String problem, String mod) {
        int percent() {
            return WorkService.percent(done, total);
        }
    }

    private static final Status IDLE = new Status(false, 0, 0, false, "", null);
    private static volatile Status status = IDLE;

    static Status status() {
        return status;
    }

    /** Does what the choices ask for now, without the Mods named, unless that is happening already. */
    static void run(Context context, Set<String> without) {
        if (status.running()) return;
        status = new Status(true, 0, 0, false, "", null);
        try {
            context.startForegroundService(new Intent(context, ModService.class).putExtra(WITHOUT, without.toArray(new String[0])));
        } catch (IllegalStateException e) {
            status = IDLE;
            throw e;
        }
    }

    static synchronized void forgetProblem() {
        if (!status.running()) status = IDLE;
    }

    public ModService() {
        super("mods", "Making the Mods' files", 11, "Making the Mods' files");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        Set<String> without = new HashSet<>();
        String[] named = intent == null ? null : intent.getStringArrayExtra(WITHOUT);
        if (named != null) for (String mod : named) without.add(mod);
        perform(startId, () -> {
            Status ended = make(without);
            status = ended;
            if (!LauncherActivity.playerIsHere()) tell(ended);
        });
        return START_NOT_STICKY;
    }

    private Status make(Set<String> without) {
        long began = SystemClock.elapsedRealtime();
        try {
            ModFiles files = ModWork.files(this);
            if (files == null) return IDLE;
            files.make(without, this::at);
            Log.i(LauncherActivity.TAG, "mods: the files are made, after " + (SystemClock.elapsedRealtime() - began) + " ms, "
                    + files.archives().size() + " archives changed");
            return IDLE;
        } catch (StoppedException e) {
            Log.i(LauncherActivity.TAG, "mods: making the files was stopped, to be done another time");
            return IDLE;
        } catch (ModFiles.Failed e) {
            Log.w(LauncherActivity.TAG, "mods: " + e.getMessage(), e);
            return new Status(false, 0, 0, false, e.getMessage(), e.mod());
        } catch (IOException | RuntimeException e) {
            Log.w(LauncherActivity.TAG, "mods: the files can't be made", e);
            return new Status(false, 0, 0, false, "The Mods' files couldn't be made. Is the device's storage full?", null);
        }
    }

    private void at(int done, int total) throws StoppedException {
        while (!stop && ModWork.whyNot(this) == null && BuildService.batteryLow(this)) {
            status = new Status(true, done, total, true, "", null);
            keepAwake(false);
            update(status.percent());
            SystemClock.sleep(5000);
        }
        if (stop || ModWork.whyNot(this) != null) throw new StoppedException();
        keepAwake(true);
        status = new Status(true, done, total, false, "", null);
        update(status.percent());
    }

    @Override
    String text(int percent) {
        return status.paused() ? "Paused: the battery is low" : super.text(percent);
    }

    /** A game that begins takes the files' place: what was made is nothing to wait for then. */
    private void tell(Status ended) {
        String title = ended.problem().isEmpty() ? "The Mods' files are ready" : "The Mods' files couldn't be made";
        String text = ended.problem().isEmpty() ? "They count the next time the game starts." : ended.problem();
        Notifications.tell(this, NOTICE, "mods-over", "Making the Mods' files is over", title, text, LauncherPage.MODS);
    }
}
