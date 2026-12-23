// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android.core;

import java.io.IOException;

/**
 * Why a download, a repair or a move of the game's files ended, in a sentence or two for the Player. Any other IOException has
 * Android's words about a file, which need some of ours around them.
 */
public final class GameFilesException extends IOException {
    public GameFilesException(String message) {
        super(message);
    }
}
