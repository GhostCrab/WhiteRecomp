// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.SystemClock;
import android.util.Log;
import io.whiterecomp.android.core.GameDownload;
import io.whiterecomp.android.core.MeteredQuestion;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import java.util.OptionalLong;

/**
 * The questions about a metered connection that the downloads under way ask (the core's MeteredQuestion), in the Launcher's
 * process. A service begins one with each run of its download, and ends it with that. LauncherActivity puts an open one over
 * whatever page it shows, while it is in front ({@link Asking}); with the App out of sight the service's notification says that it waits (WorkService).
 */
final class Metered {
    enum What {
        /** Also for what the Build needs, where that is fetched beside it (PrepareService.bytesBesideTheDownload). */
        GAME(MeteredQuestion.ofTheGame(0)),
        CUTSCENES("Download the cutscenes over this connection?"),
        PREPARE("Download what the Build needs over this connection?"),
        UPDATE("Download the new WhiteRecomp over this connection?");

        final String question;

        What(String question) {
            this.question = question;
        }
    }

    /** What a page says of a download that asks. */
    static final String WAITS = MeteredQuestion.WAITS;
    private static final long LOOKED_AT_MILLIS = 250;
    private static final Map<What, MeteredQuestion> UNDER_WAY = new EnumMap<>(What.class);
    private static long lookedAt = -LOOKED_AT_MILLIS;
    private static boolean metered;

    private Metered() {}

    /** A run of that download begins. */
    static synchronized MeteredQuestion begin(Context anyContext, What what, MeteredQuestion.Kept yes) {
        Context context = anyContext.getApplicationContext();
        MeteredQuestion question = new MeteredQuestion(() -> now(context), yes);
        UNDER_WAY.put(what, question);
        return question;
    }

    /** That run is over: an open question of its goes from the screen. */
    static synchronized void end(What what, MeteredQuestion question) {
        UNDER_WAY.remove(what, question);
    }

    // (a question is only looked at without this class's lock: it takes the lock itself, to look at the connection)
    private static synchronized MeteredQuestion underWay(What what) {
        return UNDER_WAY.get(what);
    }

    /** A no to that download's open question. False when there is none. */
    static boolean decline(What what) {
        MeteredQuestion question = underWay(what);
        if (question != null) question.no();
        return question != null && question.declined();
    }

    /** Whether the game's download comes upon this connection in a moment too: its question is for both. */
    private static boolean gameAsksNext() {
        MeteredQuestion game = underWay(What.GAME);
        return game != null && game.unanswered() && DownloadService.status().stage() == GameDownload.Stage.DOWNLOADING;
    }

    static boolean asks(What what) {
        MeteredQuestion question = underWay(what);
        return question != null && question.open().isPresent();
    }

    /** Whether Android calls the connection there is now metered. Every piece of a download asks this, so Android is asked four times a second at most. */
    static synchronized boolean now(Context context) {
        long time = SystemClock.elapsedRealtime();
        if (time - lookedAt >= LOOKED_AT_MILLIS) {
            ConnectivityManager network = context.getSystemService(ConnectivityManager.class);
            NetworkCapabilities now = network.getNetworkCapabilities(network.getActiveNetwork());
            // (Android's own isActiveNetworkMetered says yes when there is no connection at all: that one is waited for, not asked about)
            metered = now != null && !now.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
            lookedAt = time;
        }
        return metered;
    }

    /** The open question on the Launcher's screen. */
    static final class Asking {
        private final Activity activity;
        private MeteredQuestion shown;
        private Dialog dialog;

        Asking(Activity activity) {
            this.activity = activity;
        }

        /** Shows an open question, and takes one away that isn't any more. For the Launcher to call again and again while it is in front. */
        void look() {
            if (shown != null) {
                if (shown.open().isPresent()) return;
                leave();
            }
            for (What what : What.values()) {
                MeteredQuestion question = underWay(what);
                OptionalLong left = question == null ? OptionalLong.empty() : question.open();
                if (!left.isPresent() || what == What.PREPARE && gameAsksNext()) continue;
                ask(what, question, left.getAsLong());
                return;
            }
        }

        private void ask(What what, MeteredQuestion question, long left) {
            Log.i(LauncherActivity.TAG, "asks about a metered connection: " + what + ", " + left + " bytes");
            shown = question;
            String title = what == What.GAME ? MeteredQuestion.ofTheGame(PrepareService.bytesBesideTheDownload(activity)) : what.question;
            dialog = ConfirmDialog.showUnasked(activity, title, MeteredQuestion.text(left), "Download", "Not now", () -> {
                Log.i(LauncherActivity.TAG, "metered connection: yes");
                try {
                    question.yes();
                    MeteredQuestion prepare = underWay(What.PREPARE);
                    // (its yes is kept already: taken now, its own question doesn't come up until Prepare looks again)
                    if (what == What.GAME && prepare != null && PrepareService.bytesBesideTheDownload(activity) > 0) prepare.yes();
                } catch (IOException e) {
                    Log.w(LauncherActivity.TAG, "the yes can't be kept", e);
                }
            });
            dialog.setOnCancelListener(d -> {
                Log.i(LauncherActivity.TAG, "metered connection: no");
                question.no();
                if (what == What.GAME) PrepareService.declineWithTheGame(activity);
            });
        }

        /** The Launcher goes from the front: the question stays open, and comes again with it. */
        void leave() {
            if (dialog != null) dialog.dismiss();
            dialog = null;
            shown = null;
        }
    }
}
