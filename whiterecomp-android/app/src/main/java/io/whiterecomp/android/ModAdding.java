// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import io.whiterecomp.android.core.ModImport;
import io.whiterecomp.android.core.ModRefused;
import io.whiterecomp.android.core.ModSource;
import io.whiterecomp.android.core.StorageChoice;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/**
 * "Add a mod": from the press to the import. The Player chooses a file or a folder, Android's picker gives it, a thread of its own looks
 * at what is in it, and a question says which Mod it is and what it takes in space before ImportService adds it.
 */
final class ModAdding {
    private static final int FILE = 11;
    private static final int FOLDER = 12;

    private final Activity activity;
    private final Runnable changed;
    private Dialog open; // (the last question; null: none yet)
    private boolean gone;

    /** @param changed called when an import began */
    ModAdding(Activity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
    }

    void close() {
        gone = true;
        if (open != null) open.dismiss();
    }

    void ask() {
        String why = DeviceMods.busy(activity, ImportService.running());
        if (why != null) {
            tell(why);
            return;
        }
        open = ConfirmDialog.show(activity, "Add a mod",
                "Pick the file as you downloaded it, or the folder you unpacked it into. WhiteRecomp sees which mod it is.",
                List.of(new ConfirmDialog.Choice("A folder", () -> pick(FOLDER)), new ConfirmDialog.Choice("A file", () -> pick(FILE))));
    }

    /** For a Mod that is a folder alone: the picker at once. */
    void askFolder() {
        String why = DeviceMods.busy(activity, ImportService.running());
        if (why != null) tell(why);
        else pick(FOLDER);
    }

    private void pick(int request) {
        Intent picker = request == FOLDER ? new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            activity.startActivityForResult(picker, request);
        } catch (ActivityNotFoundException e) {
            tell("This device has no app to pick files with.");
        }
    }

    void onActivityResult(int request, int result, Intent data) {
        if (request != FILE && request != FOLDER || result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        look(data.getData(), request == FOLDER);
    }

    /** What was picked, or a folder the App offered: looked at, asked about, added. */
    void look(Uri picked, boolean folder) {
        String busy = DeviceMods.busy(activity, ImportService.running());
        if (busy != null) {
            tell(busy);
            return;
        }
        Handler screen = new Handler(Looper.getMainLooper());
        Dialog looking = ConfirmDialog.show(activity, "Looking at it\u2026", "A large file takes a moment.", Collections.emptyList());
        open = looking;
        new Thread(() -> {
            String said = null, room = null, mod = null, explanation = null;
            boolean moves = false;
            try (ModSource source = PickedMod.open(activity, picked, folder)) {
                ModImport imports = new ModImport(DeviceMods.folders(activity), device());
                ModImport.Found found = imports.look(source);
                long free = imports.freeBytes(found);
                String elsewhere = imports.elsewhere(found);
                mod = found.mod();
                moves = found.moves();
                room = imports.tooLittleSpace(found);
                boolean again = DeviceMods.folders(activity).find(found.folder()).isPresent();
                explanation = "It takes " + ModImport.size(found.bytes()) + (found.moves()
                        ? " and needs no more room: your folder is moved into WhiteRecomp, and is gone from where it lies now."
                        : free < 0 ? "." : ", and " + StorageChoice.size(free) + " are free there.")
                        + (elsewhere == null ? "" : " " + elsewhere)
                        + (found.about().isEmpty() ? "" : " " + found.about())
                        + (found.there() > 0 ? " " + ModImport.size(found.there()) + " of it is here already, so that part is quick." : "")
                        + (again ? " It takes the place of the one you have." : "");
            } catch (ModRefused e) {
                said = e.getMessage();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "what was picked can't be read", e);
                said = "It can't be read. Copy it to this device first, for example into the Download folder.";
            }
            String wrong = said, tooLittle = room, found = mod, about = explanation;
            boolean moved = moves;
            screen.post(() -> {
                if (gone || open != looking || !looking.isShowing()) return; // (left meanwhile)
                looking.dismiss();
                if (wrong != null) {
                    // (it comes up by itself: a press that was meant for something else leaves it)
                    open = ConfirmDialog.showUnasked(activity, "That can't be added", wrong, "Pick another", "Close", this::ask);
                    return;
                }
                if (tooLittle != null) {
                    open = ConfirmDialog.tell(activity, "Not enough room", tooLittle);
                    return;
                }
                Runnable add = () -> {
                    String why = ImportService.add(activity, picked, folder, found);
                    if (why != null) tell(why);
                    else changed.run();
                };
                // (what takes the Player's folder away has its focus on leaving it: the question comes up by itself)
                if (moved) open = ConfirmDialog.showUnasked(activity, "Move " + found + " in?", about, "Move it in", "Cancel", add);
                else open = ConfirmDialog.show(activity, "Add " + found + "?", about, "Add it", add);
            });
        }, "mod-look").start();
    }

    /** For a look alone: it asks neither whether something is in the way, nor to stop. */
    private ModImport.Device device() {
        return new ModImport.Device() {
            @Override
            public String busy() {
                return null;
            }

            @Override
            public long freeBytes(java.nio.file.Path folder) {
                return new DeviceStorage(activity).freeBytes(folder.toString());
            }

            @Override
            public boolean moves() {
                return new DeviceStorage(activity).allFilesAccess();
            }

            @Override
            public java.nio.file.Path game() {
                return DeviceMods.game(activity);
            }

            @Override
            public boolean stopped() {
                return false;
            }

            @Override
            public boolean batteryLow() {
                return false;
            }

            @Override
            public void pause() {}
        };
    }

    private void tell(String text) {
        open = ConfirmDialog.tell(activity, "No mod can be added now", text);
    }
}
