// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;

/** Why something the Player picked can't be taken, or nothing can be done with a Mod now: the message is a sentence for them. */
public final class ModRefused extends IOException {
    private static final long serialVersionUID = 1L;

    public ModRefused(String sentence) {
        super(sentence);
    }
}
