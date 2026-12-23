// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core.build;

import java.io.IOException;

/** Why a Build failed, in a sentence or two for the Player. The Build's log has the rest. */
public final class BuildException extends IOException {
    BuildException(String message) {
        super(message);
    }

    BuildException(String message, Throwable cause) {
        super(message, cause);
    }
}
