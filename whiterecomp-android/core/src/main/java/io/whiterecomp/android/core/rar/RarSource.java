// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.rar;

import java.io.IOException;
import java.io.InputStream;

/** Where an archive's bytes come from: each call opens them anew from the first, as Android's picker lets one do with a document. */
public interface RarSource {
    InputStream open() throws IOException;
}
