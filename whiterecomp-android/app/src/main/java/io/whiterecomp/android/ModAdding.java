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
    private String problem = "";
    private boolean gone;

    /** @param changed called when there is something else to say, or an import began */
    ModAdding(Activity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
    }

    /** Why the last press didn't add anything; empty when nothing is wrong. */
    String problem() {
        return problem;
    }

    void close() {
        gone = true;
        if (open != null) open.dismiss();
    }

    void ask() {
        problem = "";
        String why = DeviceMods.busy(activity, ImportService.running());
        if (why != null) {
            tell(why);
            return;
        }
        open = ConfirmDialog.show(activity, "Add a mod",
                "Pick the file as you downloaded it from Nexus, or the folder you unpacked it into. WhiteRecomp tells by what is in it which mod it is.",
                List.of(new ConfirmDialog.Choice("A folder", () -> pick(FOLDER)), new ConfirmDialog.Choice("A file", () -> pick(FILE))));
    }

    private void pick(int request) {
        Intent picker = request == FOLDER ? new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                : new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            activity.startActivityForResult(picker, request);
        } catch (ActivityNotFoundException e) {
            tell("This device has no file picker.");
        }
    }

    void onActivityResult(int request, int result, Intent data) {
        if (request != FILE && request != FOLDER || result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        look(data.getData(), request == FOLDER);
    }

    /** What was picked, or a folder the App offered: looked at, asked about, added. */
    void look(Uri picked, boolean folder) {
        problem = "";
        String busy = DeviceMods.busy(activity, ImportService.running());
        if (busy != null) {
            tell(busy);
            return;
        }
        Handler screen = new Handler(Looper.getMainLooper());
        Dialog looking = ConfirmDialog.show(activity, "Looking at it", "WhiteRecomp is looking at what is in there.", Collections.emptyList());
        open = looking;
        new Thread(() -> {
            String said = null, question = null, explanation = null;
            try (ModSource source = PickedMod.open(activity, picked, folder)) {
                ModImport imports = new ModImport(DeviceMods.folders(activity), device());
                ModImport.Found found = imports.look(source);
                long free = imports.freeBytes();
                question = "Add " + found.mod() + "?";
                explanation = "It takes " + ModImport.size(found.bytes()) + (free < 0 ? "." : ", and " + ModImport.size(free) + " are free.")
                        + (found.there() > 0 ? " " + ModImport.size(found.there()) + " of it is here already, and isn't unpacked again." : "");
            } catch (ModRefused e) {
                said = e.getMessage();
            } catch (IOException e) {
                Log.w(LauncherActivity.TAG, "what was picked can't be read", e);
                said = "What you picked can't be read. Copy it to this device first, for example to Download.";
            }
            String wrong = said, ask = question, about = explanation;
            screen.post(() -> {
                if (gone || open != looking || !looking.isShowing()) return; // (left meanwhile)
                looking.dismiss();
                if (wrong != null) {
                    open = ConfirmDialog.show(activity, "That can't be added", wrong, Collections.emptyList());
                    return;
                }
                open = ConfirmDialog.show(activity, ask, about, "Add it", () -> {
                    String why = ImportService.add(activity, picked, folder);
                    if (why != null) tell(why);
                    else changed.run();
                });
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
        problem = text;
        changed.run();
    }
}
