// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.io.IOException;
import java.io.OutputStream;

/** Where {@link RarArchive#extract} puts the files. What it throws comes through unchanged. */
public interface RarSink {
    /** Where the file's bytes go. It is closed when the file ends, whole or not. */
    OutputStream open(RarEntry entry) throws IOException;

    /**
     * The file opened last is whole: every byte of it was written and its checksum fits. A file that was opened and never comes here is
     * broken or cut off, and isn't to be used.
     */
    default void complete(RarEntry entry) throws IOException {}
}
