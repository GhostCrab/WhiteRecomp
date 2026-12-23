// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import io.whiterecomp.android.core.GameFiles;
import io.whiterecomp.android.core.GameMove;
import io.whiterecomp.android.core.StorageChoice;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Where the game goes: setup's Storage step and Settings' Storage tab. It shows the place the game has, the others that can
 * be chosen (the core's StorageChoice) and, while the files are being moved, how far that is.
 */
final class StoragePane implements TabbedPage.Content {
    private final DeviceStorage storage;
    private final PlacePicker picker;
    private final Runnable changed;
    private final MoveRecord moves;
    private View first;

    /** @param changed called when a move ended, for the page to be drawn anew */
    StoragePane(Activity a, DeviceStorage storage, PlacePicker picker, Runnable changed) {
        this.storage = storage;
        this.picker = picker;
        this.changed = changed;
        moves = new MoveRecord(a);
    }

    /** The first control in the pane; null when there is none. */
    View first() {
        return first;
    }

    @Override
    public void show(LinearLayout pane) {
        Context c = pane.getContext();
        first = null;
        Ui.below(pane, Ui.heading(c, "Where the game goes"), 0);
        if (!picker.problem().isEmpty()) Ui.below(pane, Ui.warning(c, picker.problem()), 6);
        Optional<GameMove> move = Optional.empty();
        try {
            move = GameMove.unfinished(moves);
        } catch (IOException e) {
            Ui.below(pane, Ui.warning(c, "The record of the last move can't be read."), 6);
        }
        if (move.isPresent()) showMove(pane, move.get());
        else showPlaces(pane);
    }

    // ---- the places

    private void showPlaces(LinearLayout pane) {
        Context c = pane.getContext();
        GameFiles game = GameFiles.look(storage);
        Ui.below(pane, Ui.body(c, line(game)), 6);
        if (game.state() == GameFiles.State.STORAGE_UNAVAILABLE) return;
        if (game.state() == GameFiles.State.NO_ACCESS) {
            add(pane, Ui.control(c, 0, "Allow access", Ui.Kind.TONAL, () -> picker.askForAccess(game.folder(), "the game's folder")), 10);
        }
        if (!StorageChoice.roomForBuild(storage)) {
            Ui.below(pane, Ui.warning(c, "The Build needs 1.2 GB of the device's own storage, wherever the game goes. There is less than that free now."), 6);
        }
        if (game.state().placed()) {
            Ui.below(pane, Ui.section(c, game.state() == GameFiles.State.THERE ? "Move it to" : "Or choose another place"), 18);
        }
        for (StorageChoice.Place place : StorageChoice.places(storage)) {
            if (game.state().placed() && place.folder().equals(game.folder())) continue;
            add(pane, Ui.row(c, place.name(), place.note(), place.free(), () -> picker.pick(place)), 8);
        }
        if (storage.canGiveAccess()) {
            String needs = storage.allFilesAccess() ? "" : " Needs \u201cAll files\u201d access.";
            add(pane, Ui.row(c, "Another folder", "Pick one on this device or its SD card." + needs, "", picker::pickFolder), 8);
        } else {
            Ui.below(pane, Ui.body(c, "An SD card or another folder needs Android 11 or newer."), 8);
        }
    }

    private static String line(GameFiles game) {
        switch (game.state()) {
            case STORAGE_UNAVAILABLE: return "This device's storage can't be reached now.";
            case NO_ACCESS: return "The game is in " + game.folder() + ", and WhiteRecomp no longer has the \u201cAll files\u201d access it needs there.";
            case PLACE_GONE: return "The game's place can't be reached now: " + game.folder() + ". Put its card back in, or choose another place.";
            case MISSING: return "The game goes here: " + game.folder();
            case THERE: return "The game is here: " + game.folder();
            default: return "It takes about 19 GB, and 43 GB more with its cutscenes.";
        }
    }

    private void add(LinearLayout pane, View control, int gap) {
        Ui.below(pane, control, gap);
        if (first == null) first = control;
    }

    // ---- a move

    private void showMove(LinearLayout pane, GameMove move) {
        Context c = pane.getContext();
        MoveService.Status now = MoveService.status();
        boolean switched = move.switched(GameFiles.look(storage).folder());
        Ui.below(pane, Ui.body(c, "From " + move.from() + "\nto " + move.to()), 6);
        TextView progress = Ui.below(pane, now.running() ? Ui.body(c, "") : Ui.warning(c, "The move stopped. " + now.problem()), 10);
        if (now.running()) {
            Ui.below(pane, Ui.body(c, switched ? "The game is in the new place already, and only the old files are left to delete."
                    : "You can play and use other apps meanwhile. Nothing is deleted before everything is over there."), 6);
            follow(progress, move);
        } else {
            add(pane, Ui.control(c, 0, "Continue the move", Ui.Kind.TONAL, () -> {
                MoveService.run(c);
                changed.run();
            }), 12);
        }
        if (switched && now.running()) return; // (the old files are being deleted, or wait for a game to end)
        add(pane, Ui.control(c, 0, switched ? "Use the old place again" : "Cancel the move", Ui.Kind.TONAL, () -> {
            MoveService.cancel(c);
            changed.run();
        }), 12);
    }

    /** Keeps {@code text} up to date while it is on the screen, and has the page drawn anew once the move ended or can't be taken back. */
    private void follow(TextView text, GameMove move) {
        boolean switched = move.switched(GameFiles.look(storage).folder());
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable look = new Runnable() {
            @Override
            public void run() {
                MoveService.Status now = MoveService.status();
                if (!now.running() || switched != move.switched(GameFiles.look(storage).folder())) {
                    changed.run();
                    return;
                }
                String line = switched || now.total() > 0 && now.done() == now.total() ? "Finishing\u2026 If the game is running, this waits until it is closed."
                        : now.total() == 0 ? "Getting ready\u2026"
                        : now.percent() + " %: " + StorageChoice.size(now.done()) + " of " + StorageChoice.size(now.total());
                // (only a new text: Android takes the same one for a change of the screen too, and what reads screens waits for a still one)
                if (!line.contentEquals(text.getText())) text.setText(line);
                handler.postDelayed(this, 500);
            }
        };
        text.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                handler.post(look);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                handler.removeCallbacksAndMessages(null);
            }
        });
        if (text.isAttachedToWindow()) handler.post(look); // (a tab picked on a page that is on the screen already)
    }
}
