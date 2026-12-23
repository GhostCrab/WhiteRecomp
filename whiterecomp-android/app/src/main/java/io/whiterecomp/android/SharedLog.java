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
 * Hands the one shared file (LogShare) to the app that the Player picked in the share sheet, to read and nothing else. No other file
 * can be asked for here, whatever the address says, and Android lets only an app in that was given the address (the
 * manifest: not exported, permission granted per address).
 */
public final class SharedLog extends ContentProvider {
    private static final String NAME = "WhiteRecomp-logs.txt";

    static File file(Context c) {
        return new File(c.getCacheDir(), "shared/" + NAME);
    }

    static Uri uri(Context c) {
        return Uri.parse("content://" + c.getPackageName() + ".shared-log/" + NAME); // (as in the manifest)
    }

    private boolean known(Uri uri) {
        return uri(getContext()).equals(uri);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return known(uri) ? "text/plain" : null;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!known(uri) || !"r".equals(mode)) throw new FileNotFoundException(uri + " (" + mode + ")");
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    /** The file's name and size, which apps ask for before they take it. */
    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] arguments, String order) {
        if (!known(uri)) return null;
        MatrixCursor answer = new MatrixCursor(columns == null ? new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : columns);
        MatrixCursor.RowBuilder row = answer.newRow();
        for (String column : answer.getColumnNames()) {
            row.add(OpenableColumns.DISPLAY_NAME.equals(column) ? NAME : OpenableColumns.SIZE.equals(column) ? file(getContext()).length() : null);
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
