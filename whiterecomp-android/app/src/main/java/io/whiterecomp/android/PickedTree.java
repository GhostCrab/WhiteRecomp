// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.system.ErrnoException;
import android.system.OsConstants;
import io.whiterecomp.android.core.PickedFolder;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SyncFailedException;
import java.util.ArrayList;
import java.util.List;

/**
 * A folder that the Player picked in Android's folder picker, for the core (PickedFolder). Android names what is in it by documents of
 * the app that keeps the folder, which may be the device's storage, a card or a cloud, and lets this App at them without a permission for
 * as long as the Launcher is there (docs/android-constraints.md). The folder is read in one question: Android's DocumentFile would ask
 * again for each file and each thing about it.
 */
final class PickedTree implements PickedFolder {
    private static final String STORAGE = "com.android.externalstorage.documents";
    /** (with any other kind, Android adds an ending of its own to the file's name) */
    private static final String ANY_KIND = "application/octet-stream";
    private static final String[] COLUMNS = {
        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED
    };

    private final ContentResolver documents;
    private final Uri tree;

    private PickedTree(Context context, Uri tree) {
        this.documents = context.getContentResolver();
        this.tree = tree;
    }

    // ---- picked

    /**
     * Opens Android's folder picker over the Launcher, whose onActivityResult gets the answer.
     *
     * @param startIn a folder on the device's own storage to open it at, like {@code Documents/Mine}; empty for where it was last
     * @return false when this device has no folder picker
     */
    static boolean ask(Activity activity, int request, String startIn) {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        if (!startIn.isEmpty()) picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(STORAGE, "primary:" + startIn));
        try {
            activity.startActivityForResult(picker, request);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    /** The folder in that answer; null when the Player picked none. */
    static PickedTree from(Context context, int result, Intent data) {
        return result == Activity.RESULT_OK && data != null && data.getData() != null ? new PickedTree(context, data.getData()) : null;
    }

    /** Which app keeps the folder, and what it calls it: StorageChoice.pickedPath makes a path of them where there is one. */
    String provider() {
        return tree.getAuthority();
    }

    String document() {
        return DocumentsContract.getTreeDocumentId(tree);
    }

    // ---- what is in it

    @Override
    public List<Document> files() throws IOException {
        List<Document> files = new ArrayList<>();
        try (Cursor c = documents.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, document()), COLUMNS, null, null, null)) {
            if (c == null) throw new Trouble(Trouble.Kind.GONE, new IOException("no answer"));
            while (c.moveToNext()) {
                if (c.isNull(0) || c.isNull(1) || DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))) continue;
                files.add(new Document(c.getString(0), c.getString(1), c.isNull(3) ? -1 : c.getLong(3), c.isNull(4) ? 0 : c.getLong(4)));
            }
        } catch (RuntimeException e) {
            throw trouble(e);
        }
        return files;
    }

    @Override
    public InputStream read(Document document) throws IOException {
        try {
            return opened(documents.openInputStream(uri(document.id())));
        } catch (FileNotFoundException | RuntimeException e) {
            throw trouble(e);
        }
    }

    @Override
    public Document create(String name) throws IOException {
        try {
            Uri made = opened(DocumentsContract.createDocument(documents, uri(document()), ANY_KIND, name));
            return new Document(DocumentsContract.getDocumentId(made), name, 0, 0);
        } catch (FileNotFoundException | RuntimeException e) {
            // (a card that is write-protected says only that it couldn't; the folder itself says that nothing can be made in it)
            int flags = flags();
            throw flags >= 0 && (flags & DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) == 0 ? new Trouble(Trouble.Kind.READ_ONLY, e) : trouble(e);
        }
    }

    /** What the folder says can be done in it (the FLAG_s of DocumentsContract); -1 when it doesn't answer. */
    private int flags() {
        try (Cursor c = documents.query(uri(document()), new String[] {DocumentsContract.Document.COLUMN_FLAGS}, null, null, null)) {
            return c != null && c.moveToFirst() ? c.getInt(0) : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    @Override
    public void write(Document document, byte[] bytes) throws IOException {
        try (ParcelFileDescriptor file = opened(documents.openFileDescriptor(uri(document.id()), "wt"));
                OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(file)) {
            out.write(bytes);
            try {
                file.getFileDescriptor().sync();
            } catch (SyncFailedException e) {
                // (a cloud's file, which goes to another app and not to a storage)
            }
        } catch (IOException | RuntimeException e) {
            throw trouble(e);
        }
    }

    @Override
    public void rename(Document document, String name) throws IOException {
        try {
            DocumentsContract.renameDocument(documents, uri(document.id()), name); // (null: it has the same address as before)
        } catch (FileNotFoundException | RuntimeException e) {
            throw trouble(e);
        }
    }

    @Override
    public void delete(Document document) throws IOException {
        try {
            if (!DocumentsContract.deleteDocument(documents, uri(document.id()))) throw new IOException(document.name() + " can't be deleted");
        } catch (FileNotFoundException | RuntimeException e) {
            throw trouble(e);
        }
    }

    // ----

    private Uri uri(String document) {
        return DocumentsContract.buildDocumentUriUsingTree(tree, document);
    }

    private static <T> T opened(T what) throws IOException {
        if (what == null) throw new IOException("the app that keeps the folder gave nothing");
        return what;
    }

    /** Any of a provider's exceptions, SecurityException among them, with what is wrong with the folder where that can be told. */
    private IOException trouble(Exception e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (!(t instanceof ErrnoException)) continue;
            int errno = ((ErrnoException) t).errno;
            if (errno == OsConstants.ENOSPC || errno == OsConstants.EDQUOT) return new Trouble(Trouble.Kind.FULL, e);
            if (errno == OsConstants.EROFS) return new Trouble(Trouble.Kind.READ_ONLY, e);
        }
        if (flags() < 0) return new Trouble(Trouble.Kind.GONE, e);
        return e instanceof IOException ? (IOException) e : new IOException(e);
    }
}
