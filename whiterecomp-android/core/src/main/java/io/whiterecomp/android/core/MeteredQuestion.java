// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.util.OptionalLong;

/**
 * The question before a download over a metered connection, one that may use up the Player's data plan. Each run of a download has
 * one of these, and asks it before every piece ({@link #mayDownload}). While the answer is false nothing is downloaded, and the
 * download waits: for a yes, which holds for that download from then on, for a no, which ends the run, or for another connection,
 * which takes the question back. So a download that slips from Wi-Fi onto a metered connection asks too.
 *
 * <p>Beside the game's first download, what the Build needs is fetched too (SetupFlow): the game's question is then for both ({@link #yesToBoth}).
 *
 * <p>The game's download and repair (GameDownload), Prepare and an update of the App ask. The saves' sync doesn't: it is small.
 */
public final class MeteredQuestion {
    /** The connection that there is now. */
    public interface Connection {
        /** Whether Android calls it metered. Not when there is none. */
        boolean metered();
    }

    /** Where the yes for one download is kept. */
    public interface Kept {
        boolean yes();

        void keepYes() throws IOException;
    }

    /** The yes to the question of one download that is for another one too, whose own question it answers. */
    public static Kept yesToBoth(Kept asked, Kept other) {
        return new Kept() {
            @Override
            public boolean yes() {
                return asked.yes();
            }

            @Override
            public void keepYes() throws IOException {
                other.keepYes();
                asked.keepYes();
            }
        };
    }

    /** What a page says of a download that asks. */
    public static final String WAITS = "This connection is metered. The download goes on with your yes, or by itself over another one.";
    private static final long NOT_ASKED = -1;

    private final Connection connection;
    private final Kept kept;
    private boolean yes;
    private boolean no;
    private long left = NOT_ASKED;

    public MeteredQuestion(Connection connection, Kept kept) {
        this.connection = connection;
        this.kept = kept;
        yes = kept.yes();
    }

    /**
     * Whether the connection there is now may be used. If not, the Player is asked. From any thread.
     *
     * @param bytes how much is still to come
     */
    public synchronized boolean mayDownload(long bytes) {
        if (no) return false;
        boolean metered = connection.metered();
        if (metered && !yes) yes = kept.yes(); // (said to another question meanwhile)
        boolean may = yes || !metered;
        left = may ? NOT_ASKED : bytes;
        return may;
    }

    /** While the Player is asked: how much is still to come. */
    public synchronized OptionalLong open() {
        return left == NOT_ASKED ? OptionalLong.empty() : OptionalLong.of(left);
    }

    /** @throws IOException when it can't be kept: it holds for this run all the same */
    public synchronized void yes() throws IOException {
        if (left == NOT_ASKED) return;
        yes = true;
        left = NOT_ASKED;
        kept.keepYes();
    }

    /** The download has to end, and to leave things as they were. */
    public synchronized void no() {
        if (left == NOT_ASKED) return; // (it goes on over another connection already)
        no = true;
        left = NOT_ASKED;
    }

    /** Whether the Player said no. */
    public synchronized boolean declined() {
        return no;
    }

    /** Whether it asks on a metered connection, or will. */
    public synchronized boolean unanswered() {
        return !yes && !no;
    }

    // ---- for the Player

    /**
     * The title of the question about the game's download.
     *
     * @param forTheBuild how much of what is to come is what the Build needs
     */
    public static String ofTheGame(long forTheBuild) {
        return "Download the game" + (forTheBuild > 0 ? " and what its Build needs" : "") + " over this connection?";
    }

    /** What the question says below its title. */
    public static String text(long bytes) {
        return "Android says that this connection is metered: it may cost money or use up a data plan. There are " + size(bytes)
                + " still to come. Without your yes, nothing is downloaded over it.";
    }

    private static String size(long bytes) {
        long megabytes = (bytes + 999_999) / 1_000_000;
        return megabytes < 1000 ? megabytes + " MB" : StorageChoice.sizeRoundedUp(bytes);
    }
}
