// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.RandomizerMod;
import io.whiterecomp.android.core.mods.ModFiles;
import io.whiterecomp.android.core.mods.rando.Randomizer;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * What Play does for the Mods that change the game's data, between the saves' sync and the shaders: the changed set is looked
 * at again, and where it is out of date it is made first (ModService), with its progress to watch. When it can't be made, the
 * Player is asked whether to play without the Mod. With nothing to make, Play goes straight on.
 */
final class ModsAtPlay {
    /** The most often one press of Play has the set made again, when a making ends without saying why. */
    private static final int TRIES = 3;

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> without = new HashSet<>();
    private Object looking; // (the look that Play waits for; null when it waits for none)
    private Dialog shown;
    private ProgressMeter meter;
    private int tries;

    ModsAtPlay(Activity activity) {
        this.activity = activity;
    }

    /** The Mods that the Player chose to play without, this time. */
    Set<String> leftOut() {
        return without;
    }

    /** A new press of Play: what was left out the last time is wanted again. */
    void fresh() {
        without.clear();
    }

    /** No game follows: the Player left, or pressed Cancel. A making goes on. */
    void leave() {
        looking = null;
        if (shown != null) shown.dismiss();
        shown = null;
        meter = null;
        handler.removeCallbacksAndMessages(null);
    }

    /**
     * @param then gets the folder of the set the game is to read, empty for none, once it is known and made; never when the
     *             Player cancels
     */
    void get(Consumer<Optional<Path>> then) {
        if (looking != null) return; // (pressed twice)
        ModFiles files = ModWork.files(activity);
        try {
            if (files == null || files.idle()) {
                then.accept(Optional.empty());
                return;
            }
        } catch (IOException e) { // (an extra fails alone, but never the Randomizer unasked: its run's Saves)
            Log.w(LauncherActivity.TAG, "mods: the choices can't be read", e);
            if (without.contains(Randomizer.NAME) || !RandomizerMod.isOn(DeviceMods.store(activity))) {
                then.accept(Optional.empty());
            } else {
                looking = new Object();
                ask(looking, files, "Your choices on the Mods page can't be read. Is the device's storage full?", Randomizer.NAME, then);
            }
            return;
        }
        Object ticket = new Object();
        looking = ticket;
        tries = 0;
        handler.postDelayed(() -> {
            if (looking == ticket && shown == null) waiting();
        }, 300);
        step(ticket, files, then);
    }

    /** The game's settings couldn't be written and the Randomizer is on (the core's Mods.writeLinesForPlay): the same question. */
    void unwritten(Runnable again) {
        ModFiles files = ModWork.files(activity);
        String words = files == null ? "" : "\n\n" + files.withoutWords(Randomizer.NAME);
        ConfirmDialog.showUnasked(activity, "Play without the " + Randomizer.NAME + "?",
                "This mod couldn't be made ready. The game's settings can't be written. Is the device's storage full?" + words,
                "Play without it", "Cancel", () -> {
                    without.add(Randomizer.NAME);
                    again.run();
                });
    }

    private void step(Object ticket, ModFiles files, Consumer<Optional<Path>> then) {
        Set<String> leftOut = new HashSet<>(without);
        new Thread(() -> {
            ModFiles.State state = null;
            Optional<Path> set = Optional.empty();
            try {
                state = files.state(leftOut);
                if (state == ModFiles.State.CURRENT) set = files.usable(leftOut);
            } catch (IOException | RuntimeException e) {
                Log.w(LauncherActivity.TAG, "mods: the files can't be looked at", e);
            }
            ModFiles.State found = state;
            Optional<Path> usable = set;
            handler.post(() -> {
                if (looking != ticket) return;
                if (found == ModFiles.State.CURRENT || found == ModFiles.State.NOTHING) {
                    leave();
                    then.accept(usable);
                    return;
                }
                if (!ModService.status().running()) {
                    UpdateInstaller.takeBack(activity); // (the game that follows would end it anyway)
                    String why = ModWork.whyNot(activity);
                    if (found == null || why != null || ++tries > TRIES) {
                        String problem = why == null ? "They can't be looked at. Is the device's storage full?"
                                : "That can't be done while " + why + ".";
                        ask(ticket, files, problem, null, then);
                        return;
                    }
                    try {
                        ModService.run(activity, leftOut);
                    } catch (IllegalStateException e) { // (the App just left the screen: no game follows then)
                        Log.i(LauncherActivity.TAG, "mods: the files can't be made now", e);
                        leave();
                        return;
                    }
                }
                watch(ticket, files, then);
            });
        }, "mod-files-play").start();
    }

    private void watch(Object ticket, ModFiles files, Consumer<Optional<Path>> then) {
        if (looking != ticket) return;
        ModService.Status now = ModService.status();
        if (now.running()) {
            if (meter != null) {
                meter.show(now.paused() ? "Paused: the battery is low" : "", now.percent() + " %", now.done(), now.total());
            }
            handler.postDelayed(() -> watch(ticket, files, then), 300);
        } else if (!now.problem().isEmpty()) {
            ask(ticket, files, now.problem(), now.mod(), then);
        } else {
            step(ticket, files, then);
        }
    }

    private void waiting() {
        LinearLayout about = Ui.column(activity);
        meter = new ProgressMeter(about, 0);
        meter.line.setVisibility(View.GONE); // (the question says it)
        shown = ConfirmDialog.waitFor(activity, "Getting your mods ready", "The game starts by itself when this is done.", about);
        shown.setOnCancelListener(d -> leave());
    }

    private void ask(Object ticket, ModFiles files, String problem, String mod, Consumer<Optional<Path>> then) {
        if (shown != null) shown.dismiss();
        shown = null;
        meter = null;
        String name = mod;
        try {
            if (name == null) name = String.join(" and ", files.wantedNames());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "mods: the choices can't be read", e);
            name = "mods";
        }
        String words = files.withoutWords(mod);
        String text = (mod != null ? "This mod" : "What they change") + " couldn't be made ready. " + problem + (words.isEmpty() ? "" : "\n\n" + words);
        shown = ConfirmDialog.showUnasked(activity, "Play without the " + name + "?", text, "Play without it", "Cancel", () -> {
            if (looking != ticket) return;
            try {
                if (mod != null) without.add(mod);
                else without.addAll(files.wantedNames());
            } catch (IOException e) { // (the next look finds the same, and goes on without asking again)
                Log.w(LauncherActivity.TAG, "mods: the choices can't be read", e);
                without.add(Randomizer.NAME);
            }
            shown = null;
            looking = null;
            get(then);
        });
        shown.setOnCancelListener(d -> leave());
    }
}
