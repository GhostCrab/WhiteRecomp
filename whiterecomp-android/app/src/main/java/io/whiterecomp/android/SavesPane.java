// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.text.format.DateUtils;
import android.widget.LinearLayout;
import io.whiterecomp.android.core.CloudSync;
import java.util.List;

/**
 * Settings' Saves tab, made of sections one below the other: the sync with Steam Cloud (SaveSyncSection), the game's Saves on
 * this device (SaveListSection) and those that were replaced (ReplacedSavesSection). Here is what they share.
 */
final class SavesPane implements TabbedPage.Content {
    /** A part of the page. It reads what it shows each time it is shown, and leaves itself out when it has nothing to say. */
    interface Section {
        void show(LinearLayout pane);
    }

    final Activity activity;
    final CloudSync sync;
    private final Runnable changed;
    private final List<Section> sections;
    /** What came of the last press; it outlives the page being drawn anew, and is shown once. */
    private static String said = "";

    /** @param changed the page is to be drawn anew */
    SavesPane(Activity activity, Runnable changed) {
        this.activity = activity;
        this.changed = changed;
        sync = SaveSync.of(activity);
        sections = List.of(new SaveSyncSection(this), new SaveListSection(this), new ReplacedSavesSection(this));
    }

    @Override
    public void show(LinearLayout pane) {
        Ui.below(pane, Ui.heading(activity, "Saves"), 0);
        if (!said.isEmpty()) Ui.below(pane, Ui.warning(activity, said), 6);
        said = "";
        for (Section section : sections) section.show(pane);
    }

    /** Something that a section shows is another now. */
    void drawAnew() {
        changed.run();
    }

    /** From any thread: the page is drawn anew with {@code what} at its top. */
    void say(String what) {
        activity.runOnUiThread(() -> {
            said = what;
            if (!activity.isDestroyed()) drawAnew();
        });
    }

    String time(long at) {
        return DateUtils.formatDateTime(activity, at, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
    }
}
