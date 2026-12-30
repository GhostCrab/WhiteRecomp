// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.util.Log;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.ImportedMod;
import io.whiterecomp.android.core.StorageChoice;
import java.io.File;
import java.io.IOException;
import java.util.Optional;

/**
 * Choosing where the game goes, from a press on a place to the place being in use: "All files" access where the place needs it
 * (asked for only then), Android's folder picker for a folder of the Player's, what to do with files the game already has, and
 * the change itself. Setup and Settings' Storage tab both choose through it (StoragePane).
 *
 * <p>Both of Android's screens open over the Launcher, which Android may end meanwhile: what was being chosen is kept in the
 * Launcher's saved state.
 */
final class PlacePicker {
    private static final int FOLDER = 1;
    private static final int ACCESS = 2;
    /** In {@link #waiting}: no folder yet, the folder picker is next. */
    private static final String PICKER = "";

    private final Activity activity;
    private final DeviceStorage storage;
    private final Runnable changed;
    /** The folder that waits for the access: the game's on a card, or the picked one; PICKER before one is picked; null for none. */
    private String waiting;
    private String problem = "";
    private Dialog open; // (the last question; null: none yet)

    /** @param changed called when the place, or what there is to say about it, is another */
    PlacePicker(Activity activity, DeviceStorage storage, Bundle saved, Runnable changed) {
        this.activity = activity;
        this.storage = storage;
        this.changed = changed;
        if (saved != null) waiting = saved.getString("waitingPlace");
    }

    void save(Bundle out) {
        out.putString("waitingPlace", waiting);
    }

    /** The Launcher goes, with a rotation too: a question over it would outlive it. */
    void close() {
        if (open != null) open.dismiss();
    }

    /** Why the last choice didn't work, for the Player; empty when it did. */
    String problem() {
        return problem;
    }

    void pick(StorageChoice.Place place) {
        if (downloads()) return;
        problem = "";
        if (place.needsAccess()) {
            askForAccess(place.folder(), "\u201c" + place.name() + "\u201d");
        } else {
            use(place);
        }
    }

    void pickFolder() {
        if (downloads()) return;
        problem = "";
        // (every folder worth picking needs it, and asked for afterwards it would come as a surprise)
        if (storage.allFilesAccess()) openPicker();
        else askForAccess(PICKER, "a folder of yours", "then come back to pick the folder");
    }

    private void openPicker() {
        open(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), FOLDER, "This device has no folder picker.");
    }

    /** The files can't go anywhere while they are being written: the Player is told so. */
    private boolean downloads() {
        if (MoveService.status().running()) return true; // (it was begun just now, and the page shows it in a moment)
        if (ImportService.toldToWait(activity, ModTurn.Work.GAME_FILES)) return true; // (a Mod goes to the storage where the game is)
        if (!DownloadService.status().running()) return false;
        tell("The game is being downloaded or repaired now. Pause that on the Steam page first.");
        return true;
    }

    /**
     * The access is there by now, unless it was taken away with the picker open. What waits for it then is the folder as it was
     * picked: only with the access does the App see whether it is the game's own.
     */
    private void picked(String path) {
        StorageChoice.Place place = StorageChoice.folder(storage, path);
        if (place.needsAccess()) askForAccess(path, "\u201c" + place.name() + "\u201d");
        else use(place);
    }

    /** For the place the game is in already, after the access was taken away. */
    void askForAccess(String folder, String name) {
        askForAccess(folder, name, "then come back");
    }

    /** @param next what the Player does once it is switched on */
    private void askForAccess(String folder, String name, String next) {
        open = ConfirmDialog.show(activity, "Allow \u201cAll files\u201d access?",
                "WhiteRecomp can use " + name + " only with this access. Switch it on in Android's settings, which open next, " + next + ". App storage works without it.",
                "Open settings", () -> {
                    waiting = folder;
                    Uri app = Uri.parse("package:" + activity.getPackageName());
                    try {
                        activity.startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app), ACCESS);
                    } catch (ActivityNotFoundException e) { // (some systems have only the list of all apps)
                        open(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION), ACCESS,
                                "This device has no settings page for \u201cAll files\u201d access.");
                    }
                });
    }

    private void open(Intent page, int request, String whenThereIsNone) {
        try {
            activity.startActivityForResult(page, request);
        } catch (ActivityNotFoundException e) {
            waiting = null;
            tell(whenThereIsNone);
        }
    }

    void onActivityResult(int request, int result, Intent data) {
        if (request == FOLDER && result == Activity.RESULT_OK && data != null && data.getData() != null) {
            Uri tree = data.getData();
            Optional<String> path = StorageChoice.pickedPath(storage, tree.getAuthority(), DocumentsContract.getTreeDocumentId(tree));
            if (path.isPresent()) picked(path.get());
            else tell("That folder isn't on this device or its SD card. Pick another.");
        }
        if (request == ACCESS && waiting != null) {
            String folder = waiting;
            waiting = null;
            if (!storage.allFilesAccess()) tell("Android didn't give the access, so nothing was changed.");
            else if (folder.equals(PICKER)) openPicker();
            else use(place(folder));
        }
    }

    /** The place of {@code folder}, looked at again now that the App sees what is in it. */
    private StorageChoice.Place place(String folder) {
        return StorageChoice.places(storage).stream().filter(p -> p.folder().equals(folder)).findFirst()
                .orElseGet(() -> StorageChoice.folder(storage, folder));
    }

    private void use(StorageChoice.Place place) {
        GameFiles now = GameFiles.look(storage);
        long bytes = 0;
        try {
            if (now.state().placed()) bytes = GameMove.bytesIn(now.folder());
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's folder can't be read", e);
        }
        StorageChoice.Question question = StorageChoice.question(now, bytes, place);
        if (question == StorageChoice.Question.NONE) {
            // (a picked folder says only now how much room it has)
            if (place.kind() != StorageChoice.Kind.FOLDER || place.folder().equals(now.folder())) change(now, place);
            else open = ConfirmDialog.show(activity, "Use \u201c" + place.name() + "\u201d?",
                    (place.free().isEmpty() ? "" : place.free() + ". ") + place.note() + " The game goes here: " + place.folder(),
                    "Use it", () -> change(now, place));
        } else if (question == StorageChoice.Question.USE_THE_GAME_THERE) {
            open = ConfirmDialog.show(activity, "Use the game in \u201c" + place.name() + "\u201d?",
                    "The files in the old place stay there and keep taking up " + StorageChoice.size(bytes) + ": " + now.folder(),
                    "Use it", () -> change(now, place));
        } else {
            open = ConfirmDialog.show(activity, "Move the game to \u201c" + place.name() + "\u201d?",
                    StorageChoice.size(bytes) + " to move" + (place.free().isEmpty() ? "" : ", " + place.free() + " there") + ". It goes on while you play or use other apps, and the game stays where it is until everything is over there. "
                            + "\u201cDon't move\u201d changes only the place: the old files stay, and the game has to be downloaded again."
                            + modsStay(),
                    "Move", () -> move(now, place), "Don't move", () -> change(now, place));
        }
    }

    /** The Mods' files don't move with the game: they are found on whichever storage they lie. */
    private String modsStay() {
        boolean any = DeviceMods.mods(activity, new RuntimeConfigFile(activity.getExternalFilesDir(null), () -> GameProcess.running(activity)))
                .all().stream().anyMatch(mod -> mod instanceof ImportedMod && ((ImportedMod) mod).installed());
        return any ? "\n\nMods that you added stay where they are, and work from there." : "";
    }

    private void move(GameFiles from, StorageChoice.Place to) {
        // (asked again at "Move": the question may have been up while a mod or a download was begun)
        if (downloads()) return;
        MoveService.begins();
        Context app = activity.getApplicationContext();
        new Thread(() -> { // (the converter may take some seconds to end, and the files are counted)
            String wrong = "";
            try {
                ConversionService.beside(app, () -> GameMove.begin(new MoveRecord(app), from.folder(), to.folder()));
            } catch (IOException e) {
                wrong = e.getMessage();
            } catch (RuntimeException e) { // (else it would be about to begin for ever)
                Log.e(LauncherActivity.TAG, "the move can't be begun", e);
                wrong = "Something went wrong. Try again.";
            }
            String why = wrong;
            activity.runOnUiThread(() -> begun(app, why));
        }, "move-begins").start();
    }

    /** @param wrong why it wasn't; empty when it was */
    private void begun(Context app, String wrong) {
        try {
            if (wrong.isEmpty()) MoveService.run(app);
            else MoveService.beginsNot();
        } catch (IllegalStateException e) { // (the Player left the App meanwhile, and Android starts nothing then)
            Log.w(LauncherActivity.TAG, "the move goes on when the App is in front again", e);
            MoveService.beginsNot();
        }
        if (activity.isDestroyed()) return;
        if (wrong.isEmpty()) changed.run();
        else tell(wrong);
    }

    private void change(GameFiles from, StorageChoice.Place to) {
        File folder = new File(to.folder());
        try {
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("no folder");
            File.createTempFile("write-check", null, folder).delete(); // (a card can be write-protected)
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "can't write to " + folder, e);
            tell("WhiteRecomp can't write there: " + to.folder());
            return;
        }
        try {
            storage.choose(to.folder());
            if (!from.folder().equals(to.folder())) new File(from.folder()).delete(); // (only a folder that is empty goes)
            Log.i(LauncherActivity.TAG, "the game's place: " + to.folder());
            changed.run();
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's place can't be kept", e);
            tell("The choice couldn't be saved.");
        }
    }

    private void tell(String text) {
        problem = text;
        changed.run();
    }
}
