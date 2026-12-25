// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands a shared file (LogShare: the logs, or the Randomizer's list) to the app that the Player picked in the share sheet, to read and nothing else. No other file
 * can be asked for here, whatever the address says, and Android lets only an app in that was given the address (the
 * manifest: not exported, permission granted per address).
 */
public final class SharedLog extends ContentProvider {
    static final String LOGS = "WhiteRecomp-logs.txt";
    /** The Randomizer's list of what moved where. */
    static final String RANDOMIZER = "WhiteRecomp-randomizer.txt";

    static File file(Context c, String name) {
        return new File(c.getCacheDir(), "shared/" + name);
    }

    static Uri uri(Context c, String name) {
        return Uri.parse("content://" + c.getPackageName() + ".shared-log/" + name); // (as in the manifest)
    }

    /** Which of the two files the address is for; null for any other. */
    private String known(Uri uri) {
        for (String name : new String[] {LOGS, RANDOMIZER}) if (uri(getContext(), name).equals(uri)) return name;
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return known(uri) != null ? "text/plain" : null;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = known(uri);
        if (name == null || !"r".equals(mode)) throw new FileNotFoundException(uri + " (" + mode + ")");
        return ParcelFileDescriptor.open(file(getContext(), name), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    /** The file's name and size, which apps ask for before they take it. */
    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] arguments, String order) {
        String name = known(uri);
        if (name == null) return null;
        MatrixCursor answer = new MatrixCursor(columns == null ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : columns);
        MatrixCursor.RowBuilder row = answer.newRow();
        for (String column : answer.getColumnNames()) {
            row.add(OpenableColumns.DISPLAY_NAME.equals(column) ? name : OpenableColumns.SIZE.equals(column) ? file(getContext(), name).length() : null);
        }
        return answer;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] arguments) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] arguments) {
        throw new UnsupportedOperationException();
    }
}
