// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import io.whiterecomp.android.core.mods.ModTurn;
import io.whiterecomp.android.core.GameFilesException;
import io.whiterecomp.android.core.GameMove;
import java.io.IOException;

/**
 * Moves the game's files (the core's GameMove) with the App out of sight and the screen off (WorkService): 62 GB onto an SD card
 * take an hour or more. The Launcher reads how far it is from {@link #status}. Whatever ends it, the move's record stays. The Launcher continues it the next time it is in front; after a
 * problem that it showed (a card that is out, no room left) the Player does, or an App started afresh.
 */
public final class MoveService extends WorkService {
    private static final String CANCEL = "cancel";

    /**
     * @param running the files are being moved, or a move is being taken back
     * @param problem why the last run ended without having moved everything; empty when nothing is wrong
     */
    record Status(boolean running, long done, long total, String problem) {
        int percent() {
            return WorkService.percent(done, total);
        }
    }

    private static final Status IDLE = new Status(false, 0, 0, "");
    private static volatile Status status = IDLE;

    static Status status() {
        return status;
    }

    /** A move is about to be begun, which can take some seconds: from here on nothing else begins that needs the game's files to stay. */
    static void begins() {
        status = new Status(true, 0, 0, "");
    }

    /** It isn't after all. */
    static void beginsNot() {
        status = IDLE;
    }

    /** Starts the move whose record GameMove.begin left, or goes on with it. */
    static void run(Context context) {
        status = new Status(true, 0, 0, "");
        context.startForegroundService(new Intent(context, MoveService.class));
    }

    /** Ends the move and takes it back (GameMove.cancel says what that means after the switch). */
    static void cancel(Context context) {
        status = new Status(true, 0, 0, "");
        context.startForegroundService(new Intent(context, MoveService.class).setAction(CANCEL));
    }

    /** Whether the game's folder may be getting its new name right now: a game started then would lose it. */
    static boolean renames(Context context) {
        if (!status.running()) return false;
        try {
            return GameMove.unfinished(new MoveRecord(context)).map(GameMove::renames).orElse(false);
        } catch (IOException e) {
            return false;
        }
    }

    /** Goes on with a move that was cut short, unless something is wrong with it that the Player was told about. True when it did. */
    static boolean continueUnfinished(Context context) {
        if (status.running() || ImportService.holds(ModTurn.Work.GAME_FILES) || !status.problem().isEmpty()) return false;
        try {
            if (!GameMove.unfinished(new MoveRecord(context)).isPresent()) return false;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the move's record can't be read", e);
            return false;
        }
        run(context);
        return true;
    }

    private volatile boolean cancelling;

    public MoveService() {
        super("move", "Moving the game", 2, "Moving FINAL FANTASY XIII");
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        show(0);
        boolean cancel = intent != null && CANCEL.equals(intent.getAction());
        cancelling = cancel;
        stop = cancel; // (ends the run before it in the queue; a new one starts only when none runs)
        perform(startId, () -> {
            Status ended = move(cancel);
            if (cancel || !cancelling) status = ended; // (else it still runs, for the Player: the way back comes next)
            Log.i(LauncherActivity.TAG, "the game's move: " + ended);
        });
        return START_NOT_STICKY;
    }

    private Status move(boolean cancel) {
        MoveDevice device = new MoveDevice(this, () -> stop);
        try {
            if (cancel) {
                GameMove.cancel(device);
                return IDLE;
            }
            GameMove.Outcome outcome = GameMove.run(device, this::copied);
            Log.i(LauncherActivity.TAG, "the game's move ended: " + outcome);
            return IDLE;
        } catch (IOException e) {
            Log.w(LauncherActivity.TAG, "the game's move ended", e);
            return new Status(false, status.done(), status.total(), problem(e));
        }
    }

    /** What Android says about a file only makes sense with a word about it. */
    private static String problem(IOException e) {
        return e instanceof GameFilesException ? e.getMessage() : "A file couldn't be copied: " + e.getMessage();
    }

    private void copied(long done, long total) {
        Status now = new Status(true, done, total, "");
        status = now;
        if (!stop) update(now.percent());
    }
}
