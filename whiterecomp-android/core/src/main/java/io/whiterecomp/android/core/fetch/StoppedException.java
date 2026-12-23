// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.fetch;

import java.io.IOException;

/** The work was asked to stop, by who watches its progress (Download.java): nothing is wrong, and it can go on later. */
public final class StoppedException extends IOException {
    public StoppedException() {
        super("stopped");
    }
}
