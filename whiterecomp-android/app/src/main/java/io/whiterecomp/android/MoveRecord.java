// SPDX-License-Identifier: GPL-3.0-or-later
package io.whiterecomp.android;

import android.content.Context;
import io.whiterecomp.android.core.GameMove;
import java.io.File;
import java.io.IOException;

/** The record of a move that isn't over (the core's GameMove), in the App's private folder. */
final class MoveRecord implements GameMove.Record {
    private final File file;

    MoveRecord(Context context) {
        file = new File(context.getFilesDir(), "game-move.txt");
    }

    @Override
    public String record() {
        return DeviceStorage.text(file);
    }

    @Override
    public void record(String text) throws IOException {
        DeviceStorage.write(file, text);
    }
}
