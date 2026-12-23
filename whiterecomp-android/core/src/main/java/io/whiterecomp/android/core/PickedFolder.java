// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * A folder that the Player picked in Android's folder picker: there are documents in it, and no paths (docs/android-constraints.md). A
 * port of the Backups' (BackupExchange), over whatever app keeps that folder: the device's own files, a card's, a cloud's.
 */
public interface PickedFolder {
    /**
     * A file right in the folder.
     *
     * @param id what the folder knows it by
     * @param bytes how large it says it is; -1 when it doesn't
     * @param writtenAt in milliseconds since 1970; 0 when the folder doesn't say
     */
    record Document(String id, String name, long bytes, long writtenAt) {}

    /** Those right in it, without folders. */
    List<Document> files() throws IOException;

    InputStream read(Document document) throws IOException;

    /** An empty one. It is never one that is there already: when the name is taken, it gets another. */
    Document create(String name) throws IOException;

    /** On the storage once this returns. */
    void write(Document document, byte[] bytes) throws IOException;

    /** Like {@link #create}, it never replaces another. */
    void rename(Document document, String name) throws IOException;

    void delete(Document document) throws IOException;

    /** What is wrong with the folder, as far as Android says it. Any other IOException is one that nothing is known about. */
    final class Trouble extends IOException {
        public enum Kind { FULL, GONE, READ_ONLY }

        final Kind kind;

        public Trouble(Kind kind, Throwable cause) {
            super(kind + ": " + cause, cause);
            this.kind = kind;
        }
    }
}
