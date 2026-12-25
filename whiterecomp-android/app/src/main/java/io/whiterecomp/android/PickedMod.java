// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import io.whiterecomp.android.core.ModRefused;
import io.whiterecomp.android.core.ModSource;
import io.whiterecomp.android.core.StorageChoice;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the Player picked in Android's picker for a Mod, for the core (ModSource): a file, read from its descriptor, or a folder with all
 * that is under it. Android gives both as documents of the app that keeps them, without paths and without a permission
 * (docs/android-constraints.md).
 */
final class PickedMod implements ModSource {
    private static final String[] COLUMNS = {
        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED
    };

    private final ContentResolver documents;
    private final Uri tree;
    private final List<Item> items = new ArrayList<>();
    private final Map<String, String> ids = new HashMap<>();

    private PickedMod(Context c, Uri tree) {
        this.documents = c.getContentResolver();
        this.tree = tree;
    }

    /** Never on the screen's thread: it reads what was picked. */
    static ModSource open(Context c, Uri uri, boolean folder) throws IOException {
        try {
            if (folder && "file".equals(uri.getScheme())) return ModSource.folder(Paths.get(uri.getPath())); // (one the App found itself)
            if (folder) {
                // (with "All files" access a folder of this device is read by its path, and can be moved)
                DeviceStorage storage = new DeviceStorage(c);
                if (storage.allFilesAccess()) {
                    Optional<String> path = StorageChoice.pickedPath(storage, uri.getAuthority(), DocumentsContract.getTreeDocumentId(uri));
                    if (path.isPresent() && storage.hasFolder(path.get())) return ModSource.folder(Paths.get(path.get()));
                }
                PickedMod picked = new PickedMod(c, uri);
                picked.list();
                return picked;
            }
            ParcelFileDescriptor file = c.getContentResolver().openFileDescriptor(uri, "r");
            if (file == null) throw new IOException("nothing was given");
            ParcelFileDescriptor.AutoCloseInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(file);
            try {
                in.getChannel().position(0); // (a cloud's file may come as a pipe, which can't be read back and forth)
            } catch (IOException e) {
                in.close();
                throw new ModRefused("That file can't be read from where it is. Copy it to this device first, for example to Download.");
            }
            return ModSource.file(in.getChannel());
        } catch (RuntimeException e) { // (a provider's, SecurityException among them)
            throw new IOException(e);
        }
    }

    private void list() throws IOException {
        Deque<String[]> folders = new ArrayDeque<>(); // (document, path)
        folders.add(new String[] {DocumentsContract.getTreeDocumentId(tree), ""});
        while (!folders.isEmpty()) {
            String[] next = folders.remove();
            try (Cursor c = documents.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, next[0]), COLUMNS, null, null, null)) {
                if (c == null) throw new IOException("the folder doesn't answer");
                while (c.moveToNext()) {
                    if (c.isNull(0) || c.isNull(1)) continue;
                    String path = next[1] + c.getString(1);
                    if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))) {
                        folders.add(new String[] {c.getString(0), path + "/"});
                        continue;
                    }
                    if (items.size() >= MOST_ITEMS) throw new ModRefused("That folder holds too much to be a mod. Pick the mod's own folder.");
                    items.add(new Item(path, c.isNull(3) ? -1 : c.getLong(3), "m" + (c.isNull(4) ? 0 : c.getLong(4))));
                    ids.put(path, c.getString(0));
                }
            }
        }
    }

    @Override
    public List<Item> items() {
        return items;
    }

    @Override
    public InputStream open(Item item) throws IOException {
        try {
            InputStream in = documents.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, ids.get(item.path())));
            if (in == null) throw new IOException("nothing was given");
            return in;
        } catch (RuntimeException e) {
            throw new IOException(e);
        }
    }

    @Override
    public void close() {}
}
