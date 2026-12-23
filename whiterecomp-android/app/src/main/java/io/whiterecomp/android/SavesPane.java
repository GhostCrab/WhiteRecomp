// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync;
import io.whiterecomp.android.core.SaveBackups.Backup;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Settings' Saves tab, made of sections one below the other: the sync with Steam Cloud (SaveSyncSection), the game's Saves here and
 * on Steam (SaveListSection) and the Backups (BackupsSection). Here is what they share. Opening the tab, or coming back to it, asks Steam what it
 * has (SaveSync.look), which changes no Save; drawing it anew doesn't.
 */
final class SavesPane implements TabbedPage.Content {
    /** A part of the page. It reads what it shows each time it is shown, and leaves itself out when it has nothing to say. */
    interface Section {
        void show(LinearLayout pane);

        /**
         * The Player picked a folder in Android's picker, which a section opens with PickedTree.ask. Android may have ended the App
         * meanwhile, so all that is known of the asking is its {@code request}, which the section compares with its own.
         */
        default void picked(int request, PickedTree folder) {}
    }

    final Activity activity;
    final CloudSync sync;
    private final Runnable changed;
    private final List<Section> sections;
    private final BackupsSection backups;
    /** What the sections were last drawn into. */
    private LinearLayout pane;
    /** What was said there, for when it is drawn anew in place. */
    private String saidThere = "";
    private List<Backup> madeThere = Collections.emptyList();
    /** Drawn anew by something on it, not opened. */
    private boolean drawing;
    /** What came of the last press; it outlives the page being drawn anew, and is shown once. */
    private static String said = "";
    /** The Backups that this press made: the page offers to name them. */
    private static List<Backup> made = Collections.emptyList();
    /** (not the syncs' own thread: a Backup doesn't wait for Steam) */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> new Thread(work, "save-backups"));

    /**
     * @param saved the Launcher's saved state; null when it is opened afresh
     * @param changed the page is to be drawn anew
     */
    SavesPane(Activity activity, Bundle saved, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
        sync = SaveSync.of(activity);
        backups = new BackupsSection(this, saved);
        sections = List.of(new SaveSyncSection(this), new SaveListSection(this), backups);
    }

    @Override
    public void show(LinearLayout pane) {
        this.pane = pane;
        if (!drawing) SaveSync.look(activity.getApplicationContext());
        Ui.below(pane, Ui.heading(activity, "Saves"), 0);
        if (!said.isEmpty()) Ui.below(pane, Ui.warning(activity, said), 6);
        if (!made.isEmpty()) {
            List<Backup> these = made;
            Ui.below(pane, Ui.control(activity, 0, these.size() == 1 ? "Give it a name" : "Give them a name", Ui.Kind.TONAL,
                    () -> backups.askForName(sync.backups(), these)), 8);
        }
        saidThere = said;
        madeThere = made;
        said = "";
        made = Collections.emptyList();
        for (Section section : sections) section.show(pane);
    }

    void save(Bundle out) {
        backups.save(out);
    }

    /** The numbers of the Launcher's requests that are the sections': PlacePicker has 1 and 2. */
    void onActivityResult(int request, int result, Intent data) {
        PickedTree folder = PickedTree.from(activity, result, data);
        if (folder == null) return;
        // (later: the Launcher only comes forward after this, and draws the page anew then, without what was said before)
        new Handler(Looper.getMainLooper()).post(() -> {
            for (Section section : sections) section.picked(request, folder);
        });
    }

    /** Something that a section shows is another now. */
    void drawAnew() {
        drawing = true;
        changed.run();
        drawing = false;
    }

    /** The same while the Player may be amid it, which a sync that ends doesn't ask: what has the focus keeps it, and the page doesn't jump. */
    void drawAnewInPlace() {
        View focused = pane.findFocus();
        String name = focused == null ? null : name(focused);
        said = saidThere;
        made = madeThere;
        pane.removeAllViews();
        drawing = true;
        show(pane);
        drawing = false;
        if (name == null) return;
        for (int i = 0; i < pane.getChildCount(); i++) {
            View v = pane.getChildAt(i);
            if (v.isFocusable() && name.equals(name(v))) {
                v.requestFocus();
                return;
            }
        }
    }

    /** What a control is called, without its value: a row's is another once Steam has answered (Ui.row). */
    private static String name(View control) {
        return String.valueOf(control.getContentDescription()).split(": ")[0];
    }

    void drawAnewFromAnyThread() {
        activity.runOnUiThread(() -> {
            if (!activity.isDestroyed()) drawAnew();
        });
    }

    /** From any thread: the page is drawn anew with {@code what} at its top. */
    void say(String what) {
        say(what, Collections.emptyList());
    }

    /** @param made the Backups that this is about, which can be named there */
    void say(String what, List<Backup> made) {
        activity.runOnUiThread(() -> {
            said = what;
            SavesPane.made = made;
            if (!activity.isDestroyed()) drawAnew();
        });
    }

    /** One after the other, away from the thread that draws: whatever writes to the storage. */
    void work(Runnable work) {
        WORKER.execute(work);
    }

    String time(long at) {
        return time(activity, at);
    }

    static String time(Context context, long at) {
        return DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
    }
}
