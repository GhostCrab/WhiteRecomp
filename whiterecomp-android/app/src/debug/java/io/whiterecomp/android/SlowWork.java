// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.StrictMode;

/**
 * Debug APK only: has Android log each time the screen's thread reads or writes a file, with how long the thread was held up (tag
 * "StrictMode", "~duration=12 ms"). A list of 13 MB was once loaded there as Play was pressed, and only a reviewer saw it. Small settings
 * files are read there all the time, so nothing is forbidden: the device checks judge by the time (screen_not_held_up in device-checks/adb.sh).
 *
 * A provider, since Android starts those before anything else of the App, with no line in what is shipped. In the main process alone:
 * the game's own thread is the Runtime's business.
 */
public final class SlowWork extends ContentProvider {
    @Override
    public boolean onCreate() {
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build());
        return true;
    }

    // ---- (it provides nothing)

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
